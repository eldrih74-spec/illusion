package com.illusion.messenger.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.Strings
import com.illusion.messenger.ui.icons.Ic

/** «печатает…», «записывает голосовое…» и т.д.; в группе — с именем: «Аня записывает голосовое…». */
fun activityText(chatId: String, isGroup: Boolean, s: Strings): String {
    val store = IllusionApp.instance.store
    val label = when (store.typingAct[chatId]) {
        "voice" -> s["act_voice"]; "video" -> s["act_video"]; "sticker" -> s["act_sticker"]; "emoji" -> s["act_emoji"]
        else -> s["typing"]
    }
    return if (isGroup) (store.typingWho[chatId] ?: "") + " " + label else label
}

/** Живой значок действия: пульсирующий микрофон, камера, смайлик или стикер; для «печатает» — три бегущие точки. */
@Composable
fun ActivityIcon(act: String?, color: Color, size: Dp) {
    val tr = rememberInfiniteTransition(label = "act")
    if (act == null || act == "typing") {
        // Три точки «волной», как в Telegram
        val ph by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "dots")
        Row(Modifier.height(size), horizontalArrangement = Arrangement.spacedBy(size * 0.14f), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                val k = ((ph - i * 0.18f + 1f) % 1f)
                val up = if (k < 0.5f) k * 2f else (1f - k) * 2f          // 0 → 1 → 0
                Box(Modifier.size(size * 0.26f).graphicsLayer { translationY = -up * size.toPx() * 0.22f; alpha = 0.45f + 0.55f * up }
                    .clip(CircleShape).background(color))
            }
        }
        return
    }
    val pulse by tr.animateFloat(0.35f, 1f, infiniteRepeatable(tween(550), RepeatMode.Reverse), label = "p")
    val scale by tr.animateFloat(0.88f, 1.08f, infiniteRepeatable(tween(550), RepeatMode.Reverse), label = "s")
    val icon = when (act) { "voice" -> Ic.Mic; "video" -> Ic.Videocam; "emoji" -> Ic.EmojiEmotions; else -> Ic.Collections }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        // у голосового — расходящийся «звук» за микрофоном
        if (act == "voice") Box(Modifier.size(size).graphicsLayer { scaleX = 0.6f + 0.6f * pulse; scaleY = 0.6f + 0.6f * pulse; alpha = 0.35f * (1f - pulse) + 0.05f }
            .clip(CircleShape).background(color))
        Icon(icon, null, tint = color, modifier = Modifier.size(size).graphicsLayer { alpha = pulse; scaleX = scale; scaleY = scale })
    }
}

/** Строка действия: живой значок + текст. */
@Composable
fun ActivityLine(chatId: String, isGroup: Boolean, s: Strings, color: Color, fontSize: TextUnit, modifier: Modifier = Modifier) {
    val act = IllusionApp.instance.store.typingAct[chatId]
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ActivityIcon(act, color, (fontSize.value + 2).dp)
        Spacer(Modifier.width(5.dp))
        Text(activityText(chatId, isGroup, s), color = color, fontSize = fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
