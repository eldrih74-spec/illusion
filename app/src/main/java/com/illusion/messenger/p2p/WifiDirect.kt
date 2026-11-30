package com.illusion.messenger.p2p

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/**
 * Связь без интернета и без роутера: Wi‑Fi Direct.
 * Телефоны создают собственную мини-сеть (группу). Владелец группы всегда имеет адрес 192.168.49.1,
 * клиент подключается к нему обычным TCP — дальше работает тот же протокол «Иллюзии».
 */
class WifiDirect(private val ctx: Context, private val node: P2PNode) {
    private val manager: WifiP2pManager? = ctx.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var started = false
    private val main = Handler(Looper.getMainLooper())
    private var connectGen = 0
    private var connectingHost: String? = null
    private val stopSearch = Runnable { searching = false }

    val devices = mutableStateListOf<WifiP2pDevice>()
    var searching by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set          // ключ строки: wd_connecting / wd_connected / wd_owner / ...
    var connectedPeer by mutableStateOf<String?>(null)      // id собеседника после успешного TCP-подключения
    var enabled by mutableStateOf(true); private set

    val supported: Boolean get() = manager != null

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(c: Context, i: Intent) {
            val m = manager ?: return
            val ch = channel ?: return
            when (i.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION ->
                    enabled = i.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1) == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> runCatching {
                    m.requestPeers(ch) { list ->
                        devices.clear()
                        devices.addAll(list.deviceList.distinctBy { it.deviceAddress })
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> runCatching {
                    m.requestConnectionInfo(ch) { info ->
                        if (info == null || !info.groupFormed) {
                            connectGen++
                            connectingHost = null
                            connectedPeer = null
                            if (status != "wd_connecting") status = ""
                            return@requestConnectionInfo
                        }
                        if (info.isGroupOwner) {
                            status = "wd_owner"          // ждём, пока клиент подключится к нам
                        } else {
                            val host = info.groupOwnerAddress?.hostAddress ?: return@requestConnectionInfo
                            if (connectingHost == host && (status == "wd_connecting" || status == "wd_connected")) return@requestConnectionInfo
                            connectingHost = host
                            val gen = ++connectGen
                            status = "wd_connecting"
                            tcpConnect(host, 3, gen)
                        }
                    }
                }
            }
        }
    }

    private fun tcpConnect(host: String, attempts: Int, gen: Int) {
        if (gen != connectGen) return
        node.connectTo(host, P2PNode.PORT) { id ->
            if (gen != connectGen) return@connectTo
            if (id != null) { status = "wd_connected"; connectedPeer = id }
            else if (attempts > 1) main.postDelayed({ tcpConnect(host, attempts - 1, gen) }, 2000)
            else { connectingHost = null; status = "wd_failed" }
        }
    }

    /** Подготовить (идемпотентно). Разрешения должны быть уже выданы. */
    fun start() {
        val m = manager ?: return
        if (started && channel != null) return
        val wasStarted = started
        channel = m.initialize(ctx, Looper.getMainLooper()) {
            started = false
            channel = null
            searching = false
            connectGen++
            connectingHost = null
            connectedPeer = null
            status = ""
        }
        started = channel != null
        if (!wasStarted && started) {
            val f = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            }
            runCatching { ContextCompat.registerReceiver(ctx, receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED) }
        }
    }

    @SuppressLint("MissingPermission")
    fun discover() {
        start()
        val m = manager ?: return
        val ch = channel ?: return
        main.removeCallbacks(stopSearch)
        searching = true
        runCatching {
            m.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {}
                override fun onFailure(reason: Int) { searching = false; status = "wd_failed" }
            })
        }.onFailure { searching = false; status = "wd_failed" }
        main.postDelayed(stopSearch, 30_000)
    }

    @SuppressLint("MissingPermission")
    fun connect(d: WifiP2pDevice) {
        val m = manager ?: return
        val ch = channel ?: return
        connectGen++
        connectingHost = null
        status = "wd_connecting"
        val cfg = WifiP2pConfig().apply {
            deviceAddress = d.deviceAddress
            @Suppress("DEPRECATION")
            wps.setup = WpsInfo.PBC
        }
        runCatching {
            m.connect(ch, cfg, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {}
                override fun onFailure(reason: Int) { status = "wd_failed" }
            })
        }.onFailure { status = "wd_failed" }
    }

    fun disconnect() {
        connectGen++
        connectingHost = null
        val m = manager ?: return
        val ch = channel ?: return
        runCatching {
            m.removeGroup(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() { status = ""; connectedPeer = null }
                override fun onFailure(reason: Int) {}
            })
        }
    }
}
