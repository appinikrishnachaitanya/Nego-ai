package com.nego.ai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.nego.ai.BuildConfig
import com.nego.ai.ai.InventoryDraft
import com.nego.ai.ai.extractInventory
import com.nego.ai.data.MAX_LIVE_DEAL_CENTS
import com.nego.ai.data.MarketListing
import com.nego.ai.data.MarketOffer
import com.nego.ai.data.MarketPush
import com.nego.ai.data.MarketSettings
import com.nego.ai.data.Marketplace
import com.nego.ai.data.NegoAuth
import com.nego.ai.ui.components.AgentLaneBadge
import com.nego.ai.ui.components.MarketActionRow
import com.nego.ai.ui.components.MarketBadge
import com.nego.ai.ui.components.MarketEmptyState
import com.nego.ai.ui.components.MarketIcon
import com.nego.ai.ui.components.MarketPanel
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.theme.NegoBorder
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoGoldDim
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoMintDim
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurfaceRaised
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigDecimal

private enum class SellerPage { DASHBOARD, INVENTORY, SETTINGS, OFFERS }

@Composable
internal fun SellerDashboardScreen(onBack: () -> Unit, onBoard: () -> Unit, onLogout: () -> Unit, initialOffers: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = Firebase.auth.currentUser?.uid.orEmpty()
    var page by rememberSaveable(initialOffers) { mutableStateOf(if (initialOffers) SellerPage.OFFERS else SellerPage.DASHBOARD) }
    var settings by remember { mutableStateOf(MarketSettings()) }
    var listings by remember { mutableStateOf<List<MarketListing>>(emptyList()) }
    var offers by remember { mutableStateOf<List<MarketOffer>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf<String?>(null) }

    fun runAction(operation: String = "Update seller workspace", action: suspend () -> Unit) {
        if (busy) return
        busy = true
        issue = null
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalStateException) {
                issue = error.message ?: "Couldn’t complete the action."
            } catch (error: FirebaseFirestoreException) {
                if (BuildConfig.DEBUG) Log.w("NegoSeller", "$operation: ${error.code}")
                issue = when (error.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                        "$operation failed. Check that you’re signed in as the approved seller."
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                        "$operation timed out. Refresh to check whether it completed before retrying."
                    FirebaseFirestoreException.Code.ABORTED,
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                        "$operation couldn’t complete because data may have changed. Refresh and try again."
                    else -> "$operation failed. Refresh and try again."
                }
            } catch (error: Exception) {
                if (BuildConfig.DEBUG) Log.w("NegoSeller", "$operation: ${error.javaClass.simpleName}")
                issue = "$operation failed. Try again."
            } finally {
                busy = false
            }
        }
    }

    suspend fun refresh() {
        settings = Marketplace.settings(uid)
        listings = Marketplace.sellerListings(uid)
        offers = Marketplace.offers(uid, forSeller = true)
        loaded = true
    }

    LaunchedEffect(uid) {
        if (uid.isNotEmpty()) runAction { refresh() }
    }

    Scaffold(topBar = { ShopTopBar(when (page) {
        SellerPage.DASHBOARD -> "Seller dashboard"
        SellerPage.INVENTORY -> "My products"
        SellerPage.SETTINGS -> "Seller settings"
        SellerPage.OFFERS -> "Incoming offers"
    }, onBack = { if (page == SellerPage.DASHBOARD) onBack() else page = SellerPage.DASHBOARD }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            issue?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!loaded) {
                if (!busy) OutlinedButton(onClick = { runAction { refresh() } }) { Text("Try again") }
                TextButton(onClick = {
                    runAction {
                        NegoAuth.signOut(context)
                        onLogout()
                    }
                }, enabled = !busy) { Text("Sign out") }
                return@Column
            }
            when (page) {
                SellerPage.DASHBOARD -> {
                    ShopHero(settings.name.ifBlank { "Your seller workspace" },
                        if (settings.autoAccept) "Auto confirmation is enabled" else "You review and confirm offers",
                        Icons.Filled.Storefront)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MarketPanel(Modifier.weight(1f), highlighted = true) {
                            Text(listings.count { it.active }.toString(), style = MaterialTheme.typography.headlineMedium)
                            Text("Published products", color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        MarketPanel(Modifier.weight(1f), highlighted = true) {
                            Text(offers.count { it.status == "pending" }.toString(), style = MaterialTheme.typography.headlineMedium)
                            Text("Offers to review", color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    MarketActionRow("Incoming offers", "Review offers and confirmed deals", Icons.AutoMirrored.Filled.ReceiptLong,
                        onClick = { page = SellerPage.OFFERS; runAction { refresh() } })
                    MarketActionRow("My products", "Publish products and manage stock", Icons.Filled.Inventory2,
                        onClick = { page = SellerPage.INVENTORY })
                    MarketActionRow("Seller settings", "Store profile, notifications, and Auto rules", Icons.Filled.Settings,
                        onClick = { page = SellerPage.SETTINGS })
                    TextButton(onClick = onBoard) { Text("Browse public buyer requests") }
                }
                SellerPage.INVENTORY -> SellerInventory(
                    listings, busy, settings.name.isNotBlank(),
                    onSettings = { page = SellerPage.SETTINGS },
                    onSave = { name, price, stock, previous, completed ->
                        runAction {
                            Marketplace.publish(uid, name, price, stock, previous)
                            completed()
                            listings = Marketplace.sellerListings(uid)
                        }
                    },
                    onToggle = { listing ->
                        runAction {
                            Marketplace.setActive(listing, !listing.active)
                            listings = Marketplace.sellerListings(uid)
                        }
                    },
                )
                SellerPage.SETTINGS -> SellerMarketSettings(
                    initial = settings,
                    busy = busy,
                    onSave = { value ->
                        runAction {
                            if (value.notifications) MarketPush.register(context, uid)
                            Marketplace.saveSettings(uid, value)
                            if (!value.notifications) {
                                withTimeoutOrNull(3_000) { runCatching { MarketPush.unregister(context, uid) } }
                            }
                            settings = value
                            page = SellerPage.DASHBOARD
                        }
                    },
                    onLogout = {
                        runAction {
                            withTimeoutOrNull(3_000) { runCatching { MarketPush.unregister(context, uid) } }
                            NegoAuth.signOut(context)
                            onLogout()
                        }
                    },
                )
                SellerPage.OFFERS -> {
                    OutlinedButton(enabled = !busy, onClick = { runAction { refresh() } }) { Text("Refresh offers") }
                    if (offers.isEmpty() && !busy && issue == null) {
                        MarketEmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "No offers yet",
                            "Offers sent to your published products will appear here.")
                    }
                    offers.forEach { offer ->
                        MarketOfferCard(offer) {
                            if (offer.status == "pending") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !busy, onClick = {
                                        runAction("Confirm deal") { Marketplace.respond(offer, true); refresh() }
                                    }) { Text("Confirm deal") }
                                    OutlinedButton(enabled = !busy, onClick = {
                                        runAction("Decline offer") { Marketplace.respond(offer, false); refresh() }
                                    }) { Text("Decline") }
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
private fun SellerMarketSettings(
    initial: MarketSettings,
    busy: Boolean,
    onSave: (MarketSettings) -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    var value by remember(initial) { mutableStateOf(initial) }
    var permissionIssue by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        value = value.copy(notifications = granted)
        permissionIssue = !granted
    }
    MarketPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MarketIcon(Icons.Filled.Storefront)
            Text("Store profile", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedTextField(value.name, { value = value.copy(name = it.take(80)) }, label = { Text("Store name") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy)
    }
    MarketPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MarketIcon(Icons.Filled.NotificationsNone)
            Column(Modifier.weight(1f)) {
                Text("Notifications", style = MaterialTheme.typography.titleMedium)
                Text("New offers and Auto confirmations", style = MaterialTheme.typography.bodySmall, color = NegoTextSecondary)
            }
            Switch(value.notifications, onCheckedChange = { enabled ->
                permissionIssue = false
                if (enabled && Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else value = value.copy(notifications = enabled)
            }, enabled = !busy)
        }
        if (permissionIssue) Text("Allow notifications in Android Settings to receive these alerts.", color = NegoRose)
    }
    MarketPanel(Modifier.fillMaxWidth(), highlighted = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MarketIcon(Icons.Filled.AutoAwesome)
            Text("Offer handling", style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !value.autoAccept, onClick = { value = value.copy(autoAccept = false) },
                label = { Text("Manual") }, enabled = !busy)
            FilterChip(selected = value.autoAccept, onClick = { value = value.copy(autoAccept = true) },
                label = { Text("Auto") }, enabled = !busy)
        }
        Text(
            if (value.autoAccept) "Offers at or above the listed price are confirmed when stock is available. Other offers wait for review."
            else "You review and confirm each offer.",
            color = NegoTextSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Button(onClick = { onSave(value.copy(name = value.name.trim())) }, enabled = !busy && value.name.isNotBlank(),
        modifier = Modifier.fillMaxWidth()) {
        Text("Save settings")
    }
    TextButton(onClick = onLogout, enabled = !busy) { Text("Sign out", color = NegoRose) }
}

@Composable
private fun SellerInventory(
    listings: List<MarketListing>,
    busy: Boolean,
    named: Boolean,
    onSettings: () -> Unit,
    onSave: (String, Int, Int, MarketListing?, () -> Unit) -> Unit,
    onToggle: (MarketListing) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var source by remember { mutableStateOf("") }
    var drafts by remember { mutableStateOf<List<InventoryDraft>>(emptyList()) }
    var lane by remember { mutableStateOf<com.nego.ai.ai.Lane?>(null) }
    var parsing by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<MarketListing?>(null) }
    var manual by remember { mutableStateOf(false) }
    val dictate = rememberInventoryDictation(
        onText = { source = (source + "\n" + it).trim().take(8_000); issue = null },
        onError = { issue = it },
    )
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                source = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val buffer = CharArray(8_001)
                        var used = 0
                        while (used < buffer.size) {
                            val count = reader.read(buffer, used, buffer.size - used)
                            if (count <= 0) break
                            used += count
                        }
                        check(used <= 8_000)
                        String(buffer, 0, used)
                    }
                }
                issue = null
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                issue = "Choose a UTF-8 text, CSV, or JSON file under 8,000 characters."
            }
        }
    }
    if (!named) TextButton(onClick = onSettings) { Text("Set your store name before publishing") }
    MarketPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MarketIcon(Icons.Filled.AutoAwesome)
            Column(Modifier.weight(1f)) {
                Text("Add products with AI", style = MaterialTheme.typography.titleMedium)
                Text("Review drafts before publishing", color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(source, { source = it.take(8_000) }, label = { Text("Inventory notes") },
            minLines = 3, modifier = Modifier.fillMaxWidth(), enabled = !parsing)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { file.launch(arrayOf("text/*", "application/json")) }, enabled = !parsing) { Text("Import file") }
            OutlinedButton(onClick = dictate, enabled = !parsing) { Text("Dictate") }
        }
        Button(onClick = { consent = true }, enabled = source.isNotBlank() && !parsing, modifier = Modifier.fillMaxWidth()) {
            Text(if (parsing) "Reading inventory…" else "Extract drafts")
        }
        lane?.let { AgentLaneBadge(it) }
        issue?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (consent) AlertDialog(
        onDismissRequest = { consent = false },
        title = { Text("Allow cloud fallback?") },
        text = { Text("Nego tries on-device AI first. If it can’t run here, Firebase may process these inventory notes in the cloud. Review each draft before publishing.") },
        confirmButton = {
            TextButton(onClick = {
                consent = false
                parsing = true
                issue = null
                lane = null
                val input = source
                scope.launch {
                    try {
                        val result = extractInventory(input).getOrThrow()
                        drafts = result.drafts
                        lane = result.lane
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        issue = "Couldn’t extract drafts. You can add products manually."
                    } finally {
                        parsing = false
                    }
                }
            }) { Text("Extract inventory") }
        },
        dismissButton = { TextButton(onClick = { consent = false }) { Text("Cancel") } },
    )
    if (drafts.isNotEmpty()) Text("Drafts to review", style = MaterialTheme.typography.titleLarge)
    drafts.forEach { draft ->
        key(draft) {
            InventoryProductForm(draft, busy || !named, "Publish draft") { name, price, stock ->
                onSave(name, price, stock, null) { drafts = drafts - draft }
            }
        }
    }
    if (manual || editing != null) {
        val selected = editing
        key(selected?.id) {
            InventoryProductForm(InventoryDraft(selected?.name.orEmpty(), selected?.priceCents, selected?.stock),
                busy || !named, if (selected == null) "Publish product" else "Save product") { name, price, stock ->
                onSave(name, price, stock, selected) { manual = false; editing = null }
            }
            TextButton(onClick = { manual = false; editing = null }, enabled = !busy) { Text("Cancel edit") }
        }
    } else {
        OutlinedButton(onClick = { manual = true }, enabled = !busy) { Text("Add product manually") }
    }
    if (listings.isNotEmpty()) Text("Inventory", style = MaterialTheme.typography.titleLarge)
    listings.forEach { listing ->
        MarketPanel(Modifier.fillMaxWidth()) {
            Text(listing.name, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${formatCentsCart(listing.priceCents)} each", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                MarketBadge(if (listing.active) "${listing.stock} in stock" else "Paused",
                    if (listing.active) NegoMint else NegoTextSecondary,
                    if (listing.active) NegoMintDim else NegoSurfaceRaised)
            }
            HorizontalDivider(color = NegoBorder)
            Row {
                TextButton(enabled = !busy, onClick = { editing = listing; manual = false }) { Text("Edit") }
                TextButton(enabled = !busy, onClick = { onToggle(listing) }) { Text(if (listing.active) "Pause listing" else "Publish") }
            }
        }
    }
}

@Composable
private fun InventoryProductForm(
    draft: InventoryDraft,
    disabled: Boolean,
    button: String,
    submit: (String, Int, Int) -> Unit,
) {
    var name by remember { mutableStateOf(draft.name) }
    var price by remember { mutableStateOf(draft.priceCents?.let { BigDecimal.valueOf(it.toLong(), 2).toPlainString() }.orEmpty()) }
    var stock by remember { mutableStateOf(draft.stock?.toString().orEmpty()) }
    val cents = dealAmount(price)
    val count = stock.toIntOrNull()
    MarketPanel(Modifier.fillMaxWidth()) {
        OutlinedTextField(name, { name = it.take(80) }, label = { Text("Product name") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        DealMoneyField("Unit price in USD", price) { price = it }
        OutlinedTextField(stock, { stock = it.filter(Char::isDigit).take(4) }, label = { Text("Units in stock") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(enabled = !disabled && name.isNotBlank() && cents in 1..MAX_LIVE_DEAL_CENTS && count != null && count in 0..9999,
            onClick = { submit(name.trim(), cents, checkNotNull(count)) }) { Text(button) }
    }
}

@Composable
internal fun MarketOfferCard(offer: MarketOffer, content: @Composable () -> Unit = {}) {
    MarketPanel(Modifier.fillMaxWidth()) {
        when (offer.status) {
            "accepted" -> MarketBadge(if (offer.paid) "Paid" else "Confirmed · Unpaid", NegoMint, NegoMintDim)
            "declined" -> MarketBadge("Declined", NegoTextSecondary, NegoSurfaceRaised)
            else -> MarketBadge("Pending review", NegoGold, NegoGoldDim)
        }
        Text(offer.name, style = MaterialTheme.typography.titleLarge)
        Text("${offer.sellerName} · ${offer.quantity} × ${formatCentsCart(offer.unitCents)}",
            color = NegoTextSecondary, style = MaterialTheme.typography.bodyMedium)
        HorizontalDivider(color = NegoBorder)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Items total", Modifier.weight(1f), color = NegoTextSecondary)
            Text(formatCentsCart(offer.quantity * offer.unitCents), style = MaterialTheme.typography.titleLarge, color = NegoViolet)
        }
        content()
    }
}
