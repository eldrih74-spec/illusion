package com.illusion.messenger.ui

import com.illusion.messenger.ui.icons.Ic
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.call.CallState
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.delay
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
private fun VideoView(local: Boolean, modifier: Modifier) {
    val calls = IllusionApp.instance.calls
    val ctx = LocalContext.current
    val renderer = remember {
        SurfaceViewRenderer(ctx).apply {
            runCatching {
                init(calls.egl, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                if (local) { setMirror(true); setZOrderMediaOverlay(true) }
            }
        }
    }
    DisposableEffect(renderer) {
        if (local) calls.bindLocal(renderer) else calls.bindRemote(renderer)
        onDispose {
            if (local) calls.bindLocal(null) else calls.bindRemote(null)
            runCatching { renderer.release() }
        }
    }
    AndroidView(factory = { renderer }, modifier = modifier)
}

@Composable
private fun RoundButton(icon: ImageVector, bg: Color, label: String? = null, size: Dp = 58.dp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        if (label != null) {
            Spacer(Modifier.height(6.dp))
            Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PulsingAvatar(name: String, peerId: String, pulsing: Boolean, accent: Color) {
    val inf = rememberInfiniteTransition(label = "aura")
    val p1 by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "p1"
    )
    val p2 by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, delayMillis = 900, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "p2"
    )
    Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
        if (pulsing) {
            listOf(p1, p2).forEach { p ->
                Box(
                    Modifier.size(110.dp)
                        .graphicsLayer {
                            val scale = 1f + p * 0.55f
                            scaleX = scale
                            scaleY = scale
                            alpha = (1f - p) * 0.4f
                        }
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.55f))
                )
            }
        }
        Avatar(name, peerId, 110.dp)
    }
}

@Composable
fun CallScreen() {
    val app = IllusionApp.instance
    val calls = app.calls
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val hasMic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasMic) calls.accept() else toast(ctx, s["mic_permission"])
    }
    val pid = calls.peerId ?: return
    val name = app.store.peer(pid)?.name ?: "?"
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = System.currentTimeMillis() } }
    fun accept() {
        val need = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (calls.video) need += Manifest.permission.CAMERA
        val missing = need.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) calls.accept() else permissions.launch(missing.toTypedArray())
    }

    val status = when (calls.state) {
        CallState.INCOMING -> if (calls.video) s["incoming_video"] else s["incoming_audio"]
        CallState.OUTGOING -> s["calling"]
        CallState.CONNECTING -> s["call_connecting"]
        CallState.ACTIVE -> formatDuration(if (calls.connectedAt > 0L) (now - calls.connectedAt).coerceAtLeast(0L) else 0L)
        CallState.IDLE -> ""
    }
    val showRemote = calls.video && calls.remoteVideo && calls.state == CallState.ACTIVE
    val bgTransition = rememberInfiniteTransition(label = "callBg")
    val bgShift by bgTransition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "shift"
    )
    val topBg = lerp(Color(t.primary), Color(t.accent).copy(alpha = 0.85f), bgShift * 0.45f)
    val midBg = lerp(Color(0xFF141824), Color(t.primary).copy(alpha = 0.4f), bgShift * 0.3f)

    val density = LocalDensity.current
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var pipOffset by remember { mutableStateOf(Offset.Zero) }
    var pipInitialized by remember { mutableStateOf(false) }
    val animPip by animateOffsetAsState(
        targetValue = pipOffset,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pip"
    )

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { size ->
                containerSize = size
                if (!pipInitialized && size.width > 0 && size.height > 0) {
                    val pipW = with(density) { 112.dp.toPx() }
                    val margin = with(density) { 16.dp.toPx() }
                    val topMargin = with(density) { 56.dp.toPx() }
                    pipOffset = Offset(size.width - pipW - margin, topMargin)
                    pipInitialized = true
                }
            }
            .background(Brush.verticalGradient(listOf(topBg, midBg, Color(0xFF0B0D14))))
    ) {
        if (calls.video && (calls.state == CallState.CONNECTING || calls.state == CallState.ACTIVE)) {
            if (showRemote) VideoView(local = false, modifier = Modifier.fillMaxSize())
            if (calls.cameraOn) {
                val pipW = with(density) { 112.dp.toPx() }
                val pipH = with(density) { 160.dp.toPx() }
                val margin = with(density) { 16.dp.toPx() }
                val topMargin = with(density) { 56.dp.toPx() }
                val bottomMargin = with(density) { 190.dp.toPx() }
                val maxX = (containerSize.width - pipW - margin).coerceAtLeast(margin)
                val maxY = (containerSize.height - pipH - bottomMargin).coerceAtLeast(topMargin)
                Box(
                    Modifier.offset { IntOffset(animPip.x.roundToInt(), animPip.y.roundToInt()) }
                        .size(112.dp, 160.dp)
                        .shadow(12.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .pointerInput(containerSize) {
                            detectDragGestures(
                                onDrag = { change, drag ->
                                    change.consume()
                                    pipOffset = Offset(
                                        (pipOffset.x + drag.x).coerceIn(margin, maxX),
                                        (pipOffset.y + drag.y).coerceIn(topMargin, maxY)
                                    )
                                },
                                onDragEnd = {
                                    val snapX = if (pipOffset.x + pipW / 2f < containerSize.width / 2f) margin else maxX
                                    val snapY = if (pipOffset.y + pipH / 2f < containerSize.height / 2f) topMargin else maxY
                                    pipOffset = Offset(snapX, snapY)
                                }
                            )
                        }
                ) {
                    VideoView(local = true, modifier = Modifier.fillMaxSize())
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().systemBarsPadding().padding(top = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!showRemote) {
                PulsingAvatar(name, pid, pulsing = calls.state != CallState.ACTIVE, accent = Color(t.accent))
                Spacer(Modifier.height(10.dp))
            }
            Text(name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(status, color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
            Spacer(Modifier.height(2.dp))
            Text("🔒 " + s["call_e2e"], color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
        }

        Box(
            Modifier.align(Alignment.BottomCenter)
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White.copy(alpha = 0.12f))
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(32.dp))
                .padding(horizontal = 14.dp, vertical = 18.dp)
        ) {
            if (calls.state == CallState.INCOMING) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundButton(Ic.CallEnd, Color(0xFFE53935), s["decline"], size = 62.dp) { calls.decline() }
                    RoundButton(if (calls.video) Ic.Videocam else Ic.Call, Color(0xFF43A047), s["accept"], size = 62.dp) { accept() }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RoundButton(
                            if (calls.muted) Ic.MicOff else Ic.Mic,
                            if (calls.muted) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.18f),
                            s["mute_mic"]
                        ) { calls.toggleMute() }
                        RoundButton(
                            Ic.VolumeUp,
                            if (calls.speaker) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.18f),
                            s["speaker"]
                        ) { calls.toggleSpeaker() }
                        if (calls.video) {
                            RoundButton(
                                if (calls.cameraOn) Ic.Videocam else Ic.VideocamOff,
                                Color.White.copy(alpha = 0.18f),
                                s["camera"]
                            ) { calls.toggleCamera() }
                            RoundButton(
                                Ic.Cameraswitch,
                                Color.White.copy(alpha = 0.18f),
                                s["flip_camera"]
                            ) { calls.switchCamera() }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    RoundButton(Ic.CallEnd, Color(0xFFE53935), s["end_call"], size = 62.dp) { calls.hangup() }
                }
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}
