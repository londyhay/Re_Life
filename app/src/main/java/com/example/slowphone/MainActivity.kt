package com.example.slowphone

import android.Manifest
import android.R.attr.onClick
import android.R.attr.text
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.Log.i
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.slowphone.ui.theme.SlowphoneTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.w3c.dom.Text
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.ui.Alignment
import kotlin.jvm.java

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val settings = remember { SettingsStore(context) }
            var mode by remember { mutableStateOf(settings.mode) }
            val modeNames = listOf("一日の上限", "タイマー")
            var timerMin by remember { mutableStateOf(settings.timerMinutes) }
            var level by remember { mutableStateOf(settings.slowLevel) }
            val levelNames = listOf("中", "強")
            val vpnLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    context.startService(Intent(context, SlowVpnService::class.java))
                }
            }

            var used by remember { mutableStateOf(settings.usedSeconds) }
            var limit by remember { mutableStateOf(settings.limitSeconds) }
            var showPicker by remember { mutableStateOf(false) }
            val apps = remember { loadLaunchableApps(context) }
            var targets by remember { mutableStateOf(settings.targetPackages) }
            val targetNames = apps.filter { it.packageName in targets }.joinToString { it.label }

            Column(modifier = Modifier.padding(24.dp)) {
                Text("対象アプリ: ${if (targetNames.isEmpty()) "なし" else targetNames}")
                Button(onClick = { showPicker = true }) { Text("対象アプリを選ぶ") }

                if (showPicker) {
                    AlertDialog(
                        onDismissRequest = { showPicker = false },
                        confirmButton = {
                            TextButton(onClick = {showPicker = false }) { Text("完了") }
                        },
                        title = { Text("対象アプリを選ぶ") },
                        text = {
                            LazyColumn {
                                items(apps) { app ->
                                    val checked = app.packageName in targets
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                targets = if (checked) {
                                                    targets - app.packageName
                                                } else {
                                                    targets + app.packageName
                                                }
                                                settings.targetPackages = targets
                                            }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(checked = checked, onCheckedChange = null)
                                        Text(app.label, modifier = Modifier.padding(start = 8.dp))
                                    }
                                }
                            }
                        }
                    )
                }
                Button(onClick = { openUsageAccessSettings(context) }) {
                    Text("使用状況へのアクセスを許可する")
                }

                Button(onClick = {
                    Log.d("Slowphone", "許可状態: ${hasUsageAccess(context)}")
                }) {
                    Text("許可されているか確認")
                }

                Button(onClick = {
                    ContextCompat.startForegroundService(
                        context, Intent(context, MonitorService::class.java)
                    )
                }) {
                    Text("監視サービス開始")
                }

                Button(onClick = {
                    context.stopService(Intent(context, MonitorService::class.java))
                }) {
                    Text("監視サービス停止")
                }

                Button(onClick = {
                    val intent = VpnService.prepare(context)
                    if (intent != null) {
                        vpnLauncher.launch(intent)
                    } else {
                        context.startService(Intent(context, SlowVpnService::class.java))
                    }
                }) { Text("通信制限テスト開始") }

                Button(onClick = {
                    context.stopService(Intent(context, SlowVpnService::class.java))
                }) { Text("通信制限テスト停止") }

                Text("通信の遅さ: ${levelNames[level]}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    levelNames.forEachIndexed {i, name ->
                        if (i == level) {
                            Button(onClick = {}) { Text(name) }
                        } else {
                            OutlinedButton(onClick = {
                                level = i
                                settings.slowLevel = i
                            }) { Text(name) }
                        }
                    }
                }

                Text("モード")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modeNames.forEachIndexed { i, name ->
                        if (i == mode) {
                            Button(onClick = {}) { Text(name) }
                        } else {
                            OutlinedButton(onClick = {
                                mode = i
                                settings.mode = i
                            }) { Text(name) }
                        }
                    }
                }

                if (mode == 0) {
                    Text("制限時間: ${limit}秒")
                    Row {
                        Button(onClick = {
                            limit = maxOf(10, limit - 10)
                            settings.limitSeconds = limit
                        }) { Text("-10秒") }
                        Button(onClick = {
                            limit += 10
                            settings.limitSeconds = limit
                        }) { Text("+10秒") }
                    }

                    Text("今日の使用: ${used}秒")
                    Button(onClick = { used = settings.usedSeconds }) { Text("使用時間を更新") }

                    OutlinedButton(onClick = {
                        settings.usedSeconds = 0
                        used = 0
                    }) { Text("使用秒数をリセット(テスト用)") }
                } else {
                    Text("タイマー: ${timerMin}分")
                    Slider(
                        value = timerMin.toFloat(),
                        onValueChange = { timerMin = it.toInt() },
                        onValueChangeFinished = { settings.timerMinutes = timerMin },
                        valueRange = 1f..180f
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            settings.timerEndAt = System.currentTimeMillis() + timerMin * 60_000L
                            ContextCompat.startForegroundService(
                                context, Intent(context, MonitorService::class.java)
                            )
                        }) { Text("タイマー開始") }
                        OutlinedButton(onClick = {
                            settings.timerEndAt = 0L
                        }) { Text("タイマー中止") }
                    }
                }
            }
        }
    }
}