@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.nego.ai.data.Cart
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.ShopTopBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nego.ai.ui.theme.NegoGoldDim
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet

@Composable
fun CheckoutSetupScreen(
    onBack: () -> Unit,
    onContinue: (roomId: String, offerId: String) -> Unit,
    viewModel: CheckoutSetupViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    var shopperName by rememberSaveable { mutableStateOf("Nego shopper") }
    var productGoal by rememberSaveable {
        mutableStateOf(Cart.lines.joinToString(", ") { "${it.quantity} × ${it.name}" })
    }

    Scaffold(topBar = { ShopTopBar("Seller offers", onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ShopHero("Get offers from sellers", "Review availability and the final price before paying.", Icons.Filled.ShoppingBag)
            when (val s = state) {
                is RoomCreationState.Idle -> {
                    Text(
                        "Your request",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NegoTextPrimary,
                    )
                    Text(
                        "Sending this request shares the details below with eligible sellers. Their offers appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NegoTextSecondary,
                    )
                    OutlinedTextField(
                        value = shopperName,
                        onValueChange = { shopperName = it },
                        label = { Text("Your name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = productGoal,
                        onValueChange = { productGoal = it },
                        label = { Text("What you're shopping for") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { viewModel.requestSellerOffers(shopperName, productGoal) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = productGoal.isNotBlank(),
                    ) { Text("Request seller offers") }
                }

                is RoomCreationState.Creating -> {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(color = NegoViolet)
                            Text("Preparing your request…", color = NegoTextSecondary)
                        }
                    }
                }

                is RoomCreationState.Failed -> {
                    Card(colors = CardDefaults.cardColors(containerColor = NegoSurface), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), shape = RoundedCornerShape(16.dp)) {
                        Text(
                            s.message,
                            color = NegoRose,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    Button(
                        onClick = { viewModel.requestSellerOffers(shopperName, productGoal) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Try again") }
                }

                is RoomCreationState.Created -> {
                    Card(colors = CardDefaults.cardColors(containerColor = NegoGoldDim), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NegoMint, modifier = Modifier.size(20.dp))
                            Text(
                                "Your seller request",
                                color = NegoTextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }

                    if (s.requestSent) {
                        TextButton(onClick = viewModel::refreshOffers, enabled = !s.busy) {
                            Text("Refresh offers")
                        }
                    } else if (!s.busy) {
                        Button(onClick = viewModel::requestOffers, modifier = Modifier.fillMaxWidth()) {
                            Text("Retry sending request")
                        }
                    }
                    if (s.busy) CircularProgressIndicator(Modifier.size(22.dp))
                    s.message?.let { Text(it, color = NegoTextSecondary) }

                    s.offers.filter { it.status in setOf("OFFER_PUBLISHED", "COUNTERED", "ACCEPTED") }.forEach { offer ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(offer.merchantName ?: "Seller offer", style = MaterialTheme.typography.titleMedium)
                                Text("${formatCentsCart(offer.priceCents)} USD", style = MaterialTheme.typography.titleLarge)
                                Button(
                                    enabled = !s.busy,
                                    onClick = {
                                        if (offer.status == "ACCEPTED") onContinue(s.roomId, offer.id)
                                        else viewModel.acceptOffer(offer, onContinue)
                                    },
                                ) { Text(if (offer.status == "ACCEPTED") "Review checkout" else "Accept and review checkout") }
                            }
                        }
                    }
                }
            }
        }
    }
}
