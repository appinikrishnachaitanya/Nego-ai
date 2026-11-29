package com.nego.ai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nego.ai.ai.OnDeviceReadiness
import com.nego.ai.ui.screens.OnDeviceViewModel
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet

/**
 * The one piece of UI that makes the "on-device" half of the demo real.
 * Without tapping this, Gemini Nano is never downloaded and every agent
 * call lands in the cloud lane — silently, correctly (PREFER_ON_DEVICE
 * falls back), but with no on-device badge to show a judge. This card
 * exists so that fallback is a choice you can see, not a surprise.
 */
@Composable
fun OnDeviceCard(viewModel: OnDeviceViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()

    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("On-device Gemini Nano", style = MaterialTheme.typography.titleLarge, color = NegoTextPrimary)

            when (val s = state) {
                is OnDeviceReadiness.State.Unknown -> Text("Checking…", color = NegoTextSecondary)

                is OnDeviceReadiness.State.Available -> Text(
                    "✓ Ready — every agent call below will try this phone first.",
                    color = NegoMint,
                    style = MaterialTheme.typography.bodyMedium,
                )

                is OnDeviceReadiness.State.Downloadable -> {
                    Text(
                        "Not downloaded yet. Every call will still work — it'll just always " +
                            "land in the cloud lane until you tap below.",
                        color = NegoTextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = viewModel::startDownload, modifier = Modifier.fillMaxWidth()) {
                        Text("Download on-device model")
                    }
                }

                is OnDeviceReadiness.State.Downloading -> {
                    Text("Downloading… ${(s.progress * 100).toInt()}%", color = NegoViolet)
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                }

                is OnDeviceReadiness.State.Unavailable -> Text(
                    "Not supported on this device (needs AICore, e.g. Pixel 9+/Galaxy S25+). " +
                        "Every call below will land in the cloud lane — still real, still logged, " +
                        "just not this half of the demo.",
                    color = NegoTextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
