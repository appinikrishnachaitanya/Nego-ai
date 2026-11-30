package com.nego.ai.ui.screens

import android.content.ActivityNotFoundException
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.nego.ai.data.MarketOffer
import com.nego.ai.data.Marketplace
import com.nego.ai.ui.components.MarketPanel
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.theme.NegoBorder
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoTextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

@Composable
internal fun MarketOrderSummaryScreen(offerId: String, onBack: () -> Unit) {
    var order by remember(offerId) { mutableStateOf<MarketOffer?>(null) }
    var loading by remember(offerId) { mutableStateOf(true) }
    var error by remember(offerId) { mutableStateOf<String?>(null) }
    var retry by remember(offerId) { mutableIntStateOf(0) }

    LaunchedEffect(offerId, retry) {
        loading = true
        error = null
        try {
            order = Marketplace.buyerOrder(offerId)
            if (order == null) error = "This order is unavailable for the current buyer."
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            error = "Couldn’t load the order. Try again."
        } finally {
            loading = false
        }
    }

    Scaffold(topBar = { ShopTopBar("Order summary", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val current = order
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                error != null -> {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { retry++ }) { Text("Try again") }
                }
                current != null -> {
                    val total = formatCentsCart(current.quantity * current.unitCents)
                    ShopHero(
                        total,
                        if (current.paid) "Paid in PayPal Sandbox" else "Confirmed by ${current.sellerName}",
                        Icons.Filled.ShoppingBag,
                    )
                    MarketPanel(Modifier.fillMaxWidth()) {
                        Text(current.name, style = MaterialTheme.typography.titleLarge)
                        OrderSummaryRow("Seller", current.sellerName)
                        OrderSummaryRow("Quantity", current.quantity.toString())
                        OrderSummaryRow("Unit price", formatCentsCart(current.unitCents))
                        HorizontalDivider(color = NegoBorder)
                        OrderSummaryRow("Order total", "$total USD")
                    }
                    MarketPanel(Modifier.fillMaxWidth()) {
                        if (current.paid) {
                            Text("Payment complete", style = MaterialTheme.typography.titleMedium, color = NegoMint)
                            Text("Nego verified the PayPal Sandbox payment.",
                                style = MaterialTheme.typography.bodyMedium, color = NegoTextSecondary)
                        } else {
                            Text("Payment", style = MaterialTheme.typography.titleMedium)
                            MarketPayPalActions(current.id) { order = current.copy(paid = true) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderSummaryRow(label: String, detail: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), color = NegoTextSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(detail, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun MarketPayPalActions(offerId: String, onPaid: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var started by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun pay(action: String) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                val callable = FirebaseFunctions.getInstance().getHttpsCallable("marketPayment")
                callable.setTimeout(100, TimeUnit.SECONDS)
                val result = callable.call(mapOf("offerId" to offerId, "action" to action)).await().getData() as? Map<*, *>
                when (result?.get("status")) {
                    "paid" -> onPaid()
                    "approval" -> {
                        val url = (result["approveUrl"] as? String).orEmpty().toUri()
                        check(url.scheme == "https" && url.host == "www.sandbox.paypal.com" &&
                            url.userInfo == null && url.port in listOf(-1, 443)) {
                            "PayPal returned an unexpected approval address."
                        }
                        started = true
                        CustomTabsIntent.Builder().build().launchUrl(context, url)
                    }
                    "ready" -> {
                        started = true
                        message = "PayPal approval received. Select Check payment to complete it."
                    }
                    "processing" -> {
                        started = true
                        message = "PayPal is still processing the payment. Check again shortly."
                    }
                    "pending" -> {
                        started = true
                        message = "Payment isn’t complete yet. Approve it in PayPal, then check again."
                    }
                    else -> message = "Couldn’t verify the payment status. Try again."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: FirebaseFunctionsException) {
                message = when (error.code) {
                    FirebaseFunctionsException.Code.FAILED_PRECONDITION -> error.message
                    FirebaseFunctionsException.Code.PERMISSION_DENIED,
                    FirebaseFunctionsException.Code.UNAUTHENTICATED -> "Sign in as the buyer who made this offer."
                    else -> "PayPal checkout is unavailable. Try again later."
                }
            } catch (_: ActivityNotFoundException) {
                message = "Install or enable a browser to open PayPal."
            } catch (error: IllegalStateException) {
                message = error.message
            } catch (_: Exception) {
                message = "Couldn’t reach checkout. Try again."
            } finally {
                busy = false
            }
        }
    }

    Text("Sandbox payment uses the marketplace’s PayPal account.",
        color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
    Button(onClick = { pay("start") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (busy) "Checking PayPal…" else if (started) "Reopen PayPal Sandbox" else "Pay with PayPal Sandbox")
    }
    if (started) {
        OutlinedButton(onClick = { pay("capture") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Check payment")
        }
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}
