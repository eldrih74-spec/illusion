package com.illusion.messenger.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Locale

/**
 * Постоянный ключ личности устройства (ECDSA P-256).
 * Закрытый ключ создаётся в аппаратном хранилище Android Keystore и НИКОГДА его не покидает.
 * Им подписывается каждый сеанс → подменить собеседника незаметно нельзя.
 */
class Identity {
    private val alias = "illusion_identity"
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    init { ensureKey() }

    @Synchronized
    private fun ensureKey() {
        if (!ks.containsAlias(alias) || ks.getCertificate(alias) == null) generate()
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

    val publicKey: ByteArray
        get() {
            ensureKey()
            return ks.getCertificate(alias)?.publicKey?.encoded ?: ByteArray(0)
        }
    val publicB64: String get() = Base64.encodeToString(publicKey, Base64.NO_WRAP)

    @Synchronized fun sign(data: ByteArray): ByteArray {
        ensureKey()
        val key = (ks.getKey(alias, null) as? PrivateKey) ?: run {
            generate()
            ks.getKey(alias, null) as PrivateKey
        }
        val s = Signature.getInstance("SHA256withECDSA")
        s.initSign(key)
        s.update(data)
        return s.sign()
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
