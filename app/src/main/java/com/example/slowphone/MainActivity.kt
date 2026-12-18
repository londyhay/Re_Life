package com.example.slowphone

import android.Manifest
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.util.TimeUtils.formatDuration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.slowphone.ui.theme.SlowphoneTheme
import kotlinx.coroutines.delay
import kotlin.collections.forEachIndexed

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            SlowphoneTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    AppRoot(Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun AppRoot(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val settings = remember { SettingsStore(context) }
    var done by remember { mutableStateOf(settings.onboardingDone) }

    // アプリに戻ってきたときに、許可の状態を読み直す
    var resumeCount by remember { mutableStateOf(0) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeCount++
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    val usageGranted = remember(resumeCount) { hasUsageAccess(context) }
    val notifGranted = remember(resumeCount) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val vpnGranted = remember(resumeCount) { VpnService.prepare(context) == null }
    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    if (done) {
        MainScreen(modifier)
    } else {
        OnboardingScreen(
            usageGranted = usageGranted,
            notifGranted = notifGranted,
            vpnGranted = vpnGranted,
            onRequestUsage = { openUsageAccessSettings(context) },
            onRequestNotif = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            },
            onRequestVpn = { VpnService.prepare(context)?.let { vpnLauncher.launch(it) } },
            onFinish = {
                settings.onboardingDone = true
                done = true
            },
            modifier = modifier
        )
    }
}

@Composable
fun MainScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val settings = remember { SettingsStore(context) }

    // 1秒ごとに画面を更新するための時計
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    // アプリに戻ってきたときに、許可の状態を読み直す
    var resumeCount by remember { mutableStateOf(0) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeCount++
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    val usageGranted = remember (resumeCount) { hasUsageAccess(context) }
    val notifGranted = remember (resumeCount) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val vpnGranted = remember (resumeCount) { VpnService.prepare(context) == null }
    var mode by remember {  mutableStateOf(settings.mode) }
    var limit by remember { mutableStateOf(settings.limitSeconds) }
    var timerMin by remember { mutableStateOf(settings.timerMinutes) }
    var level by remember { mutableStateOf(settings.slowLevel) }
    var targets by remember { mutableStateOf(settings.targetPackages) }
    var showPicker by remember { mutableStateOf(false) }
    val apps = remember { loadLaunchableApps(context) }
    val targetNames = apps.filter { it.packageName in targets }.joinToString { it.label }

    // 毎秒読み直す値
    val used = settings.usedSeconds
    val remainingMs = settings.timerEndAt - now
    val running = isServiceRunning(context, MonitorService::class.java)

    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Slowphone", style = MaterialTheme.typography.headlineMedium)

        val allGranted = usageGranted && notifGranted && vpnGranted

        if (!allGranted) {
            Section("最初の設定") {
                Text(
                    "使うために、次の許可が必要です。",
                    style = MaterialTheme.typography.bodySmall
                )
                PermissionRow("使用状況へのアクセス", usageGranted) {
                    openUsageAccessSettings(context)
                }
                PermissionRow("通知", notifGranted) {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                }
                PermissionRow("VPN(通信を遅くする)", vpnGranted) {
                    VpnService.prepare(context)?.let { vpnLauncher.launch(it) }
                }
            }
        }

        Section("監視") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(if (running) "監視中" else "停止中")
                Switch(
                    checked = running,
                    enabled = usageGranted,
                    onCheckedChange = { on ->
                        if (on) {
                            ContextCompat.startForegroundService(
                                context, Intent(context, MonitorService::class.java)
                            )
                        } else {
                            context.stopService(Intent(context, MonitorService::class.java))
                        }
                    }
                )
            }
            if (!usageGranted) {
                Text(
                    "使用状況へのアクセスが未許可のため、監視できません。",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        Section("対象アプリ") {
            Text(if (targetNames.isEmpty()) "未選択" else targetNames)
            Button(onClick = {showPicker = true }) { Text("対象アプリを選ぶ") }
        }

        Section("通信の遅さ") {
            ChoiceRow(listOf("中", "強"), level) {
                level = it
                settings.slowLevel = it
            }
            Text(
                if (level == 0) "中: 通信が通る時間は約25%です。" else "強: 通信が通る時間は約8%です。",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Section("モード") {
            ChoiceRow(listOf("一日の上限", "タイマー"), mode) {
                mode = it
                settings.mode = it
            }

            if (mode == 0) {
                Text("上限: ${formatDuration(limit)}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        limit = maxOf(300, limit - 300)
                        settings.limitSeconds = limit
                    }) { Text("-5分") }
                    OutlinedButton(onClick = {
                        limit = if (limit < 300) 300 else minOf(43200, limit + 300)
                        settings.limitSeconds = limit
                    }) { Text("+5分") }
                }
                Text("今日の使用: ${formatDuration(used)}")
                LinearProgressIndicator(
                    progress = { (used.toFloat() / limit).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (used >= limit) {
                    Text(
                        "上限に達しています。今日はこのあと、対象アプリの通信が遅くなります。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                Text("タイマー: ${timerMin}分")
                Slider(
                    value = timerMin.toFloat(),
                    onValueChange = { timerMin = it.toInt() },
                    onValueChangeFinished = {settings.timerMinutes = timerMin },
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
                Text(
                    if (remainingMs > 0) "残り ${formatRemaining(remainingMs)}"
                    else "タイマーは動いていません"
                )
            }
        }

        Section("テスト用") {
            OutlinedButton(onClick = {
                limit = 20
                settings.limitSeconds = 20
                settings.usedSeconds = 0
            }) { Text("上限を20秒にして、使用秒数をリセット") }
            OutlinedButton(onClick = {
                settings.usedSeconds = 0
            }) { Text("使用秒数をリセット") }
            OutlinedButton(onClick = {
                if (VpnService.prepare(context) == null) {
                    context.startService(Intent(context, SlowVpnService::class.java))
                } else {
                    VpnService.prepare(context)?.let { vpnLauncher.launch(it) }
                }
            }) { Text("通信制限テスト開始") }
            OutlinedButton(onClick = {
                context.stopService(Intent(context, SlowVpnService::class.java))
            }) { Text("通信制限テスト停止") }
        }
    }

    // 対象アプリの選択ダイアログ
    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) { Text("完了") }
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
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
fun PermissionRow(name: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(name)
            Text(
                if (granted) "許可済み" else "未許可",
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
        }
        if (!granted) {
            Button(onClick = onClick) { Text("許可する") }
        }
    }
}

@Composable
fun ChoiceRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, name ->
            if (i == selected) {
                Button(onClick = {}) { Text(name) }
            } else {
                OutlinedButton(onClick = { onSelect(i) }) { Text(name) }
            }
        }
    }
}

fun formatDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return buildString {
        if (h > 0) append("${h}時間")
        if (m > 0) append("${m}分")
        if (s > 0 || (h == 0 && m == 0)) append("${s}秒")
    }
}

fun formatRemaining(ms: Long): String {
    val total = (ms / 1000).toInt()
    val h = total/ 3600
    val m = (total % 3600) /60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Suppress("DEPRECATION")
private fun isServiceRunning(context: Context, serviceClass: Class<*>): Boolean {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    return manager.getRunningServices(Int.MAX_VALUE).any { it.service.className == serviceClass.name }
}