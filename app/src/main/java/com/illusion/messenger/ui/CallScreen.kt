package com.illusion.messenger.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
            init(calls.egl, null)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
            if (local) { setMirror(true); setZOrderMediaOverlay(true) }
        }
    }
    DisposableEffect(renderer) {
        if (local) calls.bindLocal(renderer) else calls.bindRemote(renderer)
        onDispose {
            if (local) calls.bindLocal(null) else calls.bindRemote(null)
            renderer.release()
        }
    }
    AndroidView(factory = { renderer }, modifier = modifier)
}

@Composable
private fun RoundButton(icon: ImageVector, bg: Color, label: String? = null, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        if (label != null) { Spacer(Modifier.height(6.dp)); Text(label, color = Color.White, fontSize = 12.sp) }
    }
}

@Composable
fun CallScreen() {
    val app = IllusionApp.instance
    val calls = app.calls
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val pid = calls.peerId ?: return
    val name = app.store.peer(pid)?.name ?: "?"
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = System.currentTimeMillis() } }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.RECORD_AUDIO] == true) calls.accept() else toast(ctx, s["mic_permission"])
    }
    fun accept() {
        val need = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (calls.video) need += Manifest.permission.CAMERA
        permissions.launch(need.toTypedArray())
    }

    val status = when (calls.state) {
        CallState.INCOMING -> if (calls.video) s["incoming_video"] else s["incoming_audio"]
        CallState.OUTGOING -> s["calling"]
        CallState.CONNECTING -> s["call_connecting"]
        CallState.ACTIVE -> formatDuration(now - calls.connectedAt)
        CallState.IDLE -> ""
    }
    val showRemote = calls.video && calls.remoteVideo && calls.state == CallState.ACTIVE

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(t.primary), Color(0xFF101018)))
        )
    ) {
        if (calls.video && (calls.state == CallState.CONNECTING || calls.state == CallState.ACTIVE)) {
            if (showRemote) VideoView(local = false, modifier = Modifier.fillMaxSize())
            if (calls.cameraOn) VideoView(
                local = true,
                modifier = Modifier.systemBarsPadding().padding(16.dp).align(Alignment.TopEnd)
                    .size(110.dp, 160.dp).clip(RoundedCornerShape(14.dp))
            )
        }

        Column(
            Modifier.fillMaxWidth().systemBarsPadding().padding(top = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!showRemote) { Avatar(name, pid, 110.dp); Spacer(Modifier.height(18.dp)) }
            Text(name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(status, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp)
            Text("🔒 " + s["call_e2e"], color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
        }

        Column(Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = 40.dp)) {
            if (calls.state == CallState.INCOMING) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundButton(Icons.Rounded.CallEnd, Color(0xFFE53935), s["decline"]) { calls.decline() }
                    RoundButton(if (calls.video) Icons.Outlined.Videocam else Icons.Rounded.Call, Color(0xFF43A047), s["accept"]) { accept() }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundButton(if (calls.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                        if (calls.muted) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.18f)) { calls.toggleMute() }
                    RoundButton(Icons.AutoMirrored.Outlined.VolumeUp,
                        if (calls.speaker) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.18f)) { calls.toggleSpeaker() }
                    if (calls.video) {
                        RoundButton(if (calls.cameraOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff, Color.White.copy(alpha = 0.18f)) { calls.toggleCamera() }
                        RoundButton(Icons.Outlined.Cameraswitch, Color.White.copy(alpha = 0.18f)) { calls.switchCamera() }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    RoundButton(Icons.Rounded.CallEnd, Color(0xFFE53935), s["hang_up"]) { calls.hangup() }
                }
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}
