package com.illusion.messenger.update

import com.illusion.messenger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateResult {
    data object UpToDate : UpdateResult
    data class Available(val version: String, val url: String, val notes: String) : UpdateResult
    data class Failed(val message: String) : UpdateResult
}

/** Проверка обновлений через GitHub Releases (адрес задаётся в app/build.gradle.kts → UPDATE_URL). */
object UpdateChecker {
    suspend fun check(): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val c = (URL(BuildConfig.UPDATE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (c.responseCode != 200) return@withContext UpdateResult.Failed("HTTP ${c.responseCode}")
            val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val tag = o.getString("tag_name").removePrefix("v")
            var url = o.optString("html_url")
            o.optJSONArray("assets")?.let { a ->
                for (i in 0 until a.length()) {
                    val asset = a.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk")) { url = asset.getString("browser_download_url"); break }
                }
            }
            if (isNewer(tag, BuildConfig.VERSION_NAME)) UpdateResult.Available(tag, url, o.optString("body"))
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
}
