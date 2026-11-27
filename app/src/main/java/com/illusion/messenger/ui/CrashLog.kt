package com.illusion.messenger.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.BuildConfig
import com.illusion.messenger.i18n.LocalStrings
import java.io.File

/**
 * Отчёт о вылете: при падении текст ошибки сохраняется в файл, а при следующем запуске
 * «Иллюзия» показывает его с кнопкой «Скопировать» — его можно прислать разработчику.
 */
object CrashLog {
    private lateinit var file: File

    fun install(ctx: Context) {
        file = File(ctx.filesDir, "last_crash.txt")
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                file.writeText("Illusion ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) · " +
                    "${Build.MANUFACTURER} ${Build.MODEL}\nThread: ${thread.name}\n\n" + sw.toString().take(20_000))
            }
            prev?.uncaughtException(thread, e)
        }
    }

    fun take(): String? = if (::file.isInitialized && file.exists()) file.readText().also { file.delete() } else null
}

@Composable
fun CrashReportDialog() {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    var report by remember { mutableStateOf(CrashLog.take()) }
    val r = report ?: return
    AlertDialog(
        onDismissRequest = { report = null },
        title = { Text(s["crash_title"]) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(s["crash_hint"])
                Text(r, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier)
            }
        },
        confirmButton = { TextButton(onClick = { copyToClipboard(ctx, r); toast(ctx, s["copied"]); report = null }) { Text(s["crash_copy"]) } },
        dismissButton = { TextButton(onClick = { report = null }) { Text(s["close"]) } }
    )
}
