package com.example.slowphone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat.getSystemService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    private var vpnOn = false
    private var vpnWarned = false
    private val settings by lazy { SettingsStore(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        createChannels()

        val notification = NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setContentTitle("Slowphone")
            .setContentText("使用状況を監視しています")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)

        // 二重起動を防ぐ
        val isRunning = monitorJob?.isActive == true
        if (!isRunning) {
            //前回のVPNが残っていた時のために、一旦止める
            vpnOn = false
            stopService(Intent(this, SlowVpnService::class.java))
            monitorJob = scope.launch {
                while (isActive) {
                    resetIfNewDay()
                    getForegroundApp(this@MonitorService)?.let { currentApp = it}

                    if (settings.mode == 1) {
                        // タイマー: 終了時刻まで低速
                        val remainingMs = settings.timerEndAt - System.currentTimeMillis()
                        updateThrottle(remainingMs > 0)
                    } else {
                        // 一日の上限: 対象のアプリの利用時間を数えて、超えたらその日は低速
                        val app = currentApp
                        if (app != null && app in settings.targetPackages) {
                            settings.usedSeconds += 2
                            Log.d("Slowphone", "対象アプリ使用: ${settings.usedSeconds}秒")
                        }
                        updateThrottle(settings.usedSeconds >= settings.limitSeconds)
                    }
                    delay(2000)
                }
            }
        }
        return START_STICKY
    }

    private fun updateThrottle(shouldThrottle: Boolean) {
        if (shouldThrottle && !vpnOn) {
            // VPNの許可ダイアログは、サービスの中からは出せない
            if (VpnService.prepare(this) == null) {
                startService(Intent(this, SlowVpnService::class.java))
                vpnOn = true
                vpnWarned = false
                if (settings.mode == 1){
                    val end = SimpleDateFormat("HH:mm", Locale.JAPAN).format(Date(settings.timerEndAt))
                    notifyUser("タイマー開始しました。 ${end}まで、対象アプリの通信が遅くなります。")
                } else {
                    notifyUser("今日の使用時間が上限に達しました。 今日はこのあと、対象アプリの通信が遅くなります。")
                }
            } else {
                Log.d("Slowphone", "VPNの許可がありません。")
                if (!vpnWarned) {
                    vpnWarned = true
                    notifyUser("通信を遅くするには、VPNの許可が必要です。アプリを開いて「通信制限テスト開始」で許可してください。")
                }
            }
        } else if (!shouldThrottle && vpnOn) {
            stopService(Intent(this, SlowVpnService::class.java))
            vpnOn = false
            if (settings.mode == 1) {
                notifyUser("タイマーが終了しました。通信制限を解除しました。")
            } else {
                notifyUser("通信制限を解除しました。")
            }
        }
    }

    private fun resetIfNewDay() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (settings.usageData != today) {
            settings.usageData = today
            settings.usedSeconds = 0
        }
    }

    private fun notifyUser(text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_INFO)
            .setContentTitle("Slowphone")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setAutoCancel(true)
            .build()

        getSystemService(NotificationManager::class.java).notify(NOTICE_ID, notification)
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_MONITOR, "監視サービス", NotificationManager.IMPORTANCE_LOW)
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_INFO, "お知らせ", NotificationManager.IMPORTANCE_DEFAULT)
            )
         }
    }

    override fun onDestroy() {
        stopService(Intent(this, SlowVpnService::class.java))
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_MONITOR = "monitor_channel"
        private const val CHANNEL_INFO = "info_channel"
        private const val NOTIFICATION_ID = 1
        private const val NOTICE_ID = 2
    }
}