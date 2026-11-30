package com.illusion.messenger.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.illusion.messenger.IllusionApp
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Зашифрованная резервная копия (.illb).
 * Формат: "ILLUSIONBK1" | соль 16 | базовый IV 12 | сегменты [флаг last 1 байт][длина 4][AES-256-GCM].
 * Ключ = PBKDF2-SHA256(пароль, соль, 150 000). Сегменты по 1 МБ — бэкап любого размера без нехватки памяти;
 * флаг last входит в AAD, поэтому обрезанный файл не примется.
 */
object Backup {
    private val MAGIC = "ILLUSIONBK1".toByteArray()
    private const val SEG = 1 shl 20
    private val NAME_RE = Regex("(meta|data|trash|themes|languages)\\.json|media/(?!\\.{1,2}$)[A-Za-z0-9._-]+")

    private fun key(pw: String, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pw.toCharArray(), salt, 150_000, 256)).encoded, "AES"
    )

    private fun iv(base: ByteArray, n: Long): ByteArray {
        val iv = base.copyOf()
        for (i in 0 until 8) iv[11 - i] = (iv[11 - i].toInt() xor ((n ushr (8 * i)) and 0xff).toInt()).toByte()
        return iv
    }

    private class EncOut(private val out: DataOutputStream, private val key: SecretKeySpec, private val base: ByteArray) : OutputStream() {
        private val buf = ByteArrayOutputStream()
        private var n = 0L
        private var closed = false
        override fun write(b: Int) { buf.write(b); if (buf.size() >= SEG) seg(false) }
        override fun write(b: ByteArray, off: Int, len: Int) { buf.write(b, off, len); if (buf.size() >= SEG) seg(false) }
        private fun seg(last: Boolean) {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv(base, n++)))
            c.updateAAD(byteArrayOf(if (last) 1 else 0))
            val ct = c.doFinal(buf.toByteArray())
            buf.reset()
            out.writeByte(if (last) 1 else 0); out.writeInt(ct.size); out.write(ct)
        }
        override fun close() {
            if (closed) return
            closed = true
            seg(true); out.flush(); out.close()
        }
    }

    private class DecIn(private val inp: DataInputStream, private val key: SecretKeySpec, private val base: ByteArray) : InputStream() {
        private var cur = ByteArray(0)
        private var pos = 0
        private var n = 0L
        private var done = false
        private fun next(): Boolean {
            if (done) return false
            val last = inp.readByte().toInt() == 1
            val len = inp.readInt()
            if (len < 16 || len > (64 shl 20)) throw IOException("bad segment")
            val ct = ByteArray(len); inp.readFully(ct)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv(base, n++)))
            c.updateAAD(byteArrayOf(if (last) 1 else 0))
            cur = c.doFinal(ct); pos = 0
            if (last) done = true
            return true
        }
        override fun read(): Int {
            while (pos >= cur.size) if (!next()) return -1
            return cur[pos++].toInt() and 0xff
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= cur.size) if (!next()) return -1
            val k = minOf(len, cur.size - pos)
            System.arraycopy(cur, pos, b, off, k); pos += k
            return k
        }
        override fun close() = inp.close()
    }

    /** Вызывать в фоновом потоке. */
    fun export(ctx: Context, uri: Uri, password: String) {
        val app = IllusionApp.instance
        app.store.flush()
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val base = ByteArray(12).also { rnd.nextBytes(it) }
        val os = ctx.contentResolver.openOutputStream(uri) ?: throw IOException("cannot open file")
        DataOutputStream(BufferedOutputStream(os)).use { dos ->
            dos.write(MAGIC); dos.write(salt); dos.write(base)
            ZipOutputStream(EncOut(dos, key(password, salt), base)).use { z ->
                z.setLevel(1)
                fun put(name: String, f: File) {
                    if (!f.exists() || !f.isFile) return
                    runCatching {
                        z.putNextEntry(ZipEntry(name))
                        f.inputStream().use { it.copyTo(z) }
                        z.closeEntry()
                    }.onFailure { runCatching { z.closeEntry() } }
                }
                z.putNextEntry(ZipEntry("meta.json"))
                z.write(JSONObject().put("v", 1).put("id", app.store.myId).put("name", app.store.myName).toString().toByteArray())
                z.closeEntry()
                put("data.json", File(ctx.filesDir, "data.json"))
                put("trash.json", File(ctx.filesDir, "trash.json"))
                put("themes.json", File(ctx.filesDir, "themes.json"))
                put("languages.json", File(ctx.filesDir, "languages.json"))
                app.store.mediaDir.listFiles()?.forEach { put("media/" + it.name, it) }
            }
        }
    }

    /** Вызывать в фоновом потоке. Бросает исключение при неверном пароле. После успеха — restartApp(). */
    fun restore(ctx: Context, uri: Uri, password: String) {
        val tmp = File(ctx.filesDir, "restore_tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        val store = IllusionApp.instance.store
        var froze = false
        try {
            (ctx.contentResolver.openInputStream(uri) ?: throw IOException("cannot open file")).use { raw ->
                val dis = DataInputStream(BufferedInputStream(raw))
                val magic = ByteArray(MAGIC.size); dis.readFully(magic)
                if (!magic.contentEquals(MAGIC)) throw IOException("not an Illusion backup")
                val salt = ByteArray(16).also { dis.readFully(it) }
                val base = ByteArray(12).also { dis.readFully(it) }
                ZipInputStream(DecIn(dis, key(password, salt), base)).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        if (!e.isDirectory && NAME_RE.matches(e.name)) {
                            val out = File(tmp, e.name)
                            if (out.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) {
                                out.parentFile?.mkdirs()
                                out.outputStream().use { z.copyTo(it) }
                            }
                        }
                        e = z.nextEntry
                    }
                }
            }
            val meta = JSONObject(File(tmp, "meta.json").readText())
            val restoredId = meta.getString("id")

            // Применяем: запрещаем Store писать на диск и подменяем файлы
            store.frozen = true
            froze = true
            store.flush()
            store.mediaDir.listFiles()?.forEach { it.delete() }
            File(tmp, "media").listFiles()?.forEach { it.copyTo(File(store.mediaDir, it.name), overwrite = true) }
            for (n in listOf("data.json", "trash.json", "themes.json", "languages.json")) {
                val src = File(tmp, n)
                val dst = File(ctx.filesDir, n)
                File(dst.path + ".bak").delete()
                File(dst.path + ".tmp").delete()
                if (src.exists()) src.copyTo(dst, overwrite = true) else dst.delete()
            }
            ctx.getSharedPreferences("illusion", Context.MODE_PRIVATE).edit()
                .putString("id", restoredId)
                .putString("name", meta.optString("name"))
                .commit()
        } catch (t: Throwable) {
            if (froze) store.frozen = false
            throw t
        } finally {
            tmp.deleteRecursively()
        }
    }

    fun restartApp(ctx: Context) {
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
        val comp = launch.component ?: return
        runCatching { ctx.startActivity(Intent.makeRestartActivityTask(comp)) }
        Runtime.getRuntime().exit(0)
    }
}
