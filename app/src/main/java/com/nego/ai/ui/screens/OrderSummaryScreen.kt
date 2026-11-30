package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nego.ai.data.Cart
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.ShopTopBar

private val budgetPattern = Regex("[0-9]{0,7}(\\.[0-9]{0,2})?")

@Composable
fun OrderSummaryScreen(onBack: () -> Unit, onRequestOffer: () -> Unit) {
    val lines = Cart.lines
    val subtotal = lines.sumOf { it.unitPriceCents * it.quantity }
    var limit by remember { mutableStateOf("") }
    var withinLimit by remember(lines, limit) { mutableStateOf<Boolean?>(null) }
    val limitCents = limit.toBigDecimalOrNull()?.movePointRight(2)?.toInt() ?: 0

    Scaffold(topBar = { ShopTopBar("Cart summary", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (lines.isEmpty()) {
                ShopHero("Your cart is empty", "Add products before reviewing your cart.", Icons.Filled.ShoppingBag)
                Button(onClick = onBack) { Text("Back to cart") }
                return@Column
            }
            ShopHero(formatCentsCart(subtotal), "Items subtotal", Icons.Filled.ShoppingBag)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    lines.forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("${line.name} × ${line.quantity}", modifier = Modifier.weight(1f))
                            Text(formatCentsCart(line.unitPriceCents * line.quantity), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    HorizontalDivider()
                    Text("Shipping and taxes appear on the seller’s quote.")
                }
            }
            OutlinedTextField(
                value = limit,
                onValueChange = { if (budgetPattern.matches(it)) limit = it },
                label = { Text("Private spending limit") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { withinLimit = subtotal <= limitCents },
                enabled = limitCents > 0,
            ) { Text("Check subtotal") }
            withinLimit?.let { accepted ->
                Text(
                    if (accepted) "The subtotal is within your limit." else "The subtotal exceeds your limit.",
                    color = if (accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            Text("A seller can quote availability and the final price for your items.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onRequestOffer, modifier = Modifier.fillMaxWidth()) { Text("Request seller offer") }
        }
    }
}
