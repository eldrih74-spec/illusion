package com.illusion.messenger.security

import android.content.Context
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

    var enabled by mutableStateOf(prefs.contains("hash"))
        private set
    var locked by mutableStateOf(prefs.contains("hash"))
        private set
    var secure by mutableStateOf(prefs.getBoolean("secure", false))
        private set
    // Счётчик "принудительных" экранов, которые обязаны быть защищены от скриншота/записи экрана,
    // независимо от общей настройки "secure" — например, просмотр исчезающего фото/файла.
    // Счётчик, а не Boolean, т.к. такие просмотрщики теоретически могут открываться один из другого.
    var secureViews by mutableIntStateOf(0)
        private set
    fun pushSecureView() { secureViews++ }
    fun popSecureView() { if (secureViews > 0) secureViews-- }
    var blockedUntil by mutableLongStateOf(0L)
        private set
    val pinLength: Int get() = prefs.getInt("len", 4)

    private var leftAt = 0L
    private var fails = 0

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
            .putInt("len", pin.length)
            .apply()
        enabled = true
    }

    fun disable() {
        prefs.edit().remove("salt").remove("hash").remove("len").apply()
        enabled = false; locked = false
    }

    fun check(pin: String): Boolean {
        val salt = prefs.getString("salt", null) ?: return false
        val stored = prefs.getString("hash", null) ?: return false
        return MessageDigest.isEqual(hash(pin, Base64.decode(salt, Base64.NO_WRAP)), Base64.decode(stored, Base64.NO_WRAP))
    }

    /** Попытка разблокировки. После 5 ошибок — пауза 30 секунд. */
    fun unlock(pin: String): Boolean {
        if (System.currentTimeMillis() < blockedUntil) return false
        val ok = check(pin)
        if (ok) { locked = false; fails = 0 }
        else if (++fails >= 5) { blockedUntil = System.currentTimeMillis() + 30_000; fails = 0 }
        return ok
    }

    fun updateSecure(v: Boolean) { secure = v; prefs.edit().putBoolean("secure", v).apply() }

    fun onBackground() { leftAt = System.currentTimeMillis() }

    /** Блокируем, если пользователь отсутствовал больше минуты (выбор фото из галереи не блокирует). */
    fun onForeground() {
        if (enabled && leftAt > 0 && System.currentTimeMillis() - leftAt > 60_000) locked = true
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 100_000, 256)).encoded
}
