package com.example.slowphone

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SlowVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var cycleJob: Job? = null
    private var tunnel: ParcelFileDescriptor? = null
    private val settings by lazy { SettingsStore(this) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (cycleJob?.isActive != true) {
            cycleJob = scope.launch {
                while (isActive) {
                    openTunnel()   // 遮断: 通信が止まる
                    delay(blockMs())
                    closeTunnel()   //通過: 通信が流れる
                    delay(passMs())
                }
            }
        }
        return START_STICKY
    }

    // 強さ: 0 = 中, 1 = 強
    private fun blockMs(): Long = if (settings.slowLevel == 1) 6000L else 3000L

    private fun passMs(): Long = if (settings.slowLevel == 1) 500L else 1000L

    private fun openTunnel() {
        if (tunnel != null) return
        val builder = Builder()
            .setSession("Slowphone")
            .addAddress("10.0.0.2", 32)
            .addAddress("fd00::2", 128)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)

        var added = 0
        for (pkg in settings.targetPackages) {
            try {
                builder.addAllowedApplication(pkg)
                added++
            } catch (e: Exception) {
                Log.d("Slowphone", "VPN対象に追加できません: $pkg")
            }
        }
        // 対象が0個だと、端末の全てのアプリが遮断打れるので、必ず中止する
        if (added == 0) {
            Log.d("Slowphone", "VPN対象アプリがないため開始しません")
            return
        }
        tunnel = builder.establish()
        Log.d("Slowphone", "VPN: 遮断開始")
    }

    private fun closeTunnel() {
        tunnel?.close()
        tunnel = null
        Log.d("Slowphone", "VPN: 通過")
    }

    override fun onRevoke() {
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        scope.cancel()
        closeTunnel()
        super.onDestroy()
    }
}