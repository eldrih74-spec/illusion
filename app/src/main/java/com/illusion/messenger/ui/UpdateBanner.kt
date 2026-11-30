package com.illusion.messenger.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
// graphicsLayer находится в пакете androidx.compose.ui.graphics (как и везде в проекте) —
// предыдущий путь импорта (androidx.compose.ui.graphicsLayer) был тоже неверным.
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.IllusionTheme
import com.illusion.messenger.ui.icons.Ic
import com.illusion.messenger.update.UpdateChecker
import com.illusion.messenger.update.UpdateResult
import kotlinx.coroutines.launch

/**
 * Красивый всплывающий баннер "Доступно обновление" — отдельный от диалога ручной проверки
 * в настройках. Появляется сам, когда фоновая проверка находит более новую версию в релизах
 * GitHub, с градиентной карточкой, мягкой пульсацией значка и кнопками "Обновить"/"Не сейчас".
 * Закрытие баннера запоминает именно эту версию (UpdateChecker.dismiss), так что он не будет
 * навязчиво всплывать повторно, пока не выйдет версия ещё новее.
 */
@Composable
fun UpdateBanner(update: UpdateResult.Available, t: IllusionTheme, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    val pulse = rememberInfiniteTransition(label = "update_pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f, targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "scale"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp)),
        color = Color.Transparent
    ) {
        Box(
            Modifier
                .background(
                    Brush.linearGradient(listOf(Color(t.accent), Color(t.primary)))
                )
                .padding(14.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Ic.SystemUpdate, null, tint = Color.White,
                            modifier = Modifier.size(20.dp).graphicsLayer(scaleX = pulseScale, scaleY = pulseScale)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s["update_banner_title"], color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            s["update_banner_text"].replace("%s", update.version),
                            color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
                        )
                    }
                    if (!downloading) {
                        IconButton(onClick = { UpdateChecker.dismiss(ctx, update.version); onDismiss() }) {
                            Icon(Ic.Close, null, tint = Color.White.copy(alpha = 0.85f))
                        }
                    }
                }
                if (downloading) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = Color.White, trackColor = Color.White.copy(alpha = 0.25f)
                    )
                } else {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            s["not_now"], color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { UpdateChecker.dismiss(ctx, update.version); onDismiss() }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .clickable {
                                    if (update.apkUrl != null) {
                                        downloading = true; downloadProgress = 0f
                                        scope.launch {
                                            val file = UpdateChecker.downloadApk(ctx, update.apkUrl) { p -> downloadProgress = p }
                                            downloading = false
                                            if (file != null && UpdateChecker.install(ctx, file)) onDismiss()
                                        }
                                    } else {
                                        runCatching {
                                            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(update.url)))
                                        }
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s["update_now"], color = Color(t.primary), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
