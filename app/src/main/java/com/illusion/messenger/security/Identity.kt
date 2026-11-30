package com.illusion.messenger.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Locale

/**
 * Постоянный ключ личности устройства (ECDSA P-256).
 * Закрытый ключ создаётся в аппаратном хранилище Android Keystore и НИКОГДА его не покидает.
 * На устройствах/прошивках, где AndroidKeyStore недоступен или сбоит при генерации EC-ключа,
 * используется программный запасной ключ EC P-256 в приватных настройках приложения.
 */
class Identity(private val context: Context? = null) {
    private val alias = "illusion_identity"
    private val ks: KeyStore? = runCatching {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    }.onFailure { Log.w("Identity", "AndroidKeyStore unavailable, using software fallback", it) }.getOrNull()

    @Volatile private var fallbackPriv: PrivateKey? = null
    @Volatile private var fallbackPub: ByteArray? = null

    init { ensureKey() }

    @Synchronized
    private fun ensureKey() {
        val k = ks
        if (k != null) {
            val ok = runCatching {
                if (!k.containsAlias(alias) || k.getCertificate(alias) == null) generate()
                k.getCertificate(alias)?.publicKey?.encoded != null
            }.getOrDefault(false)
            if (ok) return
        }
        ensureFallbackKey()
    }

    private fun generate() {
        val g = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        g.initialize(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )
        g.generateKeyPair()
    }

    private fun ensureFallbackKey() {
        if (fallbackPriv != null && fallbackPub != null) return
        val prefs = context?.applicationContext?.getSharedPreferences("illusion_identity_fallback", Context.MODE_PRIVATE)
        val kf = KeyFactory.getInstance("EC")
        if (prefs != null) {
            val privB64 = prefs.getString("priv", null)
            val pubB64 = prefs.getString("pub", null)
            if (!privB64.isNullOrBlank() && !pubB64.isNullOrBlank()) {
                val loaded = runCatching {
                    val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(privB64, Base64.NO_WRAP)))
                    val pub = Base64.decode(pubB64, Base64.NO_WRAP)
                    priv to pub
                }.getOrNull()
                if (loaded != null) {
                    fallbackPriv = loaded.first
                    fallbackPub = loaded.second
                    return
                }
            }
        }
        val pair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val priv = pair.private
        val pub = pair.public.encoded
        fallbackPriv = priv
        fallbackPub = pub
        prefs?.edit()
            ?.putString("priv", Base64.encodeToString(priv.encoded, Base64.NO_WRAP))
            ?.putString("pub", Base64.encodeToString(pub, Base64.NO_WRAP))
            ?.apply()
    }

    val publicKey: ByteArray
        get() {
            ensureKey()
            val hw = ks?.let { runCatching { it.getCertificate(alias)?.publicKey?.encoded }.getOrNull() }
            return hw ?: fallbackPub ?: ByteArray(0)
        }
    val publicB64: String get() = Base64.encodeToString(publicKey, Base64.NO_WRAP)

    @Synchronized fun sign(data: ByteArray): ByteArray {
        ensureKey()
        val hwSig = ks?.let { k ->
            runCatching {
                val key = (k.getKey(alias, null) as? PrivateKey) ?: run {
                    generate()
                    k.getKey(alias, null) as PrivateKey
                }
                Signature.getInstance("SHA256withECDSA").apply {
                    initSign(key)
                    update(data)
                }.sign()
            }.getOrNull()
        }
        if (hwSig != null) return hwSig
        ensureFallbackKey()
        val fb = fallbackPriv ?: return ByteArray(0)
        return runCatching {
            Signature.getInstance("SHA256withECDSA").apply {
                initSign(fb)
                update(data)
            }.sign()
        }.getOrDefault(ByteArray(0))
    }

    companion object {
        fun verify(pub: ByteArray, data: ByteArray, sig: ByteArray): Boolean = runCatching {
            val k = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(pub))
            val s = Signature.getInstance("SHA256withECDSA")
            s.initVerify(k); s.update(data); s.verify(sig)
        }.getOrDefault(false)

        /** Код безопасности: 30 цифр, одинаковый у обоих собеседников и постоянный. */
        fun safetyCode(a: ByteArray, b: ByteArray): String {
            val ea = Base64.encodeToString(a, Base64.NO_WRAP)
            val eb = Base64.encodeToString(b, Base64.NO_WRAP)
            val joined = if (ea < eb) a + b else b + a
            val d = MessageDigest.getInstance("SHA-256").digest(joined)
            return (0 until 6).joinToString(" ") { i ->
                val v = ((d[i * 3].toInt() and 0xff) shl 16) or ((d[i * 3 + 1].toInt() and 0xff) shl 8) or (d[i * 3 + 2].toInt() and 0xff)
                "%05d".format(Locale.US, v % 100000)
            }
        }
    }
}
