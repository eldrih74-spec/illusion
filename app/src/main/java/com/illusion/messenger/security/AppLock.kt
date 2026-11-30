package com.illusion.messenger.security

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** ПИН-код на вход. Хранится только солёный хэш PBKDF2 (100 000 итераций). */
class AppLock(context: Context) {
    private val prefs = context.getSharedPreferences("illusion_lock", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    private fun ui(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun hasPin() = prefs.contains("hash") && prefs.contains("salt")

    var enabled by mutableStateOf(hasPin())
        private set
    var locked by mutableStateOf(hasPin())
        private set
    var secure by mutableStateOf(prefs.getBoolean("secure", false))
        private set
    // Счётчик "принудительных" экранов, которые обязаны быть защищены от скриншота/записи экрана,
    // независимо от общей настройки "secure" — например, просмотр исчезающего фото/файла.
    // Счётчик, а не Boolean, т.к. такие просмотрщики теоретически могут открываться один из другого.
    var secureViews by mutableIntStateOf(0)
        private set
    fun pushSecureView() { ui { secureViews++ } }
    fun popSecureView() { ui { if (secureViews > 0) secureViews-- } }
    var blockedUntil by mutableLongStateOf(
        prefs.getLong("blocked_until", 0L).coerceAtMost(System.currentTimeMillis() + 30_000L)
    )
        private set
    val pinLength: Int get() = prefs.getInt("len", 4)

    private var leftAt = 0L
    private var fails = prefs.getInt("fails", 0)

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val encoded = Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP)
        prefs.edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", encoded)
            .putInt("len", pin.length)
            .remove("fails").remove("blocked_until")
            .apply()
        fails = 0
        ui { blockedUntil = 0L; enabled = true }
    }

    fun disable() {
        prefs.edit().remove("salt").remove("hash").remove("len").remove("fails").remove("blocked_until").apply()
        fails = 0
        ui { blockedUntil = 0L; enabled = false; locked = false }
    }

    fun check(pin: String): Boolean {
        val salt = prefs.getString("salt", null) ?: return false
        val stored = prefs.getString("hash", null) ?: return false
        val sBytes = runCatching { Base64.decode(salt, Base64.NO_WRAP) }.getOrNull() ?: return false
        val hBytes = runCatching { Base64.decode(stored, Base64.NO_WRAP) }.getOrNull() ?: return false
        return MessageDigest.isEqual(hash(pin, sBytes), hBytes)
    }

    /** Попытка разблокировки. После 5 ошибок — пауза 30 секунд. */
    fun unlock(pin: String): Boolean {
        val now = System.currentTimeMillis()
        if (blockedUntil > now + 30_000L) {
            ui { blockedUntil = 0L }
            prefs.edit().remove("blocked_until").apply()
        }
        if (now < blockedUntil) return false
        val ok = check(pin)
        if (ok) {
            fails = 0
            prefs.edit().remove("fails").remove("blocked_until").apply()
            ui { locked = false; blockedUntil = 0L }
        } else {
            fails++
            if (fails >= 5) {
                val until = now + 30_000L
                fails = 0
                prefs.edit().putInt("fails", 0).putLong("blocked_until", until).apply()
                ui { blockedUntil = until }
            } else {
                prefs.edit().putInt("fails", fails).apply()
            }
        }
        return ok
    }

    fun updateSecure(v: Boolean) { ui { secure = v }; prefs.edit().putBoolean("secure", v).apply() }

    fun onBackground() { leftAt = System.currentTimeMillis() }

    /** Блокируем, если пользователь отсутствовал больше минуты (выбор фото из галереи не блокирует). */
    fun onForeground() {
        if (enabled && leftAt > 0 && System.currentTimeMillis() - leftAt > 60_000) ui { locked = true }
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 100_000, 256)).encoded
}
