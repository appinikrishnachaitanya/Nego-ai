@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.nego.ai.data.model.CatalogProduct
import com.nego.ai.ui.components.AgentLaneBadge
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
 * be a hardcoded demo product. Three bottom-nav destinations (Shop / Scan /
 * Compare), not FABs bolted onto one screen — each is its own real place.
 */
@Composable
fun CatalogScreen(
    onProductChosen: () -> Unit,
    onOpenRoutingInspector: () -> Unit,
    onOpenOrders: () -> Unit,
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
                    actions = { BuyerAvatar() },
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
                Text(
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
                    ShopTab.SHOP -> ShopTabContent(state, viewModel, onProductChosen)
                    ShopTab.SCAN -> ScanTabContent(state, viewModel, scanLauncher, uploadLauncher)
                    ShopTab.COMPARE -> CompareTabContent(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun ShopTabContent(state: CatalogUiState, viewModel: CatalogViewModel, onProductChosen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OfflineBanner(online = state.online)

        Text("What are you looking for?", style = MaterialTheme.typography.titleSmall, color = NegoTextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        "Search products...",
                        color = NegoTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
            )
            Button(onClick = viewModel::search, enabled = !state.searching) {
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

    when {
        state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = NegoViolet)
        }
        state.error != null -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Couldn't load the catalog: ${state.error}", color = NegoRose)
            Button(onClick = viewModel::loadCatalog) { Text("Try again") }
        }
        else -> {
            val products = state.discoveryResult?.matches?.takeIf { it.isNotEmpty() } ?: state.products
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(products, key = { _, p -> p.id }) { index, product ->
                    ProductCard(
                        product = product,
                        tileIndex = index,
                        selectedForCompare = product.id in state.compareSelection,
                        onToggleCompare = { viewModel.toggleCompare(product.id) },
                        onChoose = {
                            viewModel.selectProduct(product)
                            onProductChosen()
                        },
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

/**
 * A genuinely varied, multi-hue tile per card — deliberately not a single
 * repeated brand color, and deliberately not blue+yellow (that pairing reads
 * as a specific other shopping app's identity, not Nego's).
 */
private val TileGradients = listOf(
    Color(0xFF4B3FC2) to Color(0xFF6C5CE7),
    Color(0xFF0F6E56) to Color(0xFF5DCAA5),
    Color(0xFF993C1D) to Color(0xFFF0997B),
    Color(0xFF993556) to Color(0xFFED93B1),
    Color(0xFF854F0B) to Color(0xFFEF9F27),
)

@Composable
private fun ProductCard(
    product: CatalogProduct,
    tileIndex: Int,
    selectedForCompare: Boolean,
    onToggleCompare: () -> Unit,
    onChoose: () -> Unit,
) {
    val (tileStart, tileEnd) = TileGradients[tileIndex % TileGradients.size]
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onChoose),
    ) {
        Column(verticalArrangement = Arrangement.SpaceBetween) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(
                        Brush.linearGradient(listOf(tileStart, tileEnd)),
                        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    categoryIcon(product.category),
                    contentDescription = product.category,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(40.dp),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(product.category.uppercase(), color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }

            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        product.name,
                        color = NegoTextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        product.description,
                        color = NegoTextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "$${product.price / 100}.${(product.price % 100).toString().padStart(2, '0')}",
                    color = NegoGold,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedButton(onClick = onToggleCompare, modifier = Modifier.fillMaxWidth()) {
                    Text(if (selectedForCompare) "✓ Comparing" else "Compare", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
