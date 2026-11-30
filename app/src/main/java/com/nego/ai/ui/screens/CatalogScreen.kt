@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nego.ai.data.Cart
import com.nego.ai.data.MarketListing
import com.nego.ai.data.Marketplace
import com.nego.ai.data.NegoAuth
import com.nego.ai.data.model.CatalogProduct
import com.nego.ai.ui.components.MarketActionRow
import com.nego.ai.ui.components.AgentLaneBadge
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.BuyerAvatar
import com.nego.ai.ui.components.OfflineBanner
import com.nego.ai.ui.theme.NegoBorder
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoSurfaceRaised
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import com.nego.ai.ui.theme.NegoVioletDeep
import com.nego.ai.ui.theme.NegoVioletGlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private enum class ShopTab(val label: String, val icon: ImageVector) {
    SHOP("Shop", Icons.Filled.Storefront),
    SCAN("Scan", Icons.Filled.CameraAlt),
    COMPARE("Compare", Icons.Filled.Compare),
}

/**
 * The shopping layer: browse the real, already-deployed backend's catalog,
 * ask a Product Discovery Agent to find something in plain language, pick
 * up to three items for the Comparison Agent, then tap one to carry its
 * real listed price into the Negotiation screen — replacing what used to
 * be a preselected product. Three bottom-nav destinations (Shop / Scan /
 * Compare), not FABs bolted onto one screen — each is its own real place.
 */
@Composable
fun CatalogScreen(
    onProductChosen: () -> Unit,
    onRequestSellerOffers: (String) -> Unit,
    onSignedOut: () -> Unit,
    onOpenMarketplace: (String?, Boolean) -> Unit,
    onOpenRoutingInspector: () -> Unit,
    onOpenOrders: () -> Unit,
    onOpenCart: () -> Unit,
    onOpenLiveDeal: () -> Unit,
    viewModel: CatalogViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(ShopTab.SHOP) }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) viewModel.scanPriceTag(bitmap, onReady = onProductChosen)
    }
    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val bitmap = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                    android.graphics.ImageDecoder.decodeBitmap(source)
                } else {
                    @Suppress("DEPRECATION")
                    android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            }.getOrNull()
            if (bitmap != null) viewModel.scanPriceTag(bitmap, onReady = onProductChosen)
        }
    }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    var showHowItWorks by remember { mutableStateOf(false) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = NegoSurface) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(Brush.linearGradient(listOf(NegoVioletDeep, NegoViolet)), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("N", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text("Nego", color = NegoTextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Nego negotiates. You decide.", color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { scope.launch { drawerState.close() } }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = NegoTextMuted)
                    }
                }
                HorizontalDivider(color = NegoBorder)
                NavigationDrawerItem(
                    label = { Text("Shop") },
                    icon = { Icon(Icons.Filled.Storefront, contentDescription = null) },
                    selected = true,
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = NegoVioletGlow,
                        selectedTextColor = NegoVioletDeep,
                        selectedIconColor = NegoVioletDeep,
                        unselectedTextColor = NegoTextPrimary,
                        unselectedIconColor = NegoTextPrimary,
                    ),
                    onClick = { scope.launch { drawerState.close() } },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Live deals") },
                    icon = { Icon(Icons.Filled.Storefront, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenLiveDeal()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Routing Inspector") },
                    icon = { Icon(Icons.Filled.Radar, contentDescription = null) },
                    selected = false,
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedTextColor = NegoTextPrimary,
                        unselectedIconColor = NegoTextPrimary,
                    ),
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenRoutingInspector()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                NavigationDrawerItem(
                    label = { Text("My orders") },
                    icon = { Icon(Icons.Filled.Receipt, contentDescription = null) },
                    selected = false,
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedTextColor = NegoTextPrimary,
                        unselectedIconColor = NegoTextPrimary,
                    ),
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenOrders()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                NavigationDrawerItem(
                    label = { Text("How Nego works") },
                    icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                    selected = false,
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedTextColor = NegoTextPrimary,
                        unselectedIconColor = NegoTextPrimary,
                    ),
                    onClick = {
                        scope.launch { drawerState.close() }
                        showHowItWorks = true
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
                HorizontalDivider(color = NegoBorder, modifier = Modifier.padding(vertical = 6.dp))
                NavigationDrawerItem(
                    label = { Text("Sign out") },
                    icon = { Icon(Icons.Filled.Storefront, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch {
                            drawerState.close()
                            NegoAuth.signOut(context)
                            onSignedOut()
                        }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }
        },
    ) {
        if (showHowItWorks) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showHowItWorks = false },
                title = { Text("How Nego works") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Your walk-away limit and the seller's floor price are compared in plain Kotlin, " +
                                "on this phone. Neither number ever enters an AI prompt — the Buyer, Seller, and " +
                                "Mediator agents only explain decisions that code already made.",
                            color = NegoTextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "Every AI call tries Gemini Nano on-device first, and falls back to the cloud only " +
                                "when Nano isn't available — check the Routing Inspector to see exactly where " +
                                "each call actually ran, not a guess.",
                            color = NegoTextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "Once a deal closes, your phone's own hardware key signs a payment mandate capped " +
                                "at that exact price — the AI drafts messages, but only this device's Keystore " +
                                "key can authorize a payment.",
                            color = NegoTextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHowItWorks = false }) { Text("Got it", color = NegoViolet) }
                },
            )
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(Brush.linearGradient(listOf(NegoVioletDeep, NegoViolet)), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Text("Nego", color = NegoTextPrimary, fontWeight = FontWeight.Bold)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu", tint = NegoTextPrimary)
                        }
                    },
                    actions = {
                        val itemCount = Cart.itemCount()
                        IconButton(onClick = onOpenCart) {
                            BadgedBox(
                                badge = {
                                    if (itemCount > 0) {
                                        Badge(containerColor = NegoGold) { Text("$itemCount") }
                                    }
                                },
                            ) {
                                Icon(Icons.Filled.ShoppingCart, contentDescription = "Cart", tint = NegoTextPrimary)
                            }
                        }
                        BuyerAvatar(onSignedOut = onSignedOut)
                    },
                )
            },
            bottomBar = {
                NavigationBar(containerColor = NegoSurface) {
                    ShopTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NegoViolet,
                                selectedTextColor = NegoViolet,
                                indicatorColor = NegoVioletGlow,
                                unselectedIconColor = NegoTextMuted,
                                unselectedTextColor = NegoTextMuted,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                if (selectedTab != ShopTab.SHOP) Text(
                    when (selectedTab) {
                        ShopTab.SHOP -> "Shop"
                        ShopTab.SCAN -> "Scan a price tag"
                        ShopTab.COMPARE -> "Compare"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = NegoTextPrimary,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                when (selectedTab) {
                    ShopTab.SHOP -> ShopTabContent(state, viewModel, onRequestSellerOffers, onOpenMarketplace)
                    ShopTab.SCAN -> ScanTabContent(state, viewModel, scanLauncher, uploadLauncher)
                    ShopTab.COMPARE -> CompareTabContent(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun ShopTabContent(
    state: CatalogUiState,
    viewModel: CatalogViewModel,
    onRequestSellerOffers: (String) -> Unit,
    onOpenMarketplace: (String?, Boolean) -> Unit,
) {
    val products = state.products
    var sellerShop by rememberSaveable { mutableStateOf(true) }
    var sellerQuery by rememberSaveable { mutableStateOf("") }
    var listingRetry by remember { mutableStateOf(0) }
    val sellerListings by produceState<Result<List<MarketListing>>?>(null, sellerShop, listingRetry) {
        value = null
        if (!sellerShop) return@produceState
        Marketplace.activeListingUpdates()
            .catch { value = Result.failure(it) }
            .collect { value = Result.success(it) }
    }
    val matchingListings = sellerListings?.getOrNull().orEmpty().filter { listing ->
        val query = sellerQuery.trim()
        listing.name.contains(query, ignoreCase = true) || listing.sellerName.contains(query, ignoreCase = true)
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(146.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ShopHero("Shop the catalog", "Browse seller inventory or search live retailer listings.", Icons.Filled.Storefront)
                OfflineBanner(online = state.online)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = sellerShop, onClick = { sellerShop = true },
                        label = { Text("Shop from Nego sellers") })
                    FilterChip(selected = !sellerShop, onClick = { sellerShop = false },
                        label = { Text("Retailers") })
                }
                if (sellerShop) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onOpenMarketplace(null, true) }) { Text("Offers I sent") }
                        TextButton(onClick = { onRequestSellerOffers(sellerQuery.trim()) }) { Text("Request an item") }
                    }
                    OutlinedTextField(
                        value = sellerQuery,
                        onValueChange = { sellerQuery = it.take(80) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Search seller products or stores") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = viewModel::setQuery,
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                Text(
                                    "Search retailer listings...",
                                    color = NegoTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            shape = RoundedCornerShape(16.dp),
                        )
                        Button(onClick = viewModel::search, enabled = !state.searching && state.query.isNotBlank()) {
                            Text(if (state.searching) "..." else "Search")
                        }
                    }

                    state.discoveryResult?.let { result ->
                        Card(colors = CardDefaults.cardColors(containerColor = NegoSurfaceRaised), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AgentLaneBadge(result.parseLane)
                                    AgentLaneBadge(result.summaryLane)
                                }
                                Text(result.summary, color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = viewModel::clearSearch) { Text("Clear", color = NegoViolet) }
                            }
                        }
                    }
                }
            }
        }
        when {
            sellerShop -> {
                when {
                    sellerListings == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    sellerListings?.isFailure == true -> item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Text("Couldn’t load seller products.", color = NegoRose)
                            TextButton(onClick = { listingRetry++ }) { Text("Try again") }
                        }
                    }
                    matchingListings.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(if (sellerQuery.isBlank()) "No published products are in stock yet."
                            else "No seller products or stores match your search.")
                    }
                    else -> items(matchingListings, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { listing ->
                        MarketActionRow(
                            title = listing.name,
                            detail = "${listing.sellerName} · ${formatCentsCart(listing.priceCents)} each · ${listing.stock} in stock",
                            icon = Icons.Filled.Storefront,
                            onClick = { onOpenMarketplace(listing.id, false) },
                        )
                    }
                }
            }
            state.searching -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.error != null -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.error, color = NegoRose)
                    Button(onClick = viewModel::search, enabled = state.query.isNotBlank()) { Text("Try again") }
                }
            }
            state.searched && products.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text("No in-stock USD listings found.", modifier = Modifier.padding(vertical = 16.dp))
            }
            products.isNotEmpty() -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (state.discoveryResult == null) "Explore products" else "Search results",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                items(products, key = { it.id }) { product ->
                    ProductCard(
                        product = product,
                        selectedForCompare = product.id in state.compareSelection,
                        onToggleCompare = { viewModel.toggleCompare(product.id) },
                        onAddToCart = { Cart.add(product) },
                        onChoose = { onRequestSellerOffers(product.name) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanTabContent(
    state: CatalogUiState,
    viewModel: CatalogViewModel,
    scanLauncher: androidx.activity.result.ActivityResultLauncher<Void?>,
    uploadLauncher: androidx.activity.result.ActivityResultLauncher<String>,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier.size(72.dp).background(NegoVioletGlow, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = NegoViolet, modifier = Modifier.size(32.dp))
        }
        Text(
            "Point your camera at a real price tag — Gemini reads it instantly, on-device where " +
                "supported, and never uploads the photo to start a catalog listing.",
            color = NegoTextSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = { if (!state.scanningTag) scanLauncher.launch(null) },
            enabled = !state.scanningTag,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(if (state.scanningTag) "Reading tag..." else "Take a photo", modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(
            onClick = { uploadLauncher.launch("image/*") },
            enabled = !state.scanningTag,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Upload from gallery", modifier = Modifier.padding(start = 8.dp))
        }

        state.scanResult?.let { reading ->
            Card(colors = CardDefaults.cardColors(containerColor = NegoSurfaceRaised), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AgentLaneBadge(reading.lane)
                    Text(
                        if (reading.priceCents != null) {
                            "Read \"${reading.productName ?: "item"}\" at " +
                                "$${reading.priceCents / 100}.${(reading.priceCents % 100).toString().padStart(2, '0')} " +
                                "— starting a negotiation on it."
                        } else {
                            "Couldn't read a price in that photo — try again with the tag closer and in focus."
                        },
                        color = NegoTextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = viewModel::clearScan) { Text("Dismiss", color = NegoViolet) }
                }
            }
        }
    }
}

@Composable
private fun CompareTabContent(state: CatalogUiState, viewModel: CatalogViewModel) {
    val selected = state.products.filter { it.id in state.compareSelection }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selected.isEmpty()) {
            Text(
                "Pick 2–3 products from Shop (tap \"Compare\" on a card) and they'll show up here.",
                color = NegoTextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            selected.forEach { product ->
                Card(colors = CardDefaults.cardColors(containerColor = NegoSurface), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(product.name, color = NegoTextPrimary, fontWeight = FontWeight.Bold)
                            Text(
                                "$${product.price / 100}.${(product.price % 100).toString().padStart(2, '0')}",
                                color = NegoGold,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        TextButton(onClick = { viewModel.toggleCompare(product.id) }) { Text("Remove", color = NegoRose) }
                    }
                }
            }
            Button(
                onClick = viewModel::runComparison,
                enabled = selected.size >= 2 && !state.comparing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.comparing) "Comparing..." else "Compare these ${selected.size}") }

            state.comparisonText?.let { text ->
                Card(colors = CardDefaults.cardColors(containerColor = NegoSurfaceRaised), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.comparisonLane?.let { AgentLaneBadge(it) }
                        Text(text, color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

private fun categoryIcon(category: String): ImageVector = when (category.lowercase()) {
    "headphones", "audio" -> Icons.Filled.Headset
    "furniture" -> Icons.Filled.Chair
    "electronics" -> Icons.Filled.Devices
    "clothing", "apparel" -> Icons.Filled.Checkroom
    else -> Icons.Filled.ShoppingBag
}

@Composable
private fun ProductCard(
    product: CatalogProduct,
    selectedForCompare: Boolean,
    onToggleCompare: () -> Unit,
    onAddToCart: () -> Unit,
    onChoose: () -> Unit,
) {
    var justAdded by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(justAdded) {
        if (justAdded) {
            kotlinx.coroutines.delay(1200)
            justAdded = false
        }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        border = BorderStroke(1.dp, NegoBorder),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(128.dp).background(NegoSurfaceRaised)
                .clickable(onClickLabel = "Request seller offers for ${product.name}", onClick = onChoose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(categoryIcon(product.category), null, Modifier.size(44.dp), tint = NegoViolet)
            IconButton(
                onClick = onToggleCompare,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            ) {
                Box(
                    Modifier.size(34.dp).background(
                        if (selectedForCompare) NegoVioletDeep else NegoSurface,
                        androidx.compose.foundation.shape.CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (selectedForCompare) Icons.Filled.Check else Icons.Filled.CompareArrows,
                        if (selectedForCompare) "Remove ${product.name} from comparison" else "Compare ${product.name}",
                        Modifier.size(18.dp),
                        tint = if (selectedForCompare) Color.White else NegoVioletDeep,
                    )
                }
            }
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(product.retailer, color = NegoTextSecondary, style = MaterialTheme.typography.labelMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(product.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(formatCentsCart(product.price), style = MaterialTheme.typography.titleLarge, color = NegoVioletDeep)
                IconButton(onClick = {
                    onAddToCart()
                    justAdded = true
                }) {
                    Box(
                        Modifier.size(36.dp).background(NegoSurfaceRaised, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (justAdded) Icons.Filled.Check else Icons.Filled.ShoppingCart,
                            if (justAdded) "Added ${product.name} to cart" else "Add ${product.name} to cart",
                            Modifier.size(18.dp),
                            tint = NegoVioletDeep,
                        )
                    }
                }
            }
            Button(onClick = onChoose, modifier = Modifier.fillMaxWidth()) {
                Text("Get offers", maxLines = 1)
            }
        }
    }
}
