@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nego.ai.ai.ForcedLane
import com.nego.ai.ai.HybridAgent
import com.nego.ai.ai.RoutingLog
import com.nego.ai.ui.components.AgentLaneBadge
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import com.nego.ai.ui.theme.NegoRose
import kotlinx.coroutines.launch

/**
 * A judge-facing audit trail: every Firebase AI Logic call this app has
 * made, in order, with the lane it actually ran on and the fields that
 * were withheld from its prompt. This is what turns "we route privately"
 * from a claim in a README into something a judge can scroll through live.
 */
@Composable
fun RoutingInspectorScreen(onBack: () -> Unit) {
    val entries by RoutingLog.entries.collectAsState()
    val forcedLane by HybridAgent.forcedLane.collectAsState()
    var testRunning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Routing Inspector", color = NegoTextPrimary) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Close") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Prove hybrid, don't claim it: force the same prompt onto one lane, run it, " +
                        "then force the other — the badge below is read back from the SDK, never guessed.",
                    color = NegoTextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LaneChip("Auto", forcedLane == ForcedLane.AUTO) { HybridAgent.setForcedLane(ForcedLane.AUTO) }
                    LaneChip("Force on-device", forcedLane == ForcedLane.ON_DEVICE) {
                        HybridAgent.setForcedLane(ForcedLane.ON_DEVICE)
                    }
                    LaneChip("Force cloud", forcedLane == ForcedLane.CLOUD) {
                        HybridAgent.setForcedLane(ForcedLane.CLOUD)
                    }
                }
                Button(
                    enabled = !testRunning,
                    onClick = {
                        testRunning = true
                        scope.launch {
                            HybridAgent.run(
                                agent = "Hybrid Test",
                                task = "Prove which lane '${forcedLane.name}' actually runs on",
                                prompt = "In one short sentence, say hello as a shopping assistant.",
                            )
                            testRunning = false
                        }
                    },
                ) {
                    Text(if (testRunning) "Running..." else "Run test call on this lane")
                }
            }
            if (entries.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    Text(
                        "No AI calls yet. Run the test call above, or the Buyer/Seller Agent on the Negotiation screen.",
                        color = NegoTextSecondary,
                    )
                }
            } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(entries) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = NegoSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(entry.agent, color = NegoTextPrimary, style = MaterialTheme.typography.titleMedium)
                            AgentLaneBadge(entry.lane)
                        }
                        Text(entry.task, color = NegoTextSecondary, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "\"${entry.outputPreview}\"",
                            color = NegoTextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("${entry.durationMs} ms", color = NegoTextMuted, style = MaterialTheme.typography.labelMedium)
                            if (entry.withheld.isNotEmpty()) {
                                Text(
                                    "withheld: ${entry.withheld.joinToString()}",
                                    color = NegoRose,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun LaneChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = NegoViolet,
            selectedLabelColor = Color.White,
        ),
    )
}
