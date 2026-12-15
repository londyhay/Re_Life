package com.example.slowphone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.util.Log.e
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat.getSystemService
import com.example.slowphone.ui.theme.OverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var currentApp: String? = null
    private val overlay by lazy { OverlayController(this) }
    private val settings by lazy { SettingsStore(this) }

    @Volatile
    private var nextWaitAt = 0

    private var vpnOn = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        createNotificationChannel()

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Slowphone")
            .setContentText("使用状況を監視しています")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)

        //二重起動を防ぐ
        val isRunning = monitorJob?.isActive == true
        if (!isRunning) {
            vpnOn = false
            stopService(Intent(this, SlowVpnService::class.java))
            nextWaitAt = if (settings.waitCount == 0) {
                settings.limitSeconds
            } else {
                settings.usedSeconds + GRACE_SECONDS
            }
            monitorJob = scope.launch {
                while (isActive) {
                    resetIfNewDay()
                    updateVpn(settings.usedSeconds >= settings.limitSeconds)
                    getForegroundApp(this@MonitorService)?.let { currentApp = it}

                    val app = currentApp
                    val isTarget = app != null && app in settings.targetPackages

                    //対象アプリを離れたら、待機画面をすぐ消す
                    if (overlay.isShowing && !isTarget) {
                        overlay.hide()
                    }

                    if (isTarget && !overlay.isShowing) {
                        settings.usedSeconds += 2
                        Log.d("Slowphone", "対象アプリ使用: ${settings.usedSeconds}秒")

                        if (settings.usedSeconds >= nextWaitAt) {
                            if (Settings.canDrawOverlays(this@MonitorService)) {
                                settings.waitCount++
                                val waitSeconds = minOf(5 * settings.waitCount, 60)
                                Log.d("Slowphone", "待機画面: ${waitSeconds}秒")
                                overlay.show(waitSeconds) {
                                    nextWaitAt = settings.usedSeconds + GRACE_SECONDS
                                }
                            } else {
                                Log.d("Slowphone", "オーバーレイの許可がありません")
                            }
                        }
                    }
                    delay(2000)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        overlay.hide()
        stopService(Intent(this, SlowVpnService::class.java))
        scope.cancel()
        super.onDestroy()
    }

    private fun resetIfNewDay() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (settings.usageData != today) {
            settings.usageData = today
            settings.usedSeconds = 0
            settings.waitCount = 0
            nextWaitAt = settings.limitSeconds
        }
    }

    private fun updateVpn(overLimit: Boolean) {
        if (overLimit && !vpnOn) {
            // VPNの許可ダイアログは、サービスの中からは出せない
            if (VpnService.prepare(this) == null) {
                startService(Intent(this, SlowVpnService::class.java))
                vpnOn = true
                Log.d("Slowphone", "通信制限: オン")
            } else  {
                Log.d("Slowphone", "VPNの許可がありません")
            }
        } else if (!overLimit && vpnOn) {
            stopService(Intent(this, SlowVpnService::class.java))
            vpnOn = false
            Log.d("Slowphone", "通信制限: オフ")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "監視サービス",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
         }
    }

    companion object {
        private const val GRACE_SECONDS = 10
        private const val CHANNEL_ID = "monitor_channel"
        private const val NOTIFICATION_ID = 1
    }
}