package com.illusion.messenger.p2p

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * WebSocket как обычный поток байтов для [Conn].
 * Каждый flush() уходит кусками по 256 КБ — посредник и OkHttp не любят огромные сообщения.
 */
class WsPipe {
    @Volatile var ws: WebSocket? = null
    @Volatile var closed = false
    private val queue = LinkedBlockingQueue<ByteArray>()
    private val eof = ByteArray(0)

    fun push(b: ByteArray) { if (b.isNotEmpty()) queue.put(b) }
    fun end() { closed = true; queue.offer(eof) }

    val input: InputStream = object : InputStream() {
        private var cur: ByteArray? = null
        private var pos = 0
        private fun fill(): Boolean {
            while (true) {
                val c = cur
                if (c != null && pos < c.size) return true
                val b = queue.take()
                if (b === eof) { queue.offer(eof); return false }
                cur = b; pos = 0
            }
        }
        override fun read(): Int = if (!fill()) -1 else (cur!![pos++].toInt() and 0xff)
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val c = cur!!
            val n = minOf(len, c.size - pos)
            System.arraycopy(c, pos, b, off, n)
            pos += n
            return n
        }
    }

    val output: OutputStream = object : OutputStream() {
        private val buf = ByteArrayOutputStream()
        override fun write(b: Int) { buf.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { buf.write(b, off, len) }
        override fun flush() {
            if (buf.size() == 0) return
            val w = ws ?: throw IOException("relay not connected")
            val data = buf.toByteArray()
            buf.reset()
            var off = 0
            while (off < data.size) {
                if (closed) throw IOException("relay closed")
                // не переполняем очередь OkHttp (лимит 16 МБ): ждём, пока уйдёт
                var waited = 0
                while (w.queueSize() > 4L * 1024 * 1024) {
                    if (closed || waited > 60_000) throw IOException("relay stalled")
                    Thread.sleep(20); waited += 20
                }
                val n = minOf(CHUNK, data.size - off)
                if (!w.send(data.toByteString(off, n))) throw IOException("relay closed")
                off += n
            }
        }
        override fun close() { runCatching { flush() } }
    }

    companion object { const val CHUNK = 256 * 1024 }
}

/**
 * Связь через интернет: сервер-посредник (relay/relay.py) сводит два телефона и пересылает байты.
 * Шифрование и проверка собеседника остаются прежними (сеанс P2PNode), посредник видит только шифротекст.
 */
class RelayClient(private val myId: () -> String, private val onIncoming: (Conn) -> Unit) {
    private val http = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val main = Handler(Looper.getMainLooper())
    private val sched = Executors.newSingleThreadScheduledExecutor()
    private val acceptExec = Executors.newCachedThreadPool()

    @Volatile var url: String = ""
        private set
    /** off | connecting | online | error: … */
    var status by mutableStateOf("off")
        private set
    @Volatile private var statusSnap = "off"
    @Volatile private var control: WebSocket? = null
    @Volatile private var backoff = 2L
    @Volatile private var generation = 0

    val enabled get() = url.isNotEmpty()
    val isOnlineState get() = statusSnap == "online"

    private fun updateStatus(s: String) {
        statusSnap = s
        if (Looper.myLooper() == Looper.getMainLooper()) status = s
        else main.post { status = s }
    }

    @Synchronized
    fun configure(raw: String) {
        url = normalize(raw)
        generation++
        control?.cancel(); control = null
        backoff = 2
        if (url.isEmpty()) { updateStatus("off"); return }
        connectControl(generation)
    }

    /** Сеть появилась снова — не ждём следующей попытки. */
    @Synchronized
    fun kick() {
        if (enabled && statusSnap != "online" && statusSnap != "connecting") {
            generation++
            control?.cancel(); control = null
            backoff = 2
            connectControl(generation)
        }
    }

    private fun normalize(u: String): String {
        var s = u.trim()
        if (s.isEmpty()) return ""
        s = when {
            s.startsWith("https://") -> "wss://" + s.removePrefix("https://")
            s.startsWith("http://") -> "ws://" + s.removePrefix("http://")
            s.startsWith("ws://") || s.startsWith("wss://") -> s
            else -> "wss://$s"
        }.trimEnd('/')
        if (!s.endsWith("/ws")) s += "/ws"
        return s
    }

    @Synchronized
    private fun connectControl(gen: Int) {
        if (gen != generation || url.isEmpty()) return
        updateStatus("connecting")
        val req = try { Request.Builder().url(url).build() } catch (e: Exception) { updateStatus("error: bad address"); return }
        val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
        // Сервер не ответил (спящий бесплатный сервер, неверный адрес, прокси) — не ждём вечно
        sched.schedule({
            if (gen == generation && statusSnap == "connecting") { timedOut.set(true); control?.cancel() }
        }, 75, TimeUnit.SECONDS)
        control = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("t", "listen").put("id", myId()).toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val m = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (m.optString("t")) {
                    "listening" -> {
                        synchronized(this@RelayClient) {
                            if (gen == generation) { updateStatus("online"); backoff = 2 }
                        }
                    }
                    "incoming" -> {
                        val tok = m.optString("token")
                        if (tok.isNotBlank()) acceptExec.execute { accept(tok) }
                    }
                    "err" -> {
                        synchronized(this@RelayClient) {
                            if (gen == generation) updateStatus("error: " + m.optString("e"))
                        }
                    }
                }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { retry(gen, "closed") }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                retry(gen, when {
                    timedOut.get() -> "server did not respond"
                    response != null -> "HTTP ${response.code}" + if (response.code == 404) " (wrong address?)" else ""
                    else -> t.message ?: t.javaClass.simpleName
                })
            }
        })
    }

    @Synchronized
    private fun retry(gen: Int, why: String) {
        if (gen != generation) return
        updateStatus("error: $why")
        val d = backoff
        backoff = minOf(backoff * 2, 60)
        sched.schedule({ connectControl(gen) }, d, TimeUnit.SECONDS)
    }

    /** Открыть отдельное соединение для одного сеанса. Блокирует до 25 с. */
    private fun open(hello: JSONObject): Conn {
        val u = url
        if (u.isEmpty()) throw IOException("relay not configured")
        val ready = CountDownLatch(1)
        val err = AtomicReference<String?>(null)
        val pipe = WsPipe()
        val ws = http.newWebSocket(Request.Builder().url(u).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(hello.toString()) }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val m = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (m.optString("t")) {
                    "ok" -> ready.countDown()
                    "err" -> { err.compareAndSet(null, m.optString("e")); ready.countDown() }
                }
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { pipe.push(bytes.toByteArray()) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); pipe.end() }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { pipe.end(); ready.countDown() }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                err.compareAndSet(null, response?.let { "HTTP ${it.code}" } ?: (t.message ?: t.javaClass.simpleName))
                pipe.end(); ready.countDown()
            }
        })
        pipe.ws = ws
        if (!ready.await(25, TimeUnit.SECONDS)) { ws.cancel(); throw IOException("relay timeout") }
        err.get()?.let { ws.cancel(); throw IOException("relay $it") }
        if (pipe.closed) throw IOException("relay closed")
        return Conn(pipe.input, pipe.output, null, { pipe.end(); ws.close(1000, null) })
    }

    fun dial(peerId: String): Conn =
        open(JSONObject().put("t", "dial").put("to", peerId).put("from", myId()))

    private fun accept(token: String) {
        try { onIncoming(open(JSONObject().put("t", "accept").put("token", token))) }
        catch (e: Exception) { Log.w("Relay", "accept failed: ${e.message}") }
    }
}
