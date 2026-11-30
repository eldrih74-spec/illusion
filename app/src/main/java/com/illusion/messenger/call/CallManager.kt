package com.illusion.messenger.call

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.ChatMessage
import com.illusion.messenger.data.MsgKind
import com.illusion.messenger.data.MsgStatus
import com.illusion.messenger.data.Store
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.service.IllusionService
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.UUID

enum class CallState { IDLE, OUTGOING, INCOMING, CONNECTING, ACTIVE }

/**
 * Голосовые и видеозвонки 1-на-1 через WebRTC.
 *  • Сигнализация (call → call_ok → call_sdp offer/answer → call_ice) идёт по зашифрованному P2P-каналу.
 *  • Медиа шифруется DTLS-SRTP; отпечатки DTLS лежат в SDP, а SDP приходит по аутентифицированному каналу →
 *    подменить звонок посередине нельзя.
 *  • По умолчанию без STUN: работает в одной сети, через Wi‑Fi Direct и через VPN (Tailscale/ZeroTier).
 *    STUN можно включить в настройках — тогда нужен сторонний сервер Google.
 */
class CallManager(private val ctx: Context, private val store: Store, private val node: P2PNode) {
    var state by mutableStateOf(CallState.IDLE); private set
    var peerId by mutableStateOf<String?>(null); private set
    var video by mutableStateOf(false); private set
    var muted by mutableStateOf(false); private set
    var speaker by mutableStateOf(false); private set
    var cameraOn by mutableStateOf(true); private set
    var remoteVideo by mutableStateOf(false); private set
    var connectedAt by mutableLongStateOf(0L); private set

    @Volatile private var cid: String? = null
    @Volatile private var activePeerId: String? = null
    private var outgoing = false
    private var accepted = false
    private var startedAt = 0L

    private val main = Handler(Looper.getMainLooper())
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val prefs = ctx.getSharedPreferences("illusion", Context.MODE_PRIVATE)
    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    @Volatile private var pc: PeerConnection? = null
    private var audioSource: AudioSource? = null
    @Volatile private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    @Volatile private var videoTrack: VideoTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    @Volatile private var remoteTrack: VideoTrack? = null
    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private val pendingIce = mutableListOf<IceCandidate>()
    @Volatile private var remoteSet = false
    private var ringtone: Ringtone? = null
    private var proximity: PowerManager.WakeLock? = null

    private val ringTimeout = Runnable { if (state == CallState.OUTGOING || state == CallState.INCOMING) end("timeout") }
    private val dropTimeout = Runnable { if (state == CallState.ACTIVE || state == CallState.CONNECTING) end("failed") }

    init { node.callHandler = { pid, o -> main.post { onSignal(pid, o) } } }

    val egl: EglBase.Context get() = (eglBase ?: EglBase.create().also { eglBase = it }).eglBaseContext

    // По умолчанию включён: без STUN ICE-обмен видит только локальные (host) адреса — звонок
    // через интернет (разные сети/NAT) никогда не устанавливается и вечно висит на «Соединение…»,
    // пока не истечёт таймаут. Пользователь всё ещё может отключить его в Настройках → Сеть.
    var useStun: Boolean
        get() = prefs.getBoolean("stun", true)
        set(v) { prefs.edit().putBoolean("stun", v).apply() }

    private fun s() = IllusionApp.instance.langs.currentStringsSnapshot()
    private fun toast(key: String) = Toast.makeText(ctx, s()[key], Toast.LENGTH_SHORT).show()

    // ---------------------------------- Управление ----------------------------------
    /** Начать звонок. Возвращает ключ строки ошибки или null. */
    fun startCall(pid: String, withVideo: Boolean, onError: (String) -> Unit = {}) {
        if (state != CallState.IDLE) { onError("call_busy_self"); return }
        if (node.isOnline(pid)) { startCallNow(pid, withVideo, onError); return }
        // Сессия сейчас неактивна — как и при отправке сообщений, активно пробуем
        // установить соединение (напрямую или через relay), а не сразу сдаёмся.
        node.ensureSession(pid) { ok ->
            if (ok) startCallNow(pid, withVideo, onError) else onError("not_connected")
        }
    }

    private fun startCallNow(pid: String, withVideo: Boolean, onError: (String) -> Unit) {
        if (state != CallState.IDLE) { onError("call_busy_self"); return }
        if (node.peerVersion(pid) < 3) { onError("needs_update"); return }
        val callCid = UUID.randomUUID().toString()
        cid = callCid
        activePeerId = pid
        peerId = pid; video = withVideo; outgoing = true; accepted = false
        startedAt = System.currentTimeMillis()
        speaker = withVideo
        state = CallState.OUTGOING
        node.signal(pid, JSONObject().put("t", "call").put("cid", callCid).put("video", withVideo)) {
            if (cid == callCid) end("failed", send = false)
        }
        main.postDelayed(ringTimeout, 45_000)
        IllusionService.callStarted(ctx, withVideo)
    }

    fun accept() {
        if (state != CallState.INCOMING) return
        val pid = peerId ?: return
        val callCid = cid ?: return
        accepted = true
        stopRing()
        Notifier.cancelCall(ctx)
        main.removeCallbacks(ringTimeout)
        state = CallState.CONNECTING
        IllusionService.callStarted(ctx, video)
        createPc()
        if (pc == null) return
        node.signal(pid, JSONObject().put("t", "call_ok").put("cid", callCid)) {
            if (cid == callCid) end("failed", send = false)
        }
        main.postDelayed(dropTimeout, 30_000)
    }

    fun decline() = end("declined")
    fun hangup() = end("hangup")

    fun toggleMute() { muted = !muted; audioTrack?.setEnabled(!muted) }

    fun toggleCamera() {
        cameraOn = !cameraOn
        videoTrack?.setEnabled(cameraOn)
        runCatching { if (cameraOn) capturer?.startCapture(1280, 720, 30) else capturer?.stopCapture() }
    }

    fun switchCamera() { capturer?.switchCamera(null) }

    fun toggleSpeaker() { applySpeaker(!speaker); updateProximity() }

    fun bindLocal(r: SurfaceViewRenderer?) {
        localRenderer?.let { old -> videoTrack?.removeSink(old) }
        localRenderer = r
        r?.let { videoTrack?.addSink(it) }
    }

    fun bindRemote(r: SurfaceViewRenderer?) {
        remoteRenderer?.let { old -> remoteTrack?.removeSink(old) }
        remoteRenderer = r
        r?.let { remoteTrack?.addSink(it) }
    }

    // ---------------------------------- Сигнализация ----------------------------------
    private fun matches(pid: String, o: JSONObject) = pid == peerId && o.optString("cid") == cid

    private fun onSignal(pid: String, o: JSONObject) {
        when (o.optString("t")) {
            "call" -> {
                if (state != CallState.IDLE) {
                    node.signal(pid, JSONObject().put("t", "call_end").put("cid", o.optString("cid")).put("reason", "busy"))
                    return
                }
                val newCid = o.optString("cid").ifEmpty { UUID.randomUUID().toString() }
                cid = newCid; activePeerId = pid; peerId = pid; video = o.optBoolean("video")
                outgoing = false; accepted = false; startedAt = System.currentTimeMillis()
                speaker = video
                state = CallState.INCOMING
                ring()
                Notifier.incomingCall(ctx, pid, store.peer(pid)?.name ?: "?", video)
                main.postDelayed(ringTimeout, 45_000)
            }
            "call_ok" -> if (matches(pid, o) && state == CallState.OUTGOING) {
                main.removeCallbacks(ringTimeout)
                state = CallState.CONNECTING
                createPc()
                main.postDelayed(dropTimeout, 30_000)
                val callCid = cid
                pc?.createOffer(Sdp(callCid, onCreate = { d -> setLocalAndSend(d, callCid) }), MediaConstraints())
            }
            "call_sdp" -> if (matches(pid, o)) {
                val p = pc ?: return
                val callCid = cid
                val type = runCatching { SessionDescription.Type.fromCanonicalForm(o.optString("type")) }.getOrNull() ?: return
                val desc = SessionDescription(type, o.optString("sdp"))
                p.setRemoteDescription(Sdp(callCid, onSet = {
                    remoteSet = true
                    drainIce()
                    if (type == SessionDescription.Type.OFFER) {
                        pc?.createAnswer(Sdp(callCid, onCreate = { d -> setLocalAndSend(d, callCid) }), MediaConstraints())
                    }
                }), desc)
            }
            "call_ice" -> if (matches(pid, o)) {
                val c = IceCandidate(o.optString("mid"), o.optInt("idx"), o.optString("sdp"))
                if (remoteSet) pc?.addIceCandidate(c) else pendingIce.add(c)
            }
            "call_end" -> if (matches(pid, o)) {
                when (o.optString("reason")) {
                    "busy" -> toast("call_busy")
                    "declined" -> if (outgoing) toast("call_declined")
                }
                end(o.optString("reason"), send = false)
            }
        }
    }

    private fun setLocalAndSend(d: SessionDescription, callCid: String?) {
        if (callCid == null || cid != callCid) return
        pc?.setLocalDescription(Sdp(callCid, onSet = {
            if (cid != callCid) return@Sdp
            activePeerId?.let { pid ->
                node.signal(pid, JSONObject().put("t", "call_sdp").put("cid", callCid)
                    .put("type", d.type.canonicalForm()).put("sdp", d.description))
            }
        }), d)
    }

    private fun drainIce() {
        val p = pc ?: return
        pendingIce.forEach { p.addIceCandidate(it) }
        pendingIce.clear()
    }

    // ---------------------------------- WebRTC ----------------------------------
    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        // WebRTC по умолчанию прячет настоящий локальный/VPN IP-адрес за случайным mDNS-именем
        // (xxxxxxxx.local) из соображений приватности в браузерах. На Android это mDNS-имя часто
        // не резолвится у собеседника (особенно через VPN-туннель типа Tailscale/ZeroTier, которые
        // не всегда пробрасывают multicast) — из-за этого ICE-кандидат оказывается бесполезным, и
        // звонок не устанавливается даже при наличии прямой сетевой видимости. Отключаем обфускацию,
        // чтобы кандидаты содержали настоящий IP и резолвились напрямую.
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext)
                .setFieldTrials("WebRTC-HideLocalIpsWithMdns/Disabled/")
                .createInitializationOptions()
        )
        val adm = JavaAudioDeviceModule.builder(ctx.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        val f = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl))
            .createPeerConnectionFactory()
        factory = f
        return f
    }

    private fun createPc() {
        val f = ensureFactory()
        val ice = if (useStun) listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
                  else emptyList()
        val cfg = PeerConnection.RTCConfiguration(ice).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        remoteSet = false
        pendingIce.clear()
        val p = f.createPeerConnection(cfg, observer) ?: run { end("failed"); return }
        pc = p
        val aSrc = f.createAudioSource(MediaConstraints())
        audioSource = aSrc
        audioTrack = f.createAudioTrack("illusion_a0", aSrc).also { p.addTrack(it, listOf("illusion")) }
        if (video) startCamera(f, p)
        audioStart()
    }

    private fun startCamera(f: PeerConnectionFactory, p: PeerConnection) {
        try {
            val en: CameraEnumerator = if (Camera2Enumerator.isSupported(ctx)) Camera2Enumerator(ctx) else Camera1Enumerator(false)
            val name = en.deviceNames.firstOrNull { en.isFrontFacing(it) } ?: en.deviceNames.firstOrNull() ?: return
            val cap = en.createCapturer(name, null) ?: return
            val helper = SurfaceTextureHelper.create("illusion-capture", egl)
            val src = f.createVideoSource(false)
            cap.initialize(helper, ctx, src.capturerObserver)
            cap.startCapture(1280, 720, 30)
            capturer = cap; surfaceHelper = helper; videoSource = src
            videoTrack = f.createVideoTrack("illusion_v0", src).also { t ->
                localRenderer?.let { t.addSink(it) }
                p.addTrack(t, listOf("illusion"))
            }
        } catch (e: Exception) { Log.w("Call", "camera failed", e) }
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {
            main.post {
                when (s) {
                    PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED -> {
                        main.removeCallbacks(dropTimeout)
                        if (state == CallState.CONNECTING || state == CallState.ACTIVE) {
                            if (connectedAt == 0L) connectedAt = System.currentTimeMillis()
                            state = CallState.ACTIVE
                            updateProximity()
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> { main.removeCallbacks(dropTimeout); main.postDelayed(dropTimeout, 10_000) }
                    PeerConnection.IceConnectionState.FAILED -> end("failed")
                    else -> {}
                }
            }
        }
        override fun onIceConnectionReceivingChange(b: Boolean) {}
        override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidate(c: IceCandidate) {
            val pid = activePeerId ?: return
            val callCid = cid ?: return
            node.signal(pid, JSONObject().put("t", "call_ice").put("cid", callCid)
                .put("mid", c.sdpMid).put("idx", c.sdpMLineIndex).put("sdp", c.sdp))
        }
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
        override fun onAddStream(s: MediaStream?) {}
        override fun onRemoveStream(s: MediaStream?) {}
        override fun onDataChannel(d: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val t = receiver?.track() as? VideoTrack ?: return
            main.post {
                if (state == CallState.IDLE) return@post
                remoteTrack = t
                remoteVideo = true
                remoteRenderer?.let { t.addSink(it) }
            }
        }
    }

    private inner class Sdp(
        val expectedCid: String?,
        val onCreate: (SessionDescription) -> Unit = {},
        val onSet: () -> Unit = {}
    ) : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) { main.post { if (cid == expectedCid) onCreate(d) } }
        override fun onSetSuccess() { main.post { if (cid == expectedCid) onSet() } }
        override fun onCreateFailure(e: String?) { Log.w("Call", "sdp create: $e"); main.post { if (cid == expectedCid) end("failed") } }
        override fun onSetFailure(e: String?) { Log.w("Call", "sdp set: $e"); main.post { if (cid == expectedCid) end("failed") } }
    }

    // ---------------------------------- Звук ----------------------------------
    private fun audioStart() {
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        applySpeaker(speaker)
    }

    @Suppress("DEPRECATION")
    private fun applySpeaker(on: Boolean) {
        speaker = on
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                if (on) am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    ?.let { am.setCommunicationDevice(it) }
                else am.clearCommunicationDevice()
            } else am.isSpeakerphoneOn = on
        }
    }

    @Suppress("DEPRECATION")
    private fun audioStop() {
        if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice() else am.isSpeakerphoneOn = false
        am.mode = AudioManager.MODE_NORMAL
    }

    /** Гасим экран, когда телефон у уха (только аудиозвонок через динамик у уха). */
    private fun updateProximity() {
        val need = state == CallState.ACTIVE && !video && !speaker
        if (need && proximity == null) {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "illusion:proximity").apply { acquire(4 * 3600_000L) }
            }
        } else if (!need) {
            runCatching { proximity?.let { if (it.isHeld) it.release() } }
            proximity = null
        }
    }

    private fun ring() {
        runCatching {
            if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                ringtone = RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply { play() }
            }
        }
    }

    private fun stopRing() { runCatching { ringtone?.stop() }; ringtone = null }

    // ---------------------------------- Завершение ----------------------------------
    fun end(reason: String = "hangup", send: Boolean = true) {
        if (state == CallState.IDLE) return
        val pid = peerId ?: return
        if (send) node.signal(pid, JSONObject().put("t", "call_end").put("cid", cid).put("reason", reason))
        val dur = if (connectedAt > 0) ((System.currentTimeMillis() - connectedAt) / 1000).coerceAtLeast(0L) else 0L
        val missed = !outgoing && !accepted && reason != "declined"
        store.addMessage(ChatMessage(UUID.randomUUID().toString(), pid, outgoing, MsgKind.CALL,
            "${if (video) 1 else 0}|$dur|${if (missed) "missed" else ""}", null, startedAt, MsgStatus.DELIVERED))
        if (missed) {
            store.incUnread(pid)
            Notifier.message(ctx, pid, store.peer(pid)?.name ?: "?", s()["call_missed"])
        }
        cleanup()
    }

    private fun cleanup() {
        main.removeCallbacks(ringTimeout)
        main.removeCallbacks(dropTimeout)
        stopRing()
        Notifier.cancelCall(ctx)
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        capturer = null
        localRenderer?.let { r -> runCatching { videoTrack?.removeSink(r) } }
        remoteRenderer?.let { r -> runCatching { remoteTrack?.removeSink(r) } }
        localRenderer = null; remoteRenderer = null
        runCatching { videoTrack?.dispose() }
        runCatching { audioTrack?.dispose() }
        runCatching { pc?.close() }
        runCatching { pc?.dispose() }
        pc = null
        runCatching { videoSource?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { surfaceHelper?.dispose() }
        surfaceHelper = null; videoSource = null; audioSource = null
        videoTrack = null; audioTrack = null; remoteTrack = null
        pendingIce.clear(); remoteSet = false
        runCatching { audioStop() }
        runCatching { proximity?.let { if (it.isHeld) it.release() } }
        proximity = null
        IllusionService.callEnded(ctx)
        remoteVideo = false; connectedAt = 0L; muted = false; cameraOn = true
        cid = null; activePeerId = null; peerId = null
        state = CallState.IDLE
    }
}
