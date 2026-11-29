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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nego.ai.ui.components.AgentLaneBadge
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
 * [com.nego.ai.data.NegoAuth]). Every completed negotiation's receipt is
 * recorded here, so "what did I actually pay, and what did I save" survives
 * past the one Receipt screen that showed it in the moment.
 */
@Composable
fun OrdersScreen(onBack: () -> Unit, viewModel: OrdersViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My orders", color = NegoTextPrimary, fontWeight = FontWeight.Bold) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back", color = NegoViolet) } },
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NegoViolet)
            }
            state.error != null -> Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
                Text("Couldn't load your orders: ${state.error}", color = NegoRose)
                Button(onClick = viewModel::load, modifier = Modifier.padding(top = 12.dp)) { Text("Try again") }
            }
            state.orders.isEmpty() -> Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
                Text("No orders yet", color = NegoTextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Negotiate a deal and complete checkout — it'll show up here.",
                    color = NegoTextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.insight?.let { insight ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = NegoGoldDim),
                            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AgentLaneBadge(insight.lane)
                                Text(insight.text, color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                items(state.orders, key = { it.id }) { order ->
                    Card(colors = CardDefaults.cardColors(containerColor = NegoSurface), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(16.dp)) {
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
                            Text(
                                "Saved $${order.savedCents / 100}",
                                color = NegoGold,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}
