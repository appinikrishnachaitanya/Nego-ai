@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.components.ShopHero
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
    totalCents: Int?,
    onContinueShopping: () -> Unit,
) {
    var celebration by remember { mutableStateOf<String?>(null) }
    var lane by remember { mutableStateOf<Lane?>(null) }

    LaunchedEffect(paymentId) {
        runCatching { OrderHistory.recordOrder(productName, paymentId, captureId, savedCents) }
    }
    LaunchedEffect(paymentId) {
        NegoAgents.receiptCelebration(productName, savedCents).onSuccess {
            celebration = it.text
            lane = it.lane
        }
    }

    Scaffold(topBar = { ShopTopBar("Receipt", onContinueShopping) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ShopHero(
                "Payment captured",
                productName,
                Icons.Filled.CheckCircle,
            )
            totalCents?.let { Text("Total paid: ${formatCentsCart(it)} USD", style = MaterialTheme.typography.titleLarge) }
            Text("Order reference", style = MaterialTheme.typography.labelLarge, color = NegoTextSecondary)
            Text(paymentId, style = MaterialTheme.typography.bodyLarge)
            captureId?.let { Text("PayPal capture · $it", color = NegoTextSecondary) }
            if (savedCents > 0) {
                Text("You saved ${formatCentsCart(savedCents)}", color = NegoGold, style = MaterialTheme.typography.titleMedium)
            }
            Button(onClick = onContinueShopping, modifier = Modifier.fillMaxWidth()) { Text("Continue shopping") }

            val text = celebration
            if (text != null) {
                lane?.let { AgentLaneBadge(it) }
                Text(text, color = NegoTextPrimary, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
