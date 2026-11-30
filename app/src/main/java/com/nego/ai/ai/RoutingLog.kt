package com.nego.ai.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Where a single Firebase AI Logic call actually ran, read back from the SDK
 * — never guessed. [UNAVAILABLE] means the call itself failed (e.g. no
 * network, App Check rejected, both lanes unreachable) and the text shown
 * is a local fallback string, never an AI response — the Routing Inspector
 * must show this honestly rather than mislabel it as a successful lane.
 */
enum class Lane { ON_DEVICE, CLOUD, UNKNOWN, UNAVAILABLE }

/**
 * One entry in the Routing Inspector: a judge-facing, truthful record of every
 * AI call this app makes — which agent asked, what it was for, where it ran,
 * and what private data was withheld from the prompt before it was sent anywhere.
 */
data class RoutingEntry(
    val id: String = UUID.randomUUID().toString(),
    val agent: String,
    val task: String,
    val lane: Lane,
    val modelName: String?,
    val withheld: List<String>,
    val durationMs: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val outputPreview: String,
)

object RoutingLog {
    private val _entries = MutableStateFlow<List<RoutingEntry>>(emptyList())
    val entries: StateFlow<List<RoutingEntry>> = _entries

    fun record(entry: RoutingEntry) {
        _entries.update { (listOf(entry) + it).take(100) }
    }

    fun clear() {
        _entries.value = emptyList()
    }
}
