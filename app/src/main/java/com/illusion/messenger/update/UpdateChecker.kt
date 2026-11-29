package com.illusion.messenger.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.illusion.messenger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateResult {
    data object UpToDate : UpdateResult
    /** [apkUrl] — прямая ссылка на .apk в релизе, если она есть; иначе можно только открыть страницу релиза ([url]) в браузере. */
    data class Available(val version: String, val url: String, val apkUrl: String?, val notes: String) : UpdateResult
    data class Failed(val message: String) : UpdateResult
}

/** Проверка обновлений через GitHub Releases (адрес задаётся в app/build.gradle.kts → UPDATE_URL). */
object UpdateChecker {
    suspend fun check(): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val c = (URL(BuildConfig.UPDATE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                // GitHub API требует User-Agent на ЛЮБОМ запросе и без него отвечает 403 Forbidden
                // (не связано с содержимым репозитория или релиза) — это самая частая причина этой ошибки здесь.
                setRequestProperty("User-Agent", "Illusion-Android-App")
            }
            if (c.responseCode != 200) {
                // При 403/429 тело ответа обычно содержит понятную причину (например "API rate limit exceeded") —
                // показываем её вместо голого кода, иначе непонятно, что делать дальше.
                val detail = runCatching {
                    (c.errorStream ?: c.inputStream)?.bufferedReader()?.use { it.readText() }
                        ?.let { JSONObject(it).optString("message").ifEmpty { null } }
                }.getOrNull()
                return@withContext UpdateResult.Failed(if (detail != null) "HTTP ${c.responseCode}: $detail" else "HTTP ${c.responseCode}")
            }
            val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val tag = o.getString("tag_name").removePrefix("v")
            val releaseUrl = o.optString("html_url")
            var apkUrl: String? = null
            o.optJSONArray("assets")?.let { a ->
                for (i in 0 until a.length()) {
                    val asset = a.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk")) { apkUrl = asset.getString("browser_download_url"); break }
                }
            }
            if (isNewer(tag, BuildConfig.VERSION_NAME)) UpdateResult.Available(tag, releaseUrl, apkUrl, o.optString("body"))
            else UpdateResult.UpToDate
        } catch (e: Exception) {
            UpdateResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split('.', '-').mapNotNull { it.toIntOrNull() }
        val l = local.split('.', '-').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private const val PREFS = "illusion_update"
    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L // не чаще раза в 6 часов, чтобы не долбить GitHub API при каждом запуске

    /** Версия, для которой пользователь уже закрыл баннер "Доступно обновление" — больше не показываем его повторно для этой же версии. */
    fun dismissedVersion(ctx: Context): String? =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("dismissed", null)

    fun dismiss(ctx: Context, version: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("dismissed", version).apply()
    }

    /** Пора ли сделать автоматическую фоновую проверку обновлений (не чаще, чем раз в CHECK_INTERVAL_MS). */
    fun shouldAutoCheck(ctx: Context): Boolean {
        val last = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last_check", 0L)
        return System.currentTimeMillis() - last > CHECK_INTERVAL_MS
    }

    fun markChecked(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("last_check", System.currentTimeMillis()).apply()
    }

    /** Скачивает .apk в кэш приложения, сообщая прогресс 0f..1f. null — ошибка сети или сервера. */
    suspend fun downloadApk(ctx: Context, url: String, onProgress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Illusion-Android-App")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val total = conn.contentLengthLong
            val dir = File(ctx.cacheDir, "apk").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "illusion-update.apk")
            conn.inputStream.use { inp ->
                out.outputStream().use { os ->
                    val buf = ByteArray(32 * 1024)
                    var read = 0L
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        os.write(buf, 0, n)
                        read += n
                        if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            out
        } catch (e: Exception) { null }
    }

    /** Открывает системный установщик для скачанного .apk. */
    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}
