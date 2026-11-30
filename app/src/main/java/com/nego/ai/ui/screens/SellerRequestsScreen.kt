package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.nego.ai.data.DealRole
import com.nego.ai.data.SellerRequest
import com.nego.ai.data.SellerRequests
import com.nego.ai.data.fitsDealLimit
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.MarketActionRow
import com.nego.ai.ui.components.MarketEmptyState
import com.nego.ai.ui.components.MarketPanel
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SellerRequestsScreen(onBack: () -> Unit, onOpenSellerDeals: () -> Unit, onOfferSent: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var requests by remember { mutableStateOf<List<SellerRequest>>(emptyList()) }
    var selected by remember { mutableStateOf<SellerRequest?>(null) }
    var refreshRequested by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var loadIssue by remember { mutableStateOf<String?>(null) }
    var offerIssue by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refreshRequested) {
        loading = true
        loadIssue = null
        try {
            requests = SellerRequests.list()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            loadIssue = "Couldn’t load requests. Check your connection and refresh."
        } finally {
            loading = false
        }
    }

    Scaffold(topBar = { ShopTopBar("Selling", onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ShopHero(
                    title = "Send a direct offer",
                    detail = "Respond to a buyer’s request and continue in a Live Deal.",
                    icon = Icons.Filled.Handshake,
                )
            }
            val current = selected
            if (current == null) {
                item {
                    MarketActionRow("Your selling deals and invites", "Reopen an agreement or enter an invite",
                        Icons.Filled.Handshake, onClick = onOpenSellerDeals)
                }
                item {
                    OutlinedButton(
                        onClick = {
                            loading = true
                            refreshRequested++
                        },
                        enabled = !loading,
                    ) { Text("Refresh requests") }
                }
                if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                loadIssue?.let { message ->
                    item { Text(message, color = MaterialTheme.colorScheme.error) }
                }
                if (!loading && loadIssue == null && requests.isEmpty()) {
                    item {
                        MarketEmptyState(Icons.Filled.Handshake, "No open buyer requests",
                            "New requests will appear here when buyers post them.")
                    }
                }
                items(requests, key = { it.code }) { request ->
                    MarketPanel(Modifier.fillMaxWidth()) {
                        RequestSummary(request)
                        Button(
                            onClick = { offerIssue = null; selected = request },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Make an offer") }
                    }
                }
            } else {
                item {
                    key(current.code) {
                        SellerOfferForm(
                            request = current,
                            sending = sending,
                            issue = offerIssue,
                            onCancel = { selected = null },
                            onSend = { amount ->
                                sending = true
                                offerIssue = null
                                scope.launch {
                                    try {
                                        onOfferSent(SellerRequests.offer(current, amount))
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: FirebaseFirestoreException) {
                                        offerIssue = when (error.code) {
                                            FirebaseFirestoreException.Code.PERMISSION_DENIED,
                                            FirebaseFirestoreException.Code.NOT_FOUND,
                                            FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                                                "This request may no longer be open. Go back and refresh the list."
                                            else -> "Couldn’t send your offer. Try again."
                                        }
                                    } catch (_: Exception) {
                                        offerIssue = "Couldn’t send your offer. Try again."
                                    } finally {
                                        sending = false
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestSummary(request: SellerRequest) {
    Text(request.item, style = MaterialTheme.typography.titleLarge)
    Text("Buyer’s opening offer", color = NegoTextSecondary, style = MaterialTheme.typography.bodyMedium)
    Text(formatCentsCart(request.openingCents), color = NegoViolet, style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun SellerOfferForm(
    request: SellerRequest,
    sending: Boolean,
    issue: String?,
    onCancel: () -> Unit,
    onSend: (Int) -> Unit,
) {
    var minimum by remember { mutableStateOf("") }
    var offer by remember { mutableStateOf("") }
    val minimumCents = dealAmount(minimum)
    val offerCents = dealAmount(offer)
    val fitsLimit = fitsDealLimit(DealRole.SELLER, offerCents, minimumCents)

    MarketPanel(Modifier.fillMaxWidth()) {
        RequestSummary(request)
        DealMoneyField("Your minimum (private)", minimum) { minimum = it }
        DealMoneyField("Offer to buyer in USD", offer) { offer = it }
        if (minimumCents > 0 && offerCents > 0 && offerCents < minimumCents) {
            Text("Your offer is below your private minimum.", color = MaterialTheme.colorScheme.error)
        }
        issue?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = { onSend(offerCents) },
            enabled = fitsLimit && !sending,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (sending) "Sending offer…" else "Send offer") }
        TextButton(onClick = onCancel, enabled = !sending) { Text("Back to requests") }
    }
}
