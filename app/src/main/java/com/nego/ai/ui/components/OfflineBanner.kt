package com.nego.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoGoldDim

/**
 * Makes "works with no signal" a visible, honest fact instead of a claim:
 * exactly what still works offline (negotiate, decide, draft — once Gemini
 * Nano is downloaded) versus what needs a network (Firestore sync, checkout)
 * — this is the whole "remote areas" story made concrete on screen.
 */
@Composable
fun OfflineBanner(online: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = !online) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .background(NegoGoldDim, RoundedCornerShape(16.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(30.dp).background(NegoGold.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.WifiOff, contentDescription = null, tint = NegoGold, modifier = Modifier.size(16.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "No network — still fully usable",
                    color = NegoGold,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "Negotiating, deciding and drafting all keep working offline once Gemini Nano is " +
                        "downloaded. Only live sync and checkout need a signal back.",
                    color = NegoGold,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
