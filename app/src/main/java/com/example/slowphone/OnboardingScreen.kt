package com.example.slowphone

import android.R.attr.description
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun OnboardingScreen(
    usageGranted: Boolean,
    notifGranted: Boolean,
    vpnGranted: Boolean,
    onRequestUsage: () -> Unit,
    onRequestNotif: () -> Unit,
    onRequestVpn: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allGranted = usageGranted && notifGranted && vpnGranted

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Slowphoneへようこそ", style = MaterialTheme.typography.headlineMedium)
        Text("使い始める前に、次の3つの許可が必要です。許可は最初の一回だけです。")

        OnboardingStep(
            number = 1,
            title = "使用状況へのアクセス",
            description = "どのアプリを、どれだけ使っているか調べるために使います。調べた内容は、端末の外には送りません。",
            granted = usageGranted,
            onRequest = onRequestUsage
        )
        OnboardingStep(
            number = 2,
            title = "通知",
            description = "通知が遅くなったときと、元に戻ったときに、お知らせするために使います。",
            granted = notifGranted,
            onRequest = onRequestNotif
        )
        OnboardingStep(
            number = 3,
            title = "VPN",
            description = "対象アプリの通信だけを、止めたり通したりするために使います。通信の内容を見たり、記録したりはしません。",
            granted = vpnGranted,
            onRequest = onRequestVpn
        )

        Button(
            onClick = onFinish,
            enabled = allGranted,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("はじめる")
        }
    }
}

@Composable
private fun OnboardingStep(
    number: Int,
    title: String,
    description: String,
    granted: Boolean,
    onRequest: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("$number. $title", style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall)
            if (granted) {
                Text("許可済み", color = MaterialTheme.colorScheme.primary)
            } else {
                Button(onClick = onRequest) { Text("許可する") }
            }
        }
    }
}