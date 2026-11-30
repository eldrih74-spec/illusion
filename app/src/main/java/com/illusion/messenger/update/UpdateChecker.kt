package com.illusion.messenger.update

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.illusion.messenger.BuildConfig
import com.illusion.messenger.notify.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /** Текущее найденное обновление для показа баннера поверх UI (наблюдается в MainActivity). */
    var availableUpdate by mutableStateOf<UpdateResult.Available?>(null)
        private set

    @Volatile
    private var latestAvailable: UpdateResult.Available? = null
    private val main = Handler(Looper.getMainLooper())
    private val checkMutex = Mutex()

    private fun setAvailable(v: UpdateResult.Available?) {
        latestAvailable = v
        if (Looper.myLooper() == Looper.getMainLooper()) availableUpdate = v
        else main.post { availableUpdate = v }
    }

    suspend fun check(): UpdateResult = withContext(Dispatchers.IO) {
        var c: HttpURLConnection? = null
        try {
            c = (URL(BuildConfig.UPDATE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                // GitHub API требует User-Agent на ЛЮБОМ запросе и без него отвечает 403 Forbidden
                // (не связано с содержимым репозитория или релиза) — это самая частая причина этой ошибки здесь.
                setRequestProperty("User-Agent", "Illusion-Android-App")
            }
            if (c.responseCode != 200) {
                // При 403/429 (частый лимит GitHub API на мобильных IP) пробуем запасной путь без API —
                // через редирект страницы /releases/latest, у него нет лимита запросов.
                checkViaWebRedirect()?.let { return@withContext it }
                val detail = runCatching {
                    (c.errorStream ?: c.inputStream)?.bufferedReader()?.use { it.readText() }
                        ?.let { JSONObject(it).optString("message").ifEmpty { null } }
                }.getOrNull()
                return@withContext UpdateResult.Failed(if (detail != null) "HTTP ${c.responseCode}: $detail" else "HTTP ${c.responseCode}")
            }
            val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val tag = o.optString("tag_name").removePrefix("v")
            if (tag.isBlank()) return@withContext UpdateResult.UpToDate
            val releaseUrl = o.optString("html_url")
            var apkUrl: String? = null
            o.optJSONArray("assets")?.let { a ->
                for (i in 0 until a.length()) {
                    val asset = a.optJSONObject(i) ?: continue
                    if (asset.optString("name").endsWith(".apk")) {
                        apkUrl = asset.optString("browser_download_url").ifEmpty { null }
                        break
                    }
                }
            }
            if (isNewer(tag, BuildConfig.VERSION_NAME)) UpdateResult.Available(tag, releaseUrl, apkUrl, o.optString("body"))
            else UpdateResult.UpToDate
        } catch (e: Exception) {
            checkViaWebRedirect() ?: UpdateResult.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { c?.disconnect() }
        }
    }

    /** Запасной способ проверки релиза без GitHub REST API (через HTTP-редирект /releases/latest). */
    private fun checkViaWebRedirect(): UpdateResult? {
        var conn: HttpURLConnection? = null
        return try {
            val repo = Regex("repos/([^/]+/[^/]+)/releases").find(BuildConfig.UPDATE_URL)?.groupValues?.getOrNull(1)
                ?: return null
            conn = (URL("https://github.com/$repo/releases/latest").openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = false
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("User-Agent", "Illusion-Android-App")
            }
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location") ?: return null
            if (code !in 300..399 || !loc.contains("/releases/tag/")) return null
            val rawTag = loc.substringAfterLast("/releases/tag/").substringBefore('?').substringBefore('#')
            val tag = rawTag.removePrefix("v").ifBlank { return null }
            if (!isNewer(tag, BuildConfig.VERSION_NAME)) return UpdateResult.UpToDate
            val releaseUrl = if (loc.startsWith("http")) loc else "https://github.com$loc"
            val apkUrl = "https://github.com/$repo/releases/download/$rawTag/Illusion-$tag.apk"
            UpdateResult.Available(tag, releaseUrl, apkUrl, "")
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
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
    private const val CHECK_INTERVAL_MS = 15 * 60 * 1000L // проверяем не чаще раза в 15 минут при успешном ответе

    /** Версия, для которой пользователь уже закрыл баннер "Доступно обновление" — больше не показываем его повторно для этой же версии. */
    fun dismissedVersion(ctx: Context): String? =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("dismissed", null)

    fun dismiss(ctx: Context, version: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("dismissed", version).apply()
        if (latestAvailable?.version == version) setAvailable(null)
    }

    fun clearDismissed(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("dismissed").apply()
    }

    fun hideBanner() {
        setAvailable(null)
    }

    fun notifiedVersion(ctx: Context): String? =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("notified", null)

    private fun markNotified(ctx: Context, version: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("notified", version).apply()
    }

    /** Пора ли сделать автоматическую фоновую проверку обновлений (не чаще, чем раз в CHECK_INTERVAL_MS). */
    fun shouldAutoCheck(ctx: Context): Boolean {
        val last = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last_check", 0L)
        return System.currentTimeMillis() - last > CHECK_INTERVAL_MS
    }

    fun markChecked(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("last_check", System.currentTimeMillis()).apply()
    }

    /**
     * Проверяет обновление (в том числе из фона), обновляет баннер в приложении и один раз на версию
     * отправляет системное уведомление в шторку Android. При ошибке сети таймер НЕ сбрасывается,
     * чтобы следующая попытка при возвращении в приложение или появлении сети сработала сразу.
     */
    suspend fun checkAndNotify(ctx: Context, force: Boolean = false): UpdateResult = checkMutex.withLock {
        if (!force && !shouldAutoCheck(ctx)) return@withLock latestAvailable ?: UpdateResult.UpToDate
        val r = check()
        if (r !is UpdateResult.Failed) markChecked(ctx)
        when (r) {
            is UpdateResult.Available -> {
                if (force || r.version != dismissedVersion(ctx)) {
                    setAvailable(r)
                }
                if (r.version != notifiedVersion(ctx)) {
                    Notifier.updateAvailable(ctx, r.version, r.notes)
                    markNotified(ctx, r.version)
                }
            }
            UpdateResult.UpToDate -> {
                setAvailable(null)
                Notifier.cancelUpdate(ctx)
            }
            is UpdateResult.Failed -> Unit
        }
        r
    }

    /** Скачивает .apk в кэш приложения, сообщая прогресс 0f..1f. null — ошибка сети или сервера. */
    suspend fun downloadApk(ctx: Context, url: String, onProgress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        val dir = File(ctx.cacheDir, "apk").apply { mkdirs() }
        val tmp = File(dir, "illusion-update.apk.tmp")
        val out = File(dir, "illusion-update.apk")
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Illusion-Android-App")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val total = conn.contentLengthLong
            dir.listFiles()?.forEach { it.delete() }
            conn.inputStream.use { inp ->
                tmp.outputStream().use { os ->
                    val buf = ByteArray(32 * 1024)
                    var read = 0L
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        os.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            val p = (read.toFloat() / total).coerceIn(0f, 1f)
                            main.post { onProgress(p) }
                        }
                    }
                }
            }
            if (tmp.length() <= 0L) {
                tmp.delete()
                return@withContext null
            }
            if (!tmp.renameTo(out)) {
                tmp.copyTo(out, overwrite = true)
                tmp.delete()
            }
            out
        } catch (_: Exception) {
            runCatching { tmp.delete() }
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /** Открывает системный установщик для скачанного .apk. */
    fun install(ctx: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
        true
    }.getOrDefault(false)
}
