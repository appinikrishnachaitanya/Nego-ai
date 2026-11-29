@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.net.toUri
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary

/**
 * Opens the real PayPal Sandbox approval page in a Chrome Custom Tab — the
 * same `approve` link PayPal's own Orders v2 API returns from order
 * creation — then captures through the existing backend once the buyer
 * says they approved. See CheckoutViewModel for the exact flow.
 */
@Composable
fun CheckoutScreen(
    roomId: String,
    offerId: String,
    onCaptured: (paymentId: String, captureId: String?) -> Unit,
    viewModel: CheckoutViewModel = viewModel(),
) {
    val stage by viewModel.stage.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.startCheckout(roomId, offerId) }

    Scaffold(topBar = { TopAppBar(title = { Text("Checkout", color = NegoTextPrimary) }) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val s = stage) {
                is CheckoutStage.Idle, is CheckoutStage.StartingCheckout ->
                    LoadingRow(
                        if (offerId.startsWith("SIM-")) "Completing simulated checkout…"
                        else "Starting PayPal Sandbox checkout…",
                    )

                is CheckoutStage.AwaitingApproval -> {
                    Text(
                        "Approve the order in PayPal Sandbox, then come back and tap below.",
                        color = NegoTextSecondary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(
                        onClick = {
                            CustomTabsIntent.Builder().build()
                                .launchUrl(context, s.approveUrl.toUri())
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Approve in PayPal") }

                    Button(
                        onClick = { viewModel.confirmCaptured(roomId) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("I approved — capture now") }
                }

                is CheckoutStage.Capturing -> LoadingRow("Verifying capture with PayPal…")

                is CheckoutStage.Captured -> {
                    androidx.compose.runtime.LaunchedEffect(s) { onCaptured(s.paymentId, s.captureId) }
                    LoadingRow("Captured — building receipt…")
                }

                is CheckoutStage.Failed -> Text(s.message, color = Color.Red)
            }
        }
    }
}

@Composable
private fun LoadingRow(label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator()
        Text(label, color = NegoTextSecondary)
    }
}
