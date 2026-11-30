package com.nego.ai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nego.ai.ai.AgentOutcome

@Composable
internal fun AiExplanationCard(
    title: String,
    detail: String,
    action: String,
    fallbackDisclosure: String? = null,
    applySuggestion: ((AgentOutcome) -> Unit)? = null,
    generate: suspend () -> Result<AgentOutcome>,
) {
    var request by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AgentOutcome?>(null) }
    var failed by remember { mutableStateOf(false) }
    var confirmingFallback by remember { mutableStateOf(false) }

    LaunchedEffect(request) {
        if (request == 0) return@LaunchedEffect
        running = true
        failed = false
        result = generate().getOrNull()?.takeIf { it.text.isNotBlank() }
        failed = result == null
        running = false
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            result?.let {
                AgentLaneBadge(it.lane)
                SelectionContainer { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
                if (applySuggestion != null) {
                    TextButton(onClick = { applySuggestion(it) }) { Text("Use suggestions") }
                }
            }
            if (failed) {
                Text("AI is unavailable right now.", style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = {
                    if (fallbackDisclosure == null) request++
                    else confirmingFallback = true
                },
                enabled = !running,
            ) {
                if (running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (failed) "Try again" else action)
            }
        }
    }
    if (confirmingFallback && fallbackDisclosure != null) {
        AlertDialog(
            onDismissRequest = { confirmingFallback = false },
            title = { Text("Allow cloud fallback?") },
            text = { Text("Nego prefers on-device AI. If it can’t run locally, Firebase may process $fallbackDisclosure in the cloud.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmingFallback = false
                    request++
                }) { Text("Continue with AI") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingFallback = false }) { Text("Cancel") }
            },
        )
    }
}
