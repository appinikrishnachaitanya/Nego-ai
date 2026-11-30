package com.nego.ai.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nego.ai.ai.Lane
import com.nego.ai.ui.theme.NegoAzure
import com.nego.ai.ui.theme.NegoAzureDim
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoMintDim
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoRose

/**
 * The single most important inference indicator: proof, not a claim, of
 * where a given AI response actually ran — read from
 * [com.google.firebase.ai.type.GenerateContentResponse.inferenceSource].
 */
@Composable
fun AgentLaneBadge(lane: Lane, modifier: Modifier = Modifier) {
    AnimatedContent(targetState = lane, modifier = modifier, label = "lane-badge") { current ->
        val (bg, fg, label, icon) = when (current) {
            Lane.ON_DEVICE -> Quad(NegoMintDim, NegoMint, "ON-DEVICE", "⚡")
            Lane.CLOUD -> Quad(NegoAzureDim, NegoAzure, "CLOUD", "☁")
            Lane.UNKNOWN -> Quad(NegoTextMuted.copy(alpha = 0.16f), NegoTextMuted, "SOURCE UNKNOWN", "?")
            Lane.UNAVAILABLE -> Quad(NegoRose.copy(alpha = 0.18f), NegoRose, "UNAVAILABLE", "⚠")
        }
        Row(
            modifier = Modifier
                .background(bg, RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(icon, fontSize = 11.sp, color = fg)
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg, letterSpacing = 0.6.sp)
        }
    }
}

private data class Quad(val bg: androidx.compose.ui.graphics.Color, val fg: androidx.compose.ui.graphics.Color, val label: String, val icon: String)
