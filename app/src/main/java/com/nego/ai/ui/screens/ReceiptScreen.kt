@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nego.ai.ai.Lane
import com.nego.ai.ai.NegoAgents
import com.nego.ai.data.OrderHistory
import com.nego.ai.ui.components.AgentLaneBadge
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary

@Composable
fun ReceiptScreen(
    productName: String,
    paymentId: String,
    captureId: String?,
    savedCents: Int,
) {
    var celebration by remember { mutableStateOf<String?>(null) }
    var lane by remember { mutableStateOf<Lane?>(null) }

    LaunchedEffect(paymentId) {
        NegoAgents.receiptCelebration(productName, savedCents).onSuccess {
            celebration = it.text
            lane = it.lane
        }
        runCatching { OrderHistory.recordOrder(productName, paymentId, captureId, savedCents) }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Receipt", color = NegoTextPrimary) }) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Payment captured ✓", style = MaterialTheme.typography.headlineMedium, color = NegoGold)
            Text("Order: $paymentId", color = NegoTextSecondary)
            captureId?.let { Text("PayPal capture: $it", color = NegoTextSecondary) }
            Text("Saved: $${savedCents / 100}", color = NegoGold, style = MaterialTheme.typography.titleLarge)

            val text = celebration
            if (text == null) {
                Row { CircularProgressIndicator(); }
            } else {
                lane?.let { AgentLaneBadge(it) }
                Text(text, color = NegoTextPrimary, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
