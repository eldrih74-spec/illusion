package com.illusion.messenger.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.update.UpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Фоновая служба: держит процесс живым, чтобы P2P-узел принимал сообщения при закрытом приложении.
 * Сам узел запускается в IllusionApp.onCreate — служба лишь не даёт системе выгрузить процесс.
 */
class IllusionService : Service() {
    private var wifiLock: WifiManager.WifiLock? = null
    private var inCall = false
    private var callVideo = false
    private val svcScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        svcScope.launch {
            delay(4_000L)
            while (isActive) {
                runCatching { UpdateChecker.checkAndNotify(applicationContext) }
                delay(30 * 60 * 1000L)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CALL_START -> { inCall = true; callVideo = intent.getBooleanExtra("video", false) }
            ACTION_CALL_END -> {
                inCall = false
                if (!enabled(this)) {
                    if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
                    else @Suppress("DEPRECATION") stopForeground(true)
                    Notifier.cancelService(this)
                    stopSelf()
                    return START_NOT_STICKY
                }
                // иначе падаем дальше и переключаемся обратно на обычное неприметное уведомление
            }
            else -> {
                if (!inCall && !enabled(this)) {
                    if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
                    else @Suppress("DEPRECATION") stopForeground(true)
                    Notifier.cancelService(this)
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        val n = Notifier.serviceNotification(this)
        val startedFg = runCatching {
            if (Build.VERSION.SDK_INT >= 30 && inCall) {
                // Во время звонка служба получает права на микрофон/камеру — звонок не прервётся при сворачивании
                var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                if (callVideo) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                try { startForeground(Notifier.SERVICE_ID, n, type) }
                catch (_: Exception) { startForeground(Notifier.SERVICE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
            } else if (Build.VERSION.SDK_INT >= 29) {
                startForeground(Notifier.SERVICE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(Notifier.SERVICE_ID, n)
            }
        }.isSuccess
        if (!startedFg) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (wifiLock == null) {
            runCatching {
                @Suppress("DEPRECATION")
                wifiLock = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                    ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "illusion:bg")
                    ?.apply { setReferenceCounted(false); acquire() }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        svcScope.cancel()
        runCatching { wifiLock?.let { if (it.isHeld) it.release() } }
        wifiLock = null
        Notifier.cancelService(this)
        super.onDestroy()
    }

    companion object {
        const val ACTION_CALL_START = "com.illusion.messenger.CALL_START"
        const val ACTION_CALL_END = "com.illusion.messenger.CALL_END"

        fun callStarted(ctx: Context, video: Boolean) {
            runCatching {
                ContextCompat.startForegroundService(ctx,
                    Intent(ctx, IllusionService::class.java).setAction(ACTION_CALL_START).putExtra("video", video))
            }
        }
        fun callEnded(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, IllusionService::class.java).setAction(ACTION_CALL_END)) }
        }
        fun enabled(ctx: Context) = ctx.getSharedPreferences("illusion", Context.MODE_PRIVATE).getBoolean("bg", true)
        fun setEnabled(ctx: Context, v: Boolean) {
            ctx.getSharedPreferences("illusion", Context.MODE_PRIVATE).edit().putBoolean("bg", v).apply()
            if (v) start(ctx) else { stop(ctx); Notifier.cancelService(ctx) }
        }
        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, IllusionService::class.java)) }
        }
        fun stop(ctx: Context) { runCatching { ctx.stopService(Intent(ctx, IllusionService::class.java)) } }
    }
}

/** Автозапуск после перезагрузки телефона и после обновления приложения. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (IllusionService.enabled(context)) IllusionService.start(context) else Notifier.cancelService(context)
        }
    }
}
