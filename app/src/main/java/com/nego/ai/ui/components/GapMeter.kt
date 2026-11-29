package com.nego.ai.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nego.ai.ui.theme.NegoBorder
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoViolet

/**
 * A live "how far apart are they" visual: the buyer's offer and the
 * seller's counter plotted on the same scale, animating toward each other
 * as new agent results come in. Pure UI, no AI, no network — just makes
 * the negotiation's progress legible at a glance instead of two numbers in
 * two separate cards.
 */
@Composable
fun NegotiationGapMeter(buyerOfferCents: Int, sellerCounterCents: Int?, modifier: Modifier = Modifier) {
    val counter = sellerCounterCents ?: buyerOfferCents
    val low = minOf(buyerOfferCents, counter) * 0.92f
    val high = maxOf(buyerOfferCents, counter) * 1.08f
    val span = (high - low).coerceAtLeast(1f)

    val buyerFraction by animateFloatAsState(
        targetValue = ((buyerOfferCents - low) / span).coerceIn(0f, 1f),
        animationSpec = tween(600),
        label = "buyer-position",
    )
    val sellerFraction by animateFloatAsState(
        targetValue = ((counter - low) / span).coerceIn(0f, 1f),
        animationSpec = tween(600),
        label = "seller-position",
    )

    Column(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
            Text("Buyer", color = NegoViolet, style = MaterialTheme.typography.labelMedium)
            Text(
                if (sellerCounterCents == null) "Waiting for Seller Agent…" else "Gap: \$${Math.abs(buyerOfferCents - counter) / 100}",
                color = NegoTextMuted,
                style = MaterialTheme.typography.labelMedium,
            )
            Text("Seller", color = NegoGold, style = MaterialTheme.typography.labelMedium)
        }
        Box(Modifier.fillMaxWidth().height(28.dp)) {
            Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                val trackY = size.height / 2
                drawLine(
                    color = NegoBorder,
                    start = Offset(0f, trackY),
                    end = Offset(size.width, trackY),
                    strokeWidth = 4f,
                )
                val buyerX = size.width * buyerFraction
                val sellerX = size.width * sellerFraction
                drawLine(
                    color = NegoViolet.copy(alpha = 0.5f),
                    start = Offset(minOf(buyerX, sellerX), trackY),
                    end = Offset(maxOf(buyerX, sellerX), trackY),
                    strokeWidth = 6f,
                )
                drawCircle(color = NegoViolet, radius = 9f, center = Offset(buyerX, trackY))
                if (sellerCounterCents != null) {
                    drawCircle(color = NegoGold, radius = 9f, center = Offset(sellerX, trackY), style = Stroke(width = 3f))
                    drawCircle(color = NegoGold, radius = 5f, center = Offset(sellerX, trackY))
                }
            }
        }
    }
}
