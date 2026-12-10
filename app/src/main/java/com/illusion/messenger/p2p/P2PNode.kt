package com.illusion.messenger.p2p

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.ContextCompat
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.ChatMessage
import com.illusion.messenger.data.Group
import com.illusion.messenger.data.MsgKind
import com.illusion.messenger.data.MsgStatus
import com.illusion.messenger.data.Store
import com.illusion.messenger.data.TRASH_ID
import com.illusion.messenger.i18n.Strings
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.security.Identity
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import com.illusion.messenger.data.Avatars
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class NearbyPeer(val serviceName: String, val id: String, val name: String, val host: String, val port: Int)

/** Канал связи: TCP (Wi‑Fi, Wi‑Fi Direct, VPN) или Bluetooth RFCOMM. Протокол поверх одинаковый. */
class Conn(
    val input: InputStream,
    val output: OutputStream,
    val remote: String?,
    private val closer: () -> Unit,
    val onAuthenticated: () -> Unit = {}
) {
    fun close() { runCatching { closer() } }

    companion object {
        fun of(s: Socket): Conn {
            s.tcpNoDelay = true
            s.keepAlive = true
            runCatching { s.soTimeout = 15_000 }
            return Conn(s.getInputStream(), s.getOutputStream(), s.inetAddress?.hostAddress, { s.close() }) {
                runCatching { s.soTimeout = 0 }
            }
        }
        @SuppressLint("MissingPermission")
        fun of(s: BluetoothSocket): Conn =
            Conn(s.inputStream, s.outputStream, "bt:" + s.remoteDevice.address, { s.close() })
    }
}

/**
 * P2P-узел «Иллюзии» (протокол v4, совместим с v2–v3).
 *  • Каждое устройство — и сервер (TCP :47474 + Bluetooth RFCOMM), и клиент. Центрального сервера нет.
 *  • Поиск: mDNS в локальной сети, Wi‑Fi Direct и Bluetooth без интернета, IP-адрес — для VPN.
 *  • Сеанс: эфемерный ECDH P-256 → AES-256-GCM; подпись постоянным ключом из Keystore; TOFU.
 *  • Группы: сообщение подписывается автором и рассылается каждому участнику напрямую. Получившие помогают
 *    доставить его остальным (store-and-forward, 7 дней) — подделать или изменить его по дороге нельзя.
 *  • Звонки: сигнализация (SDP/ICE) идёт по этому же зашифрованному каналу, медиапоток — WebRTC (DTLS-SRTP).
 */
class P2PNode(private val context: Context, private val store: Store, private val identity: Identity) {

    companion object {
        const val PORT = 47474
        const val SERVICE_TYPE = "_illusion._tcp."
        const val MAX_FRAME = 40 * 1024 * 1024
        const val MAX_MEDIA = 25L * 1024 * 1024
        const val PROTOCOL_VERSION = 4
        const val RELAY_WINDOW_MS = 7L * 24 * 3600 * 1000      // пересыльщик помогает 7 дней
        const val MIN_PROTOCOL = 2
        val ACTIVITIES = setOf("typing", "voice", "video", "sticker", "emoji")
        const val MAX_TTL_SEC = 7 * 24 * 3600
        val BT_UUID: UUID = UUID.fromString("5f3c8d2a-7b1e-4c9a-a3f0-2d6e8b41c7a9")
        private const val TAG = "P2PNode"
        private val CODE_RE = Regex("[a-z0-9_]{2,32}")
        val EMOJI_RE = Regex(":([a-z0-9_]{2,32}):")
        fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
        fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
        fun tryUnb64(s: String): ByteArray? = if (s.isEmpty()) null else runCatching { Base64.decode(s, Base64.NO_WRAP) }.getOrNull()
    }

    private val io = Executors.newCachedThreadPool()
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private val sessions = ConcurrentHashMap<String, Session>()
    private val delivering: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val connecting: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val outbox = ConcurrentHashMap<String, ConcurrentLinkedQueue<JSONObject>>()
    private val received: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val prefs = context.getSharedPreferences("illusion", Context.MODE_PRIVATE)

    /** Помогать доставлять сообщения групп другим участникам (store-and-forward). */
    var relayEnabled: Boolean
        get() = prefs.getBoolean("relay", true)
        set(v) { prefs.edit().putBoolean("relay", v).apply() }

    /** Пересылать можно своё сообщение всегда, чужое — если пересылка включена и не прошло 7 дней. */
    private fun relayAllowed(m: ChatMessage) =
        m.outgoing || (relayEnabled && m.sig != null && System.currentTimeMillis() - m.ts < RELAY_WINDOW_MS)

    /** Что подписывает автор группового сообщения. Любое изменение при пересылке ломает подпись. */
    private fun groupSigData(gid: String, id: String, author: String, ts: Long, kind: String, text: String,
                             fname: String?, reply: String?, ttl: Int, media: ByteArray?): ByteArray {
        val h = media?.let { MessageDigest.getInstance("SHA-256").digest(it).joinToString("") { b -> "%02x".format(b) } } ?: ""
        return JSONArray().put("illusion-gmsg-1").put(gid).put(id).put(author).put(ts).put(kind).put(text)
            .put(fname ?: "").put(reply ?: "").put(ttl).put(h).toString().toByteArray(Charsets.UTF_8)
    }
    private val rnd = SecureRandom()
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private val resolveQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
    @Volatile private var resolving = false
    @Volatile private var btRunning = false
    private val myServiceName get() = "Illusion_" + store.myId.take(8)

    val nearby = mutableStateListOf<NearbyPeer>()

    /** Связь через интернет (сервер-посредник). Пустой адрес — выключено. */
    val relay = RelayClient({ store.myId }) { conn -> io.execute { Session(conn, incoming = true).run() } }
    var relayUrl: String
        get() = prefs.getString("relay_url", "") ?: ""
        set(v) { prefs.edit().putString("relay_url", v.trim()).apply(); relay.configure(v) }

    /** Обработчик сигналов звонка (call, call_ok, call_sdp, call_ice, call_end). */
    @Volatile var callHandler: ((String, JSONObject) -> Unit)? = null

    fun start() {
        io.execute { runServer() }
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("illusion")?.apply { setReferenceCounted(false); acquire() }
        } catch (e: Exception) { Log.w(TAG, "multicast lock", e) }
        registerService()
        startDiscovery()
        startBluetooth()
        relay.configure(relayUrl)
        timer.scheduleWithFixedDelay({ runCatching { relay.kick(); retryAll() } }, 15, 20, TimeUnit.SECONDS)
    }

    /** null — сервер работает; иначе текст ошибки (например, порт занят). */
    @Volatile var serverError: String? = "not started"
        private set

    /** Причина последней неудачной попытки подключения (для экрана «Новый чат»). */
    @Volatile var lastConnectError: String? = null
        private set

    private fun runServer() {
        try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(PORT))
            serverError = null
            while (!ss.isClosed) {
                val s = ss.accept()
                io.execute { Session(Conn.of(s), incoming = true).run() }
            }
        } catch (e: Exception) { serverError = e.message ?: e.javaClass.simpleName; Log.e(TAG, "server stopped", e) }
    }

    // ------------------------- Bluetooth -------------------------
    fun btAdapter(): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun btAllowed(): Boolean = Build.VERSION.SDK_INT < 31 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Запустить приём Bluetooth-подключений (идемпотентно; вызывать после выдачи разрешения). */
    @SuppressLint("MissingPermission")
    fun startBluetooth() {
        val a = btAdapter() ?: return
        if (!btAllowed() || btRunning) return
        if (!runCatching { a.isEnabled }.getOrDefault(false)) return
        btRunning = true
        io.execute {
            try {
                val server = a.listenUsingInsecureRfcommWithServiceRecord("Illusion", BT_UUID)
                while (true) {
                    val s = server.accept()
                    io.execute { Session(Conn.of(s), incoming = true).run() }
                }
            } catch (e: Exception) {
                Log.i(TAG, "bt server stopped: ${e.message}")
            } finally { btRunning = false }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openBt(mac: String): Session? {
        var sock: BluetoothSocket? = null
        return try {
            val dev = btAdapter()?.getRemoteDevice(mac) ?: throw IOException("no bluetooth")
            sock = dev.createInsecureRfcommSocketToServiceRecord(BT_UUID)
            sock.connect()
            val s = Session(Conn.of(sock), incoming = false)
            io.execute { s.run() }
            when {
                !s.ready.await(20, TimeUnit.SECONDS) -> { s.close(); null }
                !s.authenticated -> { s.close(); null }
                else -> s
            }
        } catch (e: Exception) {
            runCatching { sock?.close() }
            Log.w(TAG, "bt connect $mac failed: ${e.message}"); null
        }
    }

    fun connectBluetooth(mac: String, done: (String?) -> Unit) {
        io.execute {
            val id = if (btAllowed()) openBt(mac)?.peerId else null
            store.ui { done(id) }
        }
    }

    // ------------------------- Обнаружение в LAN -------------------------
    private val regListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(info: NsdServiceInfo) {}
        override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { Log.w(TAG, "NSD reg failed $code") }
        override fun onServiceUnregistered(info: NsdServiceInfo) {}
        override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
    }

    private fun registerService() {
        val mgr = nsd ?: return
        try {
            val info = NsdServiceInfo().apply {
                serviceName = myServiceName
                serviceType = SERVICE_TYPE
                port = PORT
                setAttribute("id", store.myId)
                setAttribute("name", store.myName.take(40))
            }
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, regListener)
        } catch (e: Exception) { Log.w(TAG, "NSD register", e) }
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {}
        override fun onDiscoveryStopped(serviceType: String) {}
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { Log.w(TAG, "discovery failed $errorCode") }
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        override fun onServiceFound(info: NsdServiceInfo) {
            if (!info.serviceName.startsWith("Illusion_") || info.serviceName == myServiceName) return
            resolveQueue.add(info)
            resolveNext()
        }
        override fun onServiceLost(info: NsdServiceInfo) {
            store.ui { nearby.removeAll { it.serviceName == info.serviceName } }
        }
    }

    private fun startDiscovery() {
        val mgr = nsd ?: return
        try { mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener) }
        catch (e: Exception) { Log.w(TAG, "discover", e) }
    }

    @Suppress("DEPRECATION")
    @Synchronized
    private fun resolveNext() {
        val mgr = nsd ?: return
        if (resolving) return
        val info = resolveQueue.poll() ?: return
        resolving = true
        try {
            mgr.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) { resolving = false; resolveNext() }
                override fun onServiceResolved(si: NsdServiceInfo) {
                    resolving = false
                    val host = si.host?.hostAddress
                    val id = si.attributes["id"]?.let { String(it) }
                    val name = si.attributes["name"]?.let { String(it) } ?: si.serviceName
                    if (host != null && id != null && id != store.myId) {
                        val np = NearbyPeer(si.serviceName, id, name, host, si.port)
                        store.ui {
                            nearby.removeAll { it.id == id }
                            nearby.add(np)
                            if (store.peer(id) != null) store.touchPeer(id, null, host, si.port, contact = false)
                        }
                    }
                    resolveNext()
                }
            })
        } catch (e: Exception) { resolving = false; Log.w(TAG, "resolve", e) }
    }

    fun myAddresses(): List<String> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }
    } catch (e: Exception) { emptyList() }

    // ------------------------- Соединения -------------------------
    fun isOnline(peerId: String) = sessions[peerId]?.alive == true
    fun peerVersion(peerId: String) = sessions[peerId]?.takeIf { it.alive }?.version ?: 0

    /** Активно пытается установить соединение с собеседником (так же, как при отправке
     *  сообщения через deliver()/sessionFor), прежде чем сдаться — используется при старте
     *  звонка, чтобы не отказывать «нет соединения» только из-за того, что сессия сейчас
     *  неактивна (например, истекла от бездействия), хотя собеседник всё ещё в сети. */
    fun ensureSession(peerId: String, done: (Boolean) -> Unit) {
        if (sessions[peerId]?.alive == true) { done(true); return }
        io.execute {
            val s = sessionFor(peerId)
            store.ui { done(s != null) }
        }
    }

    fun connectTo(host: String, port: Int, done: (String?) -> Unit) {
        io.execute {
            val id = openSession(host, port)?.peerId
            store.ui { done(id) }
        }
    }

    /** Подключиться к собеседнику по его ID через сервер-посредник (интернет). */
    fun connectToId(peerId: String, done: (String?) -> Unit) {
        io.execute {
            val id = if (peerId == store.myId) { lastConnectError = "connected to self"; null } else openRelay(peerId)?.peerId
            store.ui { done(id) }
        }
    }

    private fun openRelay(peerId: String): Session? = try {
        lastConnectError = null
        val s = Session(relay.dial(peerId), incoming = false)
        io.execute { s.run() }
        when {
            !s.ready.await(20, TimeUnit.SECONDS) -> { lastConnectError = "handshake timeout"; s.close(); null }
            !s.authenticated -> { lastConnectError = s.failReason ?: "handshake failed"; null }
            else -> s
        }
    } catch (e: Exception) {
        lastConnectError = e.message ?: e.javaClass.simpleName
        Log.w(TAG, "relay connect $peerId failed: ${e.message}"); null
    }

    fun reconnect(peerId: String) { io.execute { sessionFor(peerId) } }

    private fun openSession(host: String, port: Int): Session? = try {
        lastConnectError = null
        val sock = Socket()
        sock.connect(InetSocketAddress(host, port), 6000)
        val s = Session(Conn.of(sock), incoming = false)
        io.execute { s.run() }
        when {
            !s.ready.await(10, TimeUnit.SECONDS) -> { lastConnectError = "handshake timeout"; s.close(); null }
            !s.authenticated -> { lastConnectError = s.failReason ?: "handshake failed"; null }
            else -> s
        }
    } catch (e: Exception) {
        lastConnectError = "${e.javaClass.simpleName}: ${e.message}"
        Log.w(TAG, "connect $host:$port failed: ${e.message}"); null
    }

    private fun sessionFor(peerId: String): Session? {
        sessions[peerId]?.let { if (it.alive) return it }
        if (store.keyWarnings.containsKey(peerId)) return null
        val p = store.peer(peerId) ?: return null
        val host = p.host
        if (host == null && !relay.enabled) return null
        if (!connecting.add(peerId)) return null
        try {
            if (host != null && host.startsWith("bt:")) { if (btAllowed()) openBt(host.removePrefix("bt:")) }
            else if (host != null) openSession(host, p.port)
            // Напрямую не вышло (другая сеть, мобильный интернет) — через посредника
            if (sessions[peerId]?.alive != true && relay.enabled && relay.isOnlineState) openRelay(peerId)
        } finally { connecting.remove(peerId) }
        return sessions[peerId]?.takeIf { it.alive }
    }

    private fun retryAll() {
        val msgs = store.messagesSnapshot()
        val direct = msgs.filter { it.outgoing && it.status == MsgStatus.PENDING && !store.isGroup(it.peerId) }.map { it.peerId }
        val group = msgs.filter { it.pendingTo.isNotEmpty() && relayAllowed(it) }.flatMap { it.pendingTo }
        val queued = outbox.filterValues { it.isNotEmpty() }.keys
        (direct + group + queued).toSet().forEach { pid -> if (!isOnline(pid)) io.execute { sessionFor(pid) } }
    }

    /** После установления сеанса: служебные события, личные сообщения, групповые сообщения. */
    private fun onConnected(pid: String) {
        io.execute {
            val s = sessions[pid] ?: return@execute
            runCatching { s.send(avatarHashMsg()) }   // старые версии просто проигнорируют
            runCatching { s.send(badgeHashMsg()) }
            runCatching { s.send(pbgHashMsg()) }
            val msgs = store.messagesSnapshot()
            // Обмен знаниями «кто уже получил» — меньше повторов, и автор видит ✓✓, даже если доставил не он
            if (s.version >= 4) {
                val items = JSONArray()
                msgs.filter { it.pendingTo.isNotEmpty() && store.isGroup(it.peerId) &&
                        System.currentTimeMillis() - it.ts < RELAY_WINDOW_MS }
                    .takeLast(500)
                    .forEach { mm ->
                        val g = store.group(mm.peerId) ?: return@forEach
                        if (pid in g.members) items.put(JSONObject().put("id", mm.id)
                            .put("have", JSONArray(g.members.filter { it !in mm.pendingTo })))
                    }
                if (items.length() > 0) runCatching { s.send(JSONObject().put("t", "ghave").put("items", items)) }
            }
            // Сначала доставляем отложенные сообщения, затем накопленные служебные команды (read/edit/del),
            // чтобы получатель не получил отметку/удаление раньше самого сообщения.
            // Повторно отправляем не только PENDING, но и SENT: статус SENT означает лишь то, что
            // данные были успешно записаны в сокет на момент отправки — это не гарантирует, что
            // собеседник их реально получил и обработал (ack мог не дойти из-за разрыва связи,
            // убийства процесса получателя и т.п.). Без этого такие сообщения терялись навсегда.
            msgs.filter { it.peerId == pid && it.outgoing && it.status < MsgStatus.DELIVERED }.forEach { deliver(it) }
            msgs.filter { pid in it.pendingTo && relayAllowed(it) }.forEach { deliverGroupTo(it.id, pid) }
            outbox[pid]?.let { q ->
                synchronized(q) {
                    while (true) {
                        val o = q.peek() ?: break
                        if (o.has("gid") && s.version < 3) { q.poll(); continue }
                        try { s.send(o); q.poll() } catch (e: Exception) { break }
                    }
                }
            }
        }
    }


    fun send(chatId: String, kind: MsgKind, text: String = "", file: String? = null,
             fileName: String? = null, replyTo: String? = null, fwdFrom: String? = null,
             // Таймер исчезновения для этого конкретного сообщения (напр. «исчезающий файл»),
             // независимо от общего таймера чата. null = взять таймер чата как обычно.
             ttlOverride: Int? = null) {
        val g = store.group(chatId)
        if (g != null && g.left) return
        val ttl = ttlOverride ?: (g?.disappearSec ?: store.peer(chatId)?.disappearSec ?: 0)
        val now = System.currentTimeMillis()
        val targets = g?.members?.filter { it != store.myId } ?: emptyList()
        // В личных чатах таймер исчезновения запускается не сразу при отправке, а только когда
        // собеседник прочитает сообщение (см. Store.updateStatus/markRead). В группах нет события
        // "прочитано" от всех участников, поэтому для них таймер по-прежнему идёт с момента отправки.
        val m = ChatMessage(UUID.randomUUID().toString(), chatId, true, kind, text, file, now, MsgStatus.PENDING,
            fileName, replyTo, emptyMap(), false, if (ttl > 0 && g != null) now + ttl * 1000L else 0L, null, targets,
            null, ttl, fwdFrom = fwdFrom)
        store.addMessage(m)
        if (g == null) { io.execute { deliver(m) }; return }
        // Подписываем в фоне (хэш медиа может быть долгим), потом рассылаем
        io.execute {
            val sig = runCatching {
                val media = file?.let { store.media(it).takeIf { f -> f.exists() }?.readBytes() }
                b64(identity.sign(groupSigData(chatId, m.id, store.myId, now, kind.name, text, fileName, replyTo, ttl, media)))
            }.getOrNull()
            store.ui {
                if (sig != null) store.setSig(m.id, sig)
                targets.forEach { pid -> io.execute { deliverGroupTo(m.id, pid) } }
            }
        }
    }

    fun broadcastName() {
        io.execute { sessions.values.forEach { s -> runCatching { s.send(JSONObject().put("t", "name").put("name", store.myName)) } } }
    }

    /** Аватарка: при подключении шлём только хэш; картинку — если собеседник попросит (у него другая). */
    private fun avatarHashMsg() = JSONObject().put("t", "avatar_h").put("h", Avatars.hash(store.myId))
    private fun avatarMsg(): JSONObject {
        val b = Avatars.bytes(store.myId)
        val a = Avatars.animBytes(store.myId)
        return JSONObject().put("t", "avatar").put("data", if (b == null) "" else b64(b))
            .put("anim", if (a == null) "" else b64(a))
    }

    /** Своя аватарка изменилась — сообщаем всем, кто сейчас на связи. */
    fun broadcastAvatar() {
        io.execute { val m = avatarHashMsg(); sessions.values.forEach { s -> runCatching { s.send(m) } } }
    }

    // ---------- Значок рядом с именем: своя версия транслируется собеседникам ----------
    private fun badgeHashMsg() = JSONObject().put("t", "badge_h").put("h", IllusionApp.instance.themes.badgeHash(store.myId))
    private fun badgeMsg(): JSONObject {
        val themes = IllusionApp.instance.themes
        val b = themes.myBadgeSnapshot(store.myId)
        val img = themes.badgeImageBytes(store.myId)
        return JSONObject().put("t", "badge")
            .put("emoji", b?.emoji ?: "")
            .put("image", if (img == null) "" else b64(img))
    }
    /** Свой значок изменился — сообщаем всем, кто сейчас на связи. */
    fun broadcastBadge() {
        io.execute { val m = badgeHashMsg(); sessions.values.forEach { s -> runCatching { s.send(m) } } }
    }

    // ---------- Фон профиля: своя версия транслируется собеседникам ----------
    private fun pbgHashMsg() = JSONObject().put("t", "pbg_h").put("h", IllusionApp.instance.themes.profileBgHash(store.myId))
    private fun pbgMsg(): JSONObject {
        val themes = IllusionApp.instance.themes
        val b = themes.myProfileBgSnapshot(store.myId)
        val img = themes.profileBgImageBytes(store.myId)
        val vid = themes.profileBgVideoBytes(store.myId)
        return JSONObject().put("t", "pbg")
            .put("mode", b?.mode ?: "default")
            .put("icon", b?.icon ?: "")
            .put("image", if (img == null) "" else b64(img))
            .put("video", if (vid == null) "" else b64(vid))
            .put("fx", (b?.fx ?: 0f).toDouble())
            .put("fy", (b?.fy ?: 0f).toDouble())
    }
    /** Свой фон профиля изменился — сообщаем всем, кто сейчас на связи. */
    fun broadcastProfileBg() {
        io.execute { val m = pbgHashMsg(); sessions.values.forEach { s -> runCatching { s.send(m) } } }
    }

    private fun deliver(m: ChatMessage) {
        if (!delivering.add(m.id)) return
        try {
            if (!store.hasMessage(m.id)) return
            val s = sessionFor(m.peerId) ?: return
            s.send(payload(m))
            store.updateStatus(m.id, MsgStatus.SENT)
        } catch (e: Exception) {
            Log.w(TAG, "deliver failed: ${e.message}")
        } finally { delivering.remove(m.id) }
    }

    private fun deliverGroupTo(msgId: String, pid: String) {
        val key = "$msgId|$pid"
        if (!delivering.add(key)) return
        try {
            val m = store.message(msgId) ?: return
            if (pid !in m.pendingTo || !relayAllowed(m)) return
            val g = store.group(m.peerId) ?: return
            if (pid !in g.members || g.left) return
            val author = if (m.outgoing) store.myId else m.sender ?: return
            val s = sessionFor(pid) ?: return
            if (s.version < 3) return                            // участнику нужно обновить приложение — подождём
            if (author != store.myId && s.version < 4) return    // версия 1.2 не умеет принимать пересланное
            val o = payload(m, signed = true).put("gid", m.peerId).put("author", author)
                .put("seen", JSONArray(g.members.filter { it !in m.pendingTo }))
            m.sig?.let { o.put("sig", it) }
            s.send(o)
            // Отметка «получил» придёт подтверждением (ack); если ack потеряется — повторим при следующем подключении
            if (m.outgoing) store.updateStatus(msgId, MsgStatus.SENT)
            if (s.version < 4) store.markHave(msgId, listOf(pid))
        } catch (e: Exception) {
            Log.w(TAG, "group deliver failed: ${e.message}")
        } finally { delivering.remove(key) }
    }

    /** signed = true: групповое сообщение — отправляем исходный текст и исходный таймер, как подписал автор. */
    private fun payload(m: ChatMessage, signed: Boolean = false): JSONObject {
        val text = if (signed) m.origText ?: m.text else m.text
        val o = JSONObject().put("t", "msg").put("id", m.id).put("kind", m.kind.name).put("text", text).put("ts", m.ts)
        m.fileName?.let { o.put("fname", it) }
        m.replyTo?.let { o.put("reply", it) }
        m.fwdFrom?.let { o.put("fwd", it.take(64)) }     // старые версии просто не покажут пометку
        val ttl = if (signed) m.ttlSec.toLong() else if (m.expiresAt > 0) ((m.expiresAt - m.ts) / 1000).coerceAtLeast(1) else 0L
        if (ttl > 0) o.put("ttl", ttl)
        m.file?.let { name ->
            val f = store.media(name)
            if (f.exists()) { o.put("media", b64(f.readBytes())); o.put("ext", name.substringAfterLast('.', "bin")) }
        }
        // Если отправляемый стикер — из одного из НАШИХ наборов, прикладываем остальные стикеры
        // того же набора (имя + файлы), чтобы собеседник мог добавить себе весь набор, а не
        // только этот один стикер. Ограничиваем количество и суммарный размер, чтобы не раздувать
        // сообщение до неприличных размеров.
        if (m.kind == MsgKind.STICKER && m.file != null) {
            val pack = store.packs.firstOrNull { pk -> pk.stickers.any { it.file == m.file } }
            if (pack != null) {
                val siblings = pack.stickers.map { it.file }.filter { it != m.file }.distinct().take(29)
                val items = JSONArray()
                var total = 0L
                for (file in siblings) {
                    val sf = store.media(file)
                    if (!sf.exists()) continue
                    val bytes = sf.readBytes()
                    if (bytes.size > MAX_MEDIA || total + bytes.size > 6L * 1024 * 1024) continue
                    total += bytes.size
                    items.put(JSONObject().put("ext", file.substringAfterLast('.', "bin")).put("data", b64(bytes)))
                }
                if (items.length() > 0) o.put("pack", JSONObject().put("name", pack.name).put("items", items))
            }
        }
        if (m.kind == MsgKind.TEXT) {
            val em = JSONObject()
            val mine = store.emojisSnapshot()
            EMOJI_RE.findAll(m.text).map { it.groupValues[1] }.toSet().forEach { code ->
                mine.firstOrNull { it.code == code }?.let { e ->
                    val f = store.media(e.file)
                    if (f.exists()) em.put(code, b64(f.readBytes()))
                }
            }
            if (em.length() > 0) o.put("emojis", em)
        }
        return o
    }

    // ------------------------- Служебные события -------------------------
    private fun control(peerId: String, o: JSONObject, queueIfOffline: Boolean = true) {
        io.execute {
            val s = sessions[peerId]?.takeIf { it.alive }
            if (s != null) {
                if (o.has("gid") && s.version < 3) return@execute
                if (runCatching { s.send(o) }.isSuccess) return@execute
            }
            if (queueIfOffline) {
                val q = outbox.getOrPut(peerId) { ConcurrentLinkedQueue() }
                q.add(o)
                while (q.size > 500) q.poll()
                sessionFor(peerId)
            }
        }
    }

    /** Событие в чат: личный — одному собеседнику, групповой — каждому участнику (с полем gid). */
    private fun controlChat(chatId: String, o: JSONObject, queue: Boolean = true) {
        val g = store.group(chatId)
        if (g == null) { control(chatId, o, queue); return }
        if (g.left) return
        g.members.filter { it != store.myId }.forEach { pid -> control(pid, JSONObject(o.toString()).put("gid", g.id), queue) }
    }

    fun react(chatId: String, msgId: String, emoji: String?) {
        store.setReaction(msgId, store.myId, emoji)
        controlChat(chatId, JSONObject().put("t", "react").put("id", msgId).put("e", emoji ?: ""))
    }

    fun edit(chatId: String, msgId: String, text: String) {
        store.editMessage(msgId, text)
        controlChat(chatId, JSONObject().put("t", "edit").put("id", msgId).put("text", text))
    }

    /**
     * Переслать сообщения в другие чаты: медиа копируется (у копии свой файл), ответ не переносится,
     * у копии — пометка «Переслано от …» (имя автора оригинала; при повторной пересылке — первоисточник).
     */
    fun forward(messages: List<ChatMessage>, targets: List<String>, authorOf: (ChatMessage) -> String) {
        val list = messages.filter { it.kind != MsgKind.CALL }.sortedBy { it.ts }
        targets.forEach { chat ->
            list.forEach { m ->
                val file = m.file?.let { name ->
                    val f = store.media(name)
                    if (f.exists()) runCatching { store.saveMedia(f.readBytes(), name.substringAfterLast('.', "bin")) }.getOrNull() else null
                }
                if (m.file != null && file == null) return@forEach          // файл исходного сообщения уже удалён
                send(chat, m.kind, m.text, file, m.fileName, null, m.fwdFrom ?: authorOf(m))
            }
        }
    }

    /**
     * Закрепить / открепить. forAll — и у собеседника (во всей группе); иначе только у себя.
     * Старые версии событие «pin» просто проигнорируют.
     */
    fun pin(chatId: String, msgId: String, on: Boolean, forAll: Boolean) {
        store.setPinned(chatId, msgId, on)
        if (forAll) controlChat(chatId, JSONObject().put("t", "pin").put("id", msgId).put("on", on))
    }

    fun unpinAll(chatId: String, forAll: Boolean) {
        val ids = store.pins[chatId].orEmpty()
        store.clearPins(chatId)
        if (forAll) ids.forEach { id -> controlChat(chatId, JSONObject().put("t", "pin").put("id", id).put("on", false)) }
    }

    fun deleteForAll(chatId: String, msgId: String) {
        store.deleteMessage(msgId)
        controlChat(chatId, JSONObject().put("t", "del").put("id", msgId))
    }

    fun typing(chatId: String) = activity(chatId, "typing")

    /**
     * «Собеседник что-то делает»: typing — печатает, voice — записывает голосовое, video — записывает видеосообщение,
     * sticker — выбирает стикер, emoji — выбирает смайлик. Держится 5 с, поэтому повторяем раз в 3 с.
     * Старые версии поле act не знают и покажут «печатает…».
     */
    fun activity(chatId: String, act: String) =
        controlChat(chatId, JSONObject().put("t", "typing").put("act", act), queue = false)

    private val activityJobs = ConcurrentHashMap<String, java.util.concurrent.ScheduledFuture<*>>()

    /** Повторять действие в фоне, пока не вызовут stopActivity (или maxMs) — для съёмки видео в чужом приложении камеры. */
    fun startActivity(chatId: String, act: String, maxMs: Long) {
        stopActivity(chatId)
        val until = System.currentTimeMillis() + maxMs
        activityJobs[chatId] = timer.scheduleWithFixedDelay({
            if (System.currentTimeMillis() > until) stopActivity(chatId) else runCatching { activity(chatId, act) }
        }, 0, 3, TimeUnit.SECONDS)
    }

    fun stopActivity(chatId: String) { activityJobs.remove(chatId)?.cancel(false) }

    fun markRead(chatId: String, ids: List<String>) {
        if (ids.isEmpty()) return
        store.markRead(ids)
        if (!store.isGroup(chatId)) control(chatId, JSONObject().put("t", "read").put("ids", JSONArray(ids)))
    }

    fun setTimer(chatId: String, sec: Int) {
        if (store.isGroup(chatId)) {
            store.updateGroup(chatId) { it.copy(disappearSec = sec) }
            controlChat(chatId, JSONObject().put("t", "gtimer").put("sec", sec))
        } else {
            store.updatePeer(chatId) { it.copy(disappearSec = sec) }
            control(chatId, JSONObject().put("t", "timer").put("sec", sec))
        }
    }

    /** Сигнал звонка — только если собеседник в сети прямо сейчас. */
    fun signal(pid: String, o: JSONObject, onFail: () -> Unit = {}) {
        io.execute {
            val s = sessions[pid]?.takeIf { it.alive && it.version >= 3 }
            val ok = s != null && runCatching { s.send(o) }.isSuccess
            if (!ok) store.ui(onFail)
        }
    }

    // ------------------------- Группы -------------------------
    fun createGroup(name: String, memberIds: List<String>): String {
        val g = Group("g:" + UUID.randomUUID().toString(), name.ifBlank { "Group" }.take(40), store.myId,
            (listOf(store.myId) + memberIds).distinct())
        store.upsertGroup(g)
        sendGroupInfo(g)
        return g.id
    }

    fun renameGroup(gid: String, name: String) {
        val g = store.group(gid) ?: return
        val ng = g.copy(name = name.take(40))
        store.upsertGroup(ng); sendGroupInfo(ng)
    }

    fun addMembers(gid: String, ids: List<String>) {
        val g = store.group(gid) ?: return
        val ng = g.copy(members = (g.members + ids).distinct())
        store.upsertGroup(ng); sendGroupInfo(ng)
    }

    fun removeMember(gid: String, id: String) {
        val g = store.group(gid) ?: return
        if (g.owner != store.myId || id == store.myId) return
        val ng = g.copy(members = g.members - id)
        store.upsertGroup(ng); sendGroupInfo(ng, extra = listOf(id))
    }

    fun leaveGroup(gid: String) {
        val g = store.group(gid) ?: return
        g.members.filter { it != store.myId }.forEach { control(it, JSONObject().put("t", "gleave").put("gid", gid)) }
        store.upsertGroup(g.copy(left = true, members = g.members - store.myId))
    }

    private fun sendGroupInfo(g: Group, extra: List<String> = emptyList()) {
        val arr = JSONArray()
        g.members.forEach { id ->
            if (id == store.myId) {
                arr.put(JSONObject().put("id", id).put("name", store.myName).put("port", PORT).put("ik", identity.publicB64))
            } else {
                val p = store.peer(id)
                val o = JSONObject().put("id", id).put("name", p?.name ?: "?").put("port", p?.port ?: PORT)
                p?.host?.takeIf { !it.startsWith("bt:") }?.let { o.put("host", it) }
                p?.identityKey?.let { o.put("ik", it) }
                arr.put(o)
            }
        }
        val info = JSONObject().put("t", "ginfo").put("gid", g.id).put("name", g.name).put("owner", g.owner)
            .put("members", arr).put("dis", g.disappearSec)
        (g.members + extra).distinct().filter { it != store.myId }.forEach { control(it, JSONObject(info.toString())) }
    }

    private fun onGroupInfo(pid: String, m: JSONObject) {
        val gid = m.optString("gid").trim()
        if (!store.isGroup(gid) || store.isTombstoned(gid)) return
        val existing = store.group(gid)
        if (existing != null && pid !in existing.members) return
        val arr = m.optJSONArray("members") ?: return
        val list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        val ids = list.map { it.optString("id").trim() }
            .filter { it.isNotEmpty() && !store.isGroup(it) && it != TRASH_ID }
            .distinct()
        if (pid !in ids && existing == null) return
        for (o in list) {
            val id = o.optString("id").trim()
            if (id.isEmpty() || id == store.myId || store.isGroup(id) || id == TRASH_ID) continue
            val known = store.peer(id)
            val port = o.optInt("port", PORT).takeIf { it in 1..65535 } ?: PORT
            store.touchPeer(id,
                if (known == null || id == pid) o.optString("name").take(40).ifEmpty { null } else null,
                if (known?.host == null) o.optString("host").take(64).ifEmpty { null } else null,
                if (known == null) port else null,
                o.optString("ik").ifEmpty { null },
                contact = false)
        }
        // Удалять участников может только создатель; остальные могут только добавлять
        val owner = existing?.owner ?: m.optString("owner", pid).ifBlank { pid }
        val finalIds = if (existing == null || pid == owner) ids else (existing.members + ids).distinct()
        val name = m.optString("name").take(40).ifEmpty { existing?.name ?: "Group" }
        val dis = m.optInt("dis", existing?.disappearSec ?: 0).coerceIn(0, MAX_TTL_SEC)
        val left = store.myId !in finalIds
        store.upsertGroup(Group(gid, name, owner, finalIds, dis, left))
    }

    // ------------------------- Сеанс -------------------------
    private inner class Session(private val conn: Conn, private val incoming: Boolean) {
        private val input = DataInputStream(BufferedInputStream(conn.input))
        private val output = DataOutputStream(BufferedOutputStream(conn.output))
        private val keyPair: KeyPair = KeyPairGenerator.getInstance("EC")
            .apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        private var key: SecretKeySpec? = null
        private val writeLock = Any()
        val ready = CountDownLatch(1)
        @Volatile var peerId: String? = null
        @Volatile var alive = true
        @Volatile var authenticated = false
        @Volatile var version = 0
        @Volatile var peerIk: String? = null
        @Volatile var failReason: String? = null

        private fun writeFrame(b: ByteArray) {
            synchronized(writeLock) { output.writeInt(b.size); output.write(b); output.flush() }
        }

        private fun readFrame(): ByteArray {
            val n = input.readInt()
            if (n <= 0 || n > MAX_FRAME) throw IOException("bad frame size $n")
            val b = ByteArray(n)
            input.readFully(b)
            return b
        }

        fun send(o: JSONObject) {
            val k = key ?: throw IOException("no session key")
            val iv = ByteArray(12).also { rnd.nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv))
            writeFrame(iv + c.doFinal(o.toString().toByteArray(Charsets.UTF_8)))
        }

        private fun receive(): JSONObject {
            val b = readFrame()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, b, 0, 12))
            return JSONObject(String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8))
        }

        fun close() { alive = false; conn.close() }

        fun run() {
            var registeredId: String? = null
            try {
                val myEpk = keyPair.public.encoded
                val hello = JSONObject().put("t", "hello").put("v", PROTOCOL_VERSION)
                    .put("id", store.myId).put("name", store.myName).put("port", PORT)
                    .put("pk", b64(myEpk)).put("ik", identity.publicB64)
                writeFrame(hello.toString().toByteArray(Charsets.UTF_8))

                val h = JSONObject(String(readFrame(), Charsets.UTF_8))
                if (h.optString("t") != "hello") throw IOException("bad hello")
                version = h.optInt("v", 1)
                if (version < MIN_PROTOCOL) throw IOException("peer uses old protocol v$version")
                val pid = h.optString("id").trim()
                if (pid.isEmpty() || pid == store.myId || store.isGroup(pid) || pid == TRASH_ID)
                    throw IOException("bad peer id")
                val theirEpk = unb64(h.getString("pk"))
                val theirIk = unb64(h.getString("ik"))

                val peerPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(theirEpk))
                val ka = KeyAgreement.getInstance("ECDH")
                ka.init(keyPair.private); ka.doPhase(peerPub, true)
                key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(ka.generateSecret()), "AES")

                send(JSONObject().put("t", "auth").put("sig", b64(identity.sign(myEpk + theirEpk))))
                val a = receive()
                if (a.optString("t") != "auth" || !Identity.verify(theirIk, theirEpk + myEpk, unb64(a.optString("sig"))))
                    throw IOException("authentication failed")

                val ikB64 = b64(theirIk)
                val known = store.peer(pid)?.identityKey
                if (known != null && known != ikB64) {
                    store.ui { store.keyWarnings[pid] = ikB64 }
                    throw IOException("identity key changed for $pid")
                }
                authenticated = true
                conn.onAuthenticated()
                peerIk = ikB64

                val initiator = if (incoming) pid else store.myId
                val preferred = minOf(pid, store.myId)
                var replaced: Session? = null
                var rejected = false
                synchronized(sessions) {
                    val existing = sessions[pid]
                    if (existing != null && existing.alive && existing !== this && initiator != preferred) {
                        rejected = true
                    } else {
                        sessions[pid] = this
                        replaced = existing?.takeIf { it !== this }
                    }
                }
                if (rejected) {
                    peerId = pid
                    return
                }
                peerId = pid
                registeredId = pid
                replaced?.close()

                // Не перетираем сохранённый LAN/VPN хост Bluetooth-адресом bt:...
                val remoteHost = conn.remote?.takeIf { !it.startsWith("bt:") || store.peer(pid)?.host == null }
                store.touchPeer(pid, h.optString("name", "?").take(40), remoteHost, h.optInt("port", PORT), ikB64,
                    contact = store.peer(pid)?.contact ?: true)
                store.setOnline(pid, true)
                ready.countDown()
                onConnected(pid)

                while (alive) handle(pid, receive())
            } catch (e: Throwable) {
                if (failReason == null) failReason = e.message ?: e.javaClass.simpleName
                Log.i(TAG, "session closed: ${e.message}")
            } finally {
                close()
                ready.countDown()
                registeredId?.let { id -> if (sessions.remove(id, this)) store.setOnline(id, false) }
            }
        }

        /** Проверить групповое поле: вернуть chatId или null, если событие надо игнорировать. */
        private fun chatOf(pid: String, m: JSONObject): String? {
            val gid = m.optString("gid", "")
            if (gid.isEmpty()) return pid
            if (!store.isGroup(gid)) return null
            val g = store.group(gid) ?: return null
            return if (pid in g.members) gid else null
        }

        private fun handle(pid: String, m: JSONObject) {
            val t = m.optString("t")
            when (t) {
                "msg" -> {
                    val id = m.optString("id").trim()
                    if (id.isEmpty()) return
                    val gid = m.optString("gid", "")
                    val author = if (gid.isEmpty()) pid else m.optString("author", pid).ifBlank { pid }
                    var chatId: String? = pid
                    if (gid.isNotEmpty()) {
                        // Удалённая группа или я из неё вышел — подтверждаем, чтобы пересыльщик успокоился, и молча игнорируем
                        val g = store.group(gid)
                        if (!store.isGroup(gid) || store.isTombstoned(gid) || g?.left == true) {
                            send(JSONObject().put("t", "ack").put("id", id)); return
                        }
                        chatId = when {
                            g == null -> {
                                if (author.isBlank() || store.isGroup(author) || author == TRASH_ID) return
                                store.upsertGroup(Group(gid, "…", author, listOf(author, pid, store.myId).distinct()))
                                gid
                            }
                            pid in g.members && author in g.members -> gid
                            else -> null      // список участников ещё не обновился — пусть пришлют позже
                        }
                        if (chatId == null) return
                    }
                    if (store.knows(id)) { send(JSONObject().put("t", "ack").put("id", id)); return }

                    val kind = runCatching { MsgKind.valueOf(m.optString("kind", "TEXT")) }.getOrDefault(MsgKind.TEXT)
                        .let { if (it == MsgKind.CALL) MsgKind.TEXT else it }
                    val mediaB64 = m.optString("media", "")
                    val mediaBytes = if (mediaB64.isNotEmpty()) {
                        if (mediaB64.length > MAX_MEDIA * 4 / 3 + 32) return
                        tryUnb64(mediaB64)?.takeIf { it.size <= MAX_MEDIA } ?: return
                    } else null
                    val text = m.optString("text", "").take(20_000)
                    val fname = m.optString("fname", "").replace('/', '_').replace('\\', '_').take(120).ifEmpty { null }
                    val reply = m.optString("reply", "").ifEmpty { null }
                    val fwd = m.optString("fwd", "").take(64).ifEmpty { null }
                    val ttl = m.optInt("ttl", 0).coerceIn(0, MAX_TTL_SEC)
                    val now = System.currentTimeMillis()
                    val ts = m.optLong("ts", now)
                    val sig = m.optString("sig", "").ifEmpty { null }

                    if (gid.isNotEmpty()) {
                        // Подлинность: подпись автора. Без подписи принимаем только от самого автора (версия 1.2).
                        val ok = if (sig == null) author == pid else {
                            val ikBytes = (if (author == pid) peerIk else store.peer(author)?.identityKey)?.let { tryUnb64(it) }
                            val sigBytes = tryUnb64(sig)
                            ikBytes != null && sigBytes != null && Identity.verify(ikBytes,
                                groupSigData(gid, id, author, ts, kind.name, text, fname, reply, ttl, mediaBytes), sigBytes)
                        }
                        if (!ok) { Log.w(TAG, "group msg $id: bad signature (author=$author via=$pid)"); return }
                    }
                    if (received.size > 5000) received.clear()
                    if (!received.add(id)) { send(JSONObject().put("t", "ack").put("id", id)); return }

                    val ext = m.optString("ext", "bin").filter { it.isLetterOrDigit() }.take(8)
                    val file = mediaBytes?.let { store.saveMedia(it, ext) }
                    m.optJSONObject("emojis")?.let { eo ->
                        eo.keys().forEach { code ->
                            if (CODE_RE.matches(code)) tryUnb64(eo.optString(code))?.let { store.importEmojiIfMissing(code, it) }
                        }
                    }
                    // Кому я помогу доставить (только подписанные сообщения, если пересылка включена)
                    val relayTo = if (gid.isEmpty() || sig == null || !relayEnabled || now - ts > RELAY_WINDOW_MS) emptyList() else {
                        val seen = m.optJSONArray("seen")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).ifEmpty { null } } }?.toSet() ?: emptySet()
                        (store.group(gid)?.members ?: emptyList()).filter { it != store.myId && it != author && it != pid && it !in seen }
                    }
                    val cid = chatId!!
                    // Как и при отправке: в личных чатах входящее исчезающее сообщение не начинает
                    // отсчёт сразу по получению — таймер стартует только когда оно будет прочитано.
                    val msg = ChatMessage(id, cid, false, kind, text, file, ts, MsgStatus.DELIVERED, fname, reply,
                        emptyMap(), false, if (ttl > 0 && gid.isNotEmpty()) now + ttl * 1000L else 0L,
                        if (gid.isNotEmpty()) author else null, relayTo, sig, ttl, fwdFrom = fwd)
                    store.addMessage(msg)
                    // Если к стикеру приложен весь набор отправителя — сохраняем остальные стикеры
                    // на диск и запоминаем их (только в памяти, не переживает перезапуск) за id этого
                    // сообщения, чтобы при тапе можно было предложить добавить сразу весь набор,
                    // а не только этот один стикер.
                    if (kind == MsgKind.STICKER && file != null) {
                        m.optJSONObject("pack")?.let { pk ->
                            val name = pk.optString("name").ifBlank { "?" }
                            val items = pk.optJSONArray("items")
                            val siblings = if (items != null) (0 until minOf(items.length(), 29)).mapNotNull { i ->
                                val it0 = items.optJSONObject(i) ?: return@mapNotNull null
                                val ext = it0.optString("ext", "bin").filter { c -> c.isLetterOrDigit() }.take(8)
                                val bytes = tryUnb64(it0.optString("data"))?.takeIf { b -> b.size <= MAX_MEDIA } ?: return@mapNotNull null
                                store.saveMedia(bytes, ext)
                            } else emptyList()
                            if (siblings.isNotEmpty()) store.cacheReceivedPack(id, name, listOf(file) + siblings)
                        }
                    }
                    store.ui {
                        relayTo.forEach { target -> io.execute { deliverGroupTo(id, target) } }
                        store.typing.remove(cid)
                        val visible = store.appForeground && store.activeChat == cid
                        if (!visible) {
                            store.incUnread(cid)
                            val s = IllusionApp.instance.langs.currentStringsSnapshot()
                            val title = if (gid.isNotEmpty()) store.chatName(cid) + " · " + (store.peer(author)?.name ?: "?")
                                        else store.peer(pid)?.name ?: "?"
                            Notifier.message(context, cid, title, preview(msg, s))
                        }
                    }
                    send(JSONObject().put("t", "ack").put("id", id))
                }
                "ghave" -> m.optJSONArray("items")?.let { a ->
                    for (i in 0 until minOf(a.length(), 1000)) {
                        val item = a.optJSONObject(i) ?: continue
                        val msg = store.message(item.optString("id")) ?: continue
                        val g = store.group(msg.peerId) ?: continue
                        if (pid !in g.members) continue
                        val have = item.optJSONArray("have")?.let { h ->
                            (0 until h.length()).mapNotNull { h.optString(it).ifEmpty { null } }
                        } ?: continue
                        store.markHave(msg.id, have.filter { it in g.members })
                    }
                }
                "ack" -> {
                    val id = m.optString("id")
                    if (id.isEmpty()) return
                    val msg = store.message(id) ?: return
                    if (store.isGroup(msg.peerId)) {
                        val members = store.group(msg.peerId)?.members ?: return
                        if (pid in members) store.markHave(id, listOf(pid))
                    } else if (msg.peerId == pid) {
                        store.updateStatus(id, MsgStatus.DELIVERED)
                    }
                }
                "read" -> m.optJSONArray("ids")?.let { a ->
                    for (i in 0 until a.length()) {
                        val rid = a.optString(i)
                        if (rid.isNotEmpty() && store.message(rid)?.peerId == pid) {
                            store.updateStatus(rid, MsgStatus.READ)
                        }
                    }
                }
                "react" -> {
                    val chat = chatOf(pid, m) ?: return
                    val id = m.optString("id")
                    if (id.isNotEmpty() && store.message(id)?.peerId == chat)
                        store.setReaction(id, pid, m.optString("e").take(16).ifEmpty { null })
                }
                "edit" -> {
                    val chat = chatOf(pid, m) ?: return
                    val id = m.optString("id")
                    val msg = if (id.isEmpty()) null else store.message(id)
                    if (msg != null && msg.peerId == chat && !msg.outgoing && (chat == pid || msg.sender == pid))
                        store.editMessage(id, m.optString("text").take(20_000))
                }
                "del" -> {
                    val chat = chatOf(pid, m) ?: return
                    val id = m.optString("id")
                    val msg = if (id.isEmpty()) null else store.message(id)
                    if (msg != null && msg.peerId == chat && (chat == pid || msg.sender == pid)) store.deleteMessage(id)
                }
                "pin" -> {
                    val chat = chatOf(pid, m) ?: return
                    val id = m.optString("id")
                    // Закрепить можно только сообщение из этого же чата
                    val msg = if (id.isEmpty()) null else store.message(id)
                    if (id.isNotEmpty() && (msg == null || msg.peerId == chat)) store.setPinned(chat, id, m.optBoolean("on", true))
                }
                "typing" -> {
                    val chat = chatOf(pid, m) ?: return
                    store.ui {
                        store.typing[chat] = System.currentTimeMillis()
                        store.typingWho[chat] = store.peer(pid)?.name ?: "?"
                        store.typingAct[chat] = m.optString("act", "typing").takeIf { it in ACTIVITIES } ?: "typing"
                    }
                }
                "timer" -> store.updatePeer(pid) { it.copy(disappearSec = m.optInt("sec").coerceIn(0, MAX_TTL_SEC)) }
                "gtimer" -> {
                    val chat = chatOf(pid, m) ?: return
                    if (chat != pid) store.updateGroup(chat) { it.copy(disappearSec = m.optInt("sec").coerceIn(0, MAX_TTL_SEC)) }
                }
                "ginfo" -> onGroupInfo(pid, m)
                "gleave" -> {
                    val gid = m.optString("gid")
                    store.group(gid)?.let { g -> if (pid in g.members) store.updateGroup(gid) { it.copy(members = it.members - pid) } }
                }
                "name" -> store.touchPeer(pid, m.optString("name").take(40).ifEmpty { null }, null, null)
                "avatar_h" -> {
                    val h = m.optString("h")
                    when {
                        h.isEmpty() -> Avatars.remove(pid)
                        h != Avatars.hash(pid) -> send(JSONObject().put("t", "avatar_req"))
                    }
                }
                "avatar_req" -> send(avatarMsg())
                "avatar" -> {
                    val d = m.optString("data")
                    val a = m.optString("anim")
                    when {
                        d.isEmpty() && a.isEmpty() -> Avatars.remove(pid)
                        a.isNotEmpty() && a.length <= Avatars.MAX_ANIM_BYTES * 4 / 3 + 16 -> tryUnb64(a)?.let { runCatching { Avatars.saveAnim(pid, it) } }
                        d.isNotEmpty() && d.length <= Avatars.MAX_BYTES * 4 / 3 + 16 -> tryUnb64(d)?.let { runCatching { Avatars.save(pid, it) } }
                    }
                }
                "badge_h" -> {
                    val h = m.optString("h")
                    val themes = IllusionApp.instance.themes
                    if (themes.peerBadgeNeedsUpdate(pid, h)) {
                        if (h.isEmpty()) themes.receivePeerBadge(pid, null, null) else send(JSONObject().put("t", "badge_req"))
                    }
                }
                "badge_req" -> send(badgeMsg())
                "badge" -> {
                    val themes = IllusionApp.instance.themes
                    val emoji = m.optString("emoji").ifEmpty { null }
                    val imgB64 = m.optString("image")
                    val img = if (imgB64.isNotEmpty() && imgB64.length <= 400 * 1024 * 4 / 3 + 16) tryUnb64(imgB64) else null
                    themes.receivePeerBadge(pid, if (img == null) emoji else null, img)
                }
                "pbg_h" -> {
                    val h = m.optString("h")
                    val themes = IllusionApp.instance.themes
                    if (themes.peerProfileBgNeedsUpdate(pid, h)) {
                        if (h.isEmpty()) themes.receivePeerProfileBg(pid, "default", null, null, null) else send(JSONObject().put("t", "pbg_req"))
                    }
                }
                "pbg_req" -> send(pbgMsg())
                "pbg" -> {
                    val themes = IllusionApp.instance.themes
                    val mode = m.optString("mode", "default")
                    val icon = m.optString("icon").ifEmpty { null }
                    val imgB64 = m.optString("image")
                    val vidB64 = m.optString("video")
                    val img = if (imgB64.isNotEmpty() && imgB64.length <= 3 * 1024 * 1024 * 4 / 3 + 16) tryUnb64(imgB64) else null
                    val vid = if (vidB64.isNotEmpty() && vidB64.length <= 8 * 1024 * 1024 * 4 / 3 + 16) tryUnb64(vidB64) else null
                    themes.receivePeerProfileBg(pid, mode, icon, img, vid,
                        m.optDouble("fx", 0.0).toFloat(), m.optDouble("fy", 0.0).toFloat())
                }
                else -> if (t.startsWith("call")) callHandler?.invoke(pid, m)
            }
        }
    }

    fun preview(m: ChatMessage, s: Strings): String = when (m.kind) {
        MsgKind.TEXT -> m.text
        MsgKind.VOICE -> "🎤 " + s["voice_message"]
        MsgKind.VIDEO -> "📹 " + s["video_message"]
        MsgKind.STICKER -> "🖼 " + s["sticker"]
        MsgKind.PHOTO -> "📷 " + s["photo"]
        MsgKind.FILE -> "📎 " + (m.fileName ?: s["file"])
        MsgKind.CALL -> callLabel(m, s)
    }

    /** Текст записи о звонке. Формат text: "<video 0|1>|<длительность, с>|<missed|>". */
    fun callLabel(m: ChatMessage, s: Strings): String {
        val p = m.text.split("|")
        val video = p.getOrNull(0) == "1"
        val dur = p.getOrNull(1)?.toLongOrNull() ?: 0L
        val missed = p.getOrNull(2) == "missed"
        val icon = if (video) "📹" else "📞"
        return when {
            missed -> "$icon " + s["call_missed"]
            dur > 0 -> "$icon " + (if (m.outgoing) s["call_out"] else s["call_in"]) + " · " + "%d:%02d".format(dur / 60, dur % 60)
            else -> "$icon " + s["call_cancelled"]
        }
    }
}
