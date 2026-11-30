@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import android.content.ActivityNotFoundException
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.data.model.MerchantCheckout
import com.nego.ai.ui.components.ShopHero
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.net.toUri
import com.nego.ai.ui.theme.NegoTextSecondary

/**
 * Opens the real PayPal Sandbox approval page in a Chrome Custom Tab — the
 * same `approve` link PayPal's own Orders v2 API returns from order
 * creation — then captures through the existing backend once the buyer
 * says they approved. See CheckoutViewModel for the exact flow.
 */
@Composable
fun CheckoutScreen(
    onBack: () -> Unit,
    roomId: String,
    offerId: String,
    onCaptured: (checkout: MerchantCheckout, captureId: String) -> Unit,
    viewModel: CheckoutViewModel = viewModel(),
) {
    val stage by viewModel.stage.collectAsState()
    val context = LocalContext.current
    var openedApproval by rememberSaveable(roomId, offerId) { mutableStateOf(false) }
    var browserError by rememberSaveable(roomId, offerId) { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.startCheckout(roomId, offerId) }

    Scaffold(topBar = { ShopTopBar("Checkout", onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ShopHero(
                "Pay with PayPal",
                "Approve your order in PayPal Sandbox.",
                Icons.Filled.Lock,
            )
            when (val s = stage) {
                CheckoutStage.Idle, CheckoutStage.Loading -> LoadingRow("Checking your seller’s quote…")

                is CheckoutStage.Review -> {
                    s.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text(s.checkout.merchantName ?: "Seller quote", style = MaterialTheme.typography.titleLarge)
                    s.checkout.items.forEach { item ->
                        Text("${item.quantity} × ${item.name}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        "Total: ${formatCentsCart(s.checkout.total)} ${s.checkout.currency}",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Button(onClick = { viewModel.approveQuote(roomId) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Approve quote and continue")
                    }
                }

                is CheckoutStage.AwaitingApproval -> {
                    Text("Total: ${formatCentsCart(s.checkout.total)} ${s.checkout.currency}", style = MaterialTheme.typography.titleLarge)
                    s.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (browserError) Text("Install or enable a browser to open PayPal.", color = MaterialTheme.colorScheme.error)
                    Text(
                        "Return here after approving your order to confirm the payment.",
                        color = NegoTextSecondary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(
                        onClick = {
                            try {
                                CustomTabsIntent.Builder().build().launchUrl(context, s.approveUrl.toUri())
                                openedApproval = true
                                browserError = false
                            } catch (_: ActivityNotFoundException) {
                                browserError = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Approve in PayPal") }

                    OutlinedButton(
                        onClick = { viewModel.confirmCaptured(roomId) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = openedApproval,
                    ) { Text("Confirm payment") }
                }

                is CheckoutStage.Captured -> {
                    androidx.compose.runtime.LaunchedEffect(s) { onCaptured(s.checkout, s.captureId) }
                    LoadingRow("Captured — building receipt…")
                }

                is CheckoutStage.Failed -> {
                    Text(s.message, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { viewModel.startCheckout(roomId, offerId) }) { Text("Try again") }
                }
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
