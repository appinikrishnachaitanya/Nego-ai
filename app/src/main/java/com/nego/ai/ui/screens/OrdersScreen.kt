@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.components.ShopHero
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nego.ai.ai.NegoAgents
import com.nego.ai.ui.components.AiExplanationCard
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoGoldDim
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Purchase history for this signed-in identity — anonymous or Google (see
 * [com.nego.ai.data.NegoAuth]). Includes cart checkout receipts and paid
 * marketplace offers for the same buyer.
 */
@Composable
internal fun OrdersScreen(onBack: () -> Unit, onOpenMarketOrder: (String) -> Unit, viewModel: OrdersViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val count = state.orders.size + state.marketplaceOrders.size

    Scaffold(
        topBar = { ShopTopBar("Orders", onBack) },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NegoViolet)
            }
            state.error != null && count == 0 -> Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
                Text(state.error.orEmpty(), color = NegoRose)
                Button(onClick = viewModel::load, modifier = Modifier.padding(top = 12.dp)) { Text("Try again") }
            }
            count == 0 -> Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("No orders yet", color = NegoTextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.guest) "Completed orders appear here for your current guest session."
                    else "Completed orders for this account will appear here.",
                    color = NegoTextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    ShopHero("Purchase history", "$count ${if (count == 1) "order" else "orders"}", Icons.Filled.Receipt)
                }
                state.error?.let { message ->
                    item {
                        Text(message, color = NegoRose)
                        TextButton(onClick = viewModel::load) { Text("Try again") }
                    }
                }
                item {
                    key(state.orders, state.marketplaceOrders) {
                        val savings = state.orders.sumOf { it.savedCents }
                        AiExplanationCard(
                            title = "Order insights",
                            detail = "${formatCentsCart(savings)} in recorded savings.",
                            action = "Generate insights",
                            fallbackDisclosure = "your order counts and combined savings",
                        ) {
                            NegoAgents.orderInsights(count, savings)
                        }
                    }
                }
                items(state.marketplaceOrders, key = { "market-${it.id}" }) { order ->
                    MarketOfferCard(order) {
                        TextButton(onClick = { onOpenMarketOrder(order.id) }) { Text("View order summary") }
                    }
                }
                items(state.orders, key = { it.id }) { order ->
                    var expanded by remember(order.id) { mutableStateOf(false) }
                    Card(colors = CardDefaults.cardColors(containerColor = NegoSurface), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), shape = RoundedCornerShape(16.dp)) {
                        Column {
                            Row(Modifier.padding(14.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(40.dp).background(NegoGoldDim, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Receipt, contentDescription = null, tint = NegoGold, modifier = Modifier.size(20.dp))
                                }
                                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                    Text(order.productName, color = NegoTextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(order.timestampMs)),
                                        color = NegoTextMuted,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                if (order.savedCents > 0) Text(
                                    "Saved ${formatCentsCart(order.savedCents)}",
                                    color = NegoGold,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (expanded) {
                                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)) {
                                    AiExplanationCard(
                                        title = "Order details",
                                        detail = order.paymentLabel,
                                        action = "Explain order",
                                        fallbackDisclosure = "this order’s item name, payment status, and recorded savings",
                                    ) { NegoAgents.explainOrder(order) }
                                }
                            }
                            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text(if (expanded) "Hide details" else "Order details")
                            }
                        }
                    }
                }
            }
        }
    }
}
