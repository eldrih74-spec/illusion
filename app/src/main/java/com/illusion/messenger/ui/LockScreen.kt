package com.illusion.messenger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LockScreen() {
    val lock = IllusionApp.instance.lock
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val len = lock.pinLength

    fun press(d: String) {
        if (busy || pin.length >= len) return
        pin += d
        error = null
        if (pin.length == len) {
            busy = true
            val attempt = pin
            scope.launch {
                val ok = withContext(Dispatchers.Default) { lock.unlock(attempt) }
                busy = false
                if (!ok) {
                    pin = ""
                    error = if (System.currentTimeMillis() < lock.blockedUntil) s["pin_blocked"] else s["wrong_pin"]
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color(t.primary)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Outlined.Lock, null, tint = Color.White, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(s["app_name"], color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(s["enter_pin"], color = Color.White.copy(alpha = 0.75f))
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(len) { i ->
                Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < pin.length) Color.White else Color.White.copy(alpha = 0.3f)))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(error ?: " ", color = Color(0xFFFFCDD2))
        Spacer(Modifier.height(20.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "<"))
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.size(76.dp).clip(CircleShape)
                            .background(if (k.isEmpty()) Color.Transparent else Color.White.copy(alpha = 0.12f))
                            .clickable(enabled = k.isNotEmpty()) { if (k == "<") pin = pin.dropLast(1) else press(k) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (k == "<") Icon(Icons.AutoMirrored.Outlined.Backspace, null, tint = Color.White)
                        else Text(k, color = Color.White, fontSize = 28.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (busy) Text(s["please_wait"], color = Color.White.copy(alpha = 0.7f))
    }
}
