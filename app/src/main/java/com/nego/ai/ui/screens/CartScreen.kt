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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.components.ShopHero
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nego.ai.ai.NegoAgents
import com.nego.ai.data.Cart
import com.nego.ai.ui.components.AiExplanationCard
import com.nego.ai.data.CartLine
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoSurfaceRaised
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import com.nego.ai.ui.theme.NegoVioletDeep

/**
 * The plain, non-negotiated checkout path — some purchases don't warrant
 * haggling. Sits alongside the Negotiation flow rather than replacing it.
 */
@Composable
fun CartScreen(
    onBack: () -> Unit,
    onProceedToOrderSummary: () -> Unit,
) {
    val lines = Cart.lines

    Scaffold(
        topBar = { ShopTopBar("Cart", onBack) },
    ) { padding ->
        if (lines.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.size(84.dp).background(NegoSurfaceRaised, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.ShoppingCartCheckout, contentDescription = null, tint = NegoTextMuted, modifier = Modifier.size(40.dp))
                }
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 16.dp))
                Text("Your cart is empty", color = NegoTextPrimary, style = MaterialTheme.typography.titleMedium)
                Button(onClick = onBack, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Browse products")
                }
            }
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    val count = Cart.itemCount()
                    ShopHero("Your cart", "$count ${if (count == 1) "item" else "items"} ready to review", Icons.Filled.ShoppingCartCheckout)
                }
                item {
                    key(lines) {
                        AiExplanationCard(
                            title = "Cart assistant",
                            detail = "${formatCentsCart(Cart.subtotalCents())} in items before shipping and taxes.",
                            action = "Explain my cart",
                            fallbackDisclosure = "the item names, quantities, and prices in your cart",
                        ) { NegoAgents.explainCart(lines) }
                    }
                }
                items(lines, key = { it.productId }) { line ->
                    CartLineCard(line)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, NegoSurface)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Subtotal (${Cart.itemCount()} item${if (Cart.itemCount() == 1) "" else "s"})", color = NegoTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    Text(formatCentsCart(Cart.subtotalCents()), color = NegoTextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                Button(
                    onClick = onProceedToOrderSummary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Review cart", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun CartLineCard(line: CartLine) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Brush.linearGradient(listOf(NegoVioletDeep, NegoViolet)), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(line.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
            }

            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(line.name, color = NegoTextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                Text(formatCentsCart(line.unitPriceCents) + " each", color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { Cart.setQuantity(line.productId, line.quantity - 1) },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Filled.Remove,
                        contentDescription = "Decrease",
                        tint = if (line.quantity <= 1) NegoRose else NegoTextPrimary,
                    )
                }
                Text(
                    "${line.quantity}",
                    color = NegoTextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                IconButton(
                    onClick = { Cart.setQuantity(line.productId, line.quantity + 1) },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase", tint = NegoTextPrimary)
                }
            }

            Text(
                formatCentsCart(line.unitPriceCents * line.quantity),
                color = NegoGold,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}

internal fun formatCentsCart(cents: Int): String = "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
