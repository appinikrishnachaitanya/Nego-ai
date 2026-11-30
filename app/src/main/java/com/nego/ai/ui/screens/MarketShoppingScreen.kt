package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.nego.ai.data.MAX_LIVE_DEAL_CENTS
import com.nego.ai.data.MarketListing
import com.nego.ai.data.MarketOffer
import com.nego.ai.data.Marketplace
import com.nego.ai.data.NegoAuth
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.components.MarketBadge
import com.nego.ai.ui.components.MarketEmptyState
import com.nego.ai.ui.components.MarketIcon
import com.nego.ai.ui.components.MarketPanel
import com.nego.ai.ui.theme.NegoBorder
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoMintDim
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.Locale

@Composable
internal fun MarketShoppingScreen(
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit,
    initialListingId: String?,
    initialShowOffers: Boolean,
) {
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<MarketListing?>(null) }
    var showOffers by rememberSaveable { mutableStateOf(initialShowOffers) }
    var listings by remember { mutableStateOf<List<MarketListing>>(emptyList()) }
    var offers by remember { mutableStateOf<List<MarketOffer>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf<String?>(null) }

    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        issue = null
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                issue = "Couldn’t update the marketplace. Refresh and try again."
            } finally {
                busy = false
            }
        }
    }

    suspend fun refresh() {
        if (showOffers) offers = Marketplace.offers(NegoAuth.ensureSignedIn().uid, forSeller = false)
        else listings = Marketplace.activeListings()
    }

    LaunchedEffect(initialListingId) {
        runAction {
            refresh()
            if (!showOffers && initialListingId != null) {
                selected = listings.firstOrNull { it.id == initialListingId }
                if (selected == null) issue = "This listing is no longer available."
            }
        }
    }
    Scaffold(topBar = {
        ShopTopBar(if (showOffers) "My offers" else "Shop from Nego sellers", onBack) {
            IconButton(enabled = !busy, onClick = { runAction { refresh() } }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (selected == null && !showOffers) {
                ShopHero("Choose a seller", "Compare prices and availability before sending an offer.", Icons.Filled.Storefront)
            }
            if (selected == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showOffers, enabled = !busy, onClick = {
                        showOffers = false
                        runAction { refresh() }
                    }, label = { Text("Browse listings") })
                    FilterChip(selected = showOffers, enabled = !busy, onClick = {
                        showOffers = true
                        runAction { refresh() }
                    }, label = { Text("My offers") })
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            issue?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            val listing = selected
            when {
                showOffers -> {
                    if (!busy && offers.isEmpty() && issue == null) {
                        MarketEmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "No sent offers",
                            "Choose a listing to send your first offer.")
                    }
                    offers.forEach { offer ->
                        MarketOfferCard(offer) {
                            if (offer.status == "accepted") {
                                Button(onClick = { onOpenOrder(offer.id) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (offer.paid) "View order summary" else "Review order and pay")
                                }
                            }
                        }
                    }
                }
                listing != null -> key(listing.id) {
                    BuyerMarketOfferForm(listing, busy, onCancel = { selected = null }) { quantity, unitCents ->
                        runAction {
                            Marketplace.submit(listing, quantity, unitCents)
                            selected = null
                            showOffers = true
                            refresh()
                        }
                    }
                }
                else -> {
                    OutlinedTextField(query, { query = it.take(80) }, label = { Text("Search products or sellers") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    val groups = listings.filter {
                        it.name.contains(query.trim(), true) || it.sellerName.contains(query.trim(), true)
                    }.groupBy { it.name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT) }
                    if (!busy && groups.isEmpty() && issue == null) {
                        MarketEmptyState(Icons.Filled.Storefront, "No matching listings",
                            if (query.isBlank()) "Published listings will appear here." else "Try a different product or store name.")
                    }
                    groups.values.forEach { group ->
                        MarketPanel(Modifier.fillMaxWidth()) {
                            Text(group.first().name, style = MaterialTheme.typography.titleLarge)
                            if (group.size > 1) {
                                Text("${group.size} listings", style = MaterialTheme.typography.bodySmall, color = NegoTextSecondary)
                            }
                            group.forEach { item ->
                                HorizontalDivider(color = NegoBorder)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    MarketIcon(Icons.Filled.Storefront)
                                    Column(Modifier.weight(1f)) {
                                        Text(item.sellerName, style = MaterialTheme.typography.titleMedium)
                                        Text("${item.stock} available", color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(formatCentsCart(item.priceCents), color = NegoViolet,
                                        style = MaterialTheme.typography.titleMedium)
                                }
                                OutlinedButton(enabled = !busy, onClick = { selected = item }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Send offer to ${item.sellerName}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuyerMarketOfferForm(listing: MarketListing, busy: Boolean, onCancel: () -> Unit, onSubmit: (Int, Int) -> Unit) {
    var price by remember { mutableStateOf(BigDecimal.valueOf(listing.priceCents.toLong(), 2).toPlainString()) }
    var quantity by remember { mutableStateOf("1") }
    val cents = dealAmount(price)
    val units = quantity.toIntOrNull()
    MarketPanel(Modifier.fillMaxWidth()) {
        Text(listing.name, style = MaterialTheme.typography.titleLarge)
        Text(listing.sellerName, color = NegoTextSecondary, style = MaterialTheme.typography.bodyMedium)
        MarketBadge("${listing.stock} in stock", NegoMint, NegoMintDim)
        DealMoneyField("Your offer per unit in USD", price) { price = it }
        OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit).take(2) }, label = { Text("Quantity") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (units != null && units > 0 && cents in 1..MAX_LIVE_DEAL_CENTS) {
            HorizontalDivider(color = NegoBorder)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Offer total", Modifier.weight(1f), color = NegoTextSecondary)
                Text(formatCentsCart(units * cents), style = MaterialTheme.typography.headlineSmall, color = NegoViolet)
            }
        }
        Text("Once the seller confirms, open My offers to review the order and pay.",
            color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
        Button(enabled = !busy && units != null && units in 1..minOf(listing.stock, 99) && cents in 1..MAX_LIVE_DEAL_CENTS,
            modifier = Modifier.fillMaxWidth(), onClick = { onSubmit(checkNotNull(units), cents) }) { Text("Send offer") }
    }
    TextButton(onClick = onCancel, enabled = !busy) { Text("Choose another seller") }
}
