package com.nego.ai.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.OnDeviceConfig
// `Firebase.ai(...)` is a Kotlin extension function from the firebase-ai artifact.
// Package verified against the Android get-started guide's code sample; if this
// import shows unresolved in the IDE, let it auto-import `Firebase.ai` instead —
// everything else on this page (GenerativeModel, InferenceMode, OnDeviceConfig,
// InferenceSource, PublicPreviewAPI) is confirmed from the official Kotlin
// reference pages under com.google.firebase.ai / com.google.firebase.ai.type.
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI

/** Result of one Firebase AI Logic call, with the real lane it ran on. */
data class AgentOutcome(
    val text: String,
    val lane: Lane,
    val durationMs: Long,
)

/**
 * The single front door for every AI call this app makes, so the hackathon's
 * core rule — "all AI inference must go through Firebase AI Logic" — is true
 * by construction: nothing in this codebase is allowed to call a model any
 * other way.
 *
 * Every model in Nego is created with [InferenceMode.PREFER_ON_DEVICE]: try
 * Gemini Nano on this phone first, and transparently fall back to the cloud
 * model when Nano isn't available or isn't warmed up yet. We never *decide*
 * the lane ourselves — we read [com.google.firebase.ai.type.GenerateContentResponse.inferenceSource]
 * back from the SDK after the call completes, so the on-device/cloud badge
 * shown in the UI (and logged to [RoutingLog]) is what actually happened,
 * not a guess.
 *
 * Privacy is handled one layer below this, not here: callers in
 * [com.nego.ai.ai.NegoAgents] never put a secret (a buyer's walk-away limit,
 * a seller's floor price) into a prompt string in the first place, so it
 * does not matter which lane a given call lands on — the secret was never
 * sent anywhere, on-device or cloud.
 */
@OptIn(PublicPreviewAPI::class)
object HybridAgent {

    /** Used only when a call falls back to the cloud; Nano is tried first for every call. */
    private const val CLOUD_FALLBACK_MODEL = "gemini-2.5-flash"

    private val model: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
            .generativeModel(
                modelName = CLOUD_FALLBACK_MODEL,
                onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE),
            )
    }

    /** Lets the UI show Nano download/availability state and trigger the download on a tap. */
    val onDeviceReadiness: OnDeviceReadiness by lazy { OnDeviceReadiness(model) }

    /**
     * @param agent human-readable name of the calling agent, e.g. "Buyer Agent" — shown in the Routing Inspector.
     * @param task human-readable one-line description of what this call was for.
     * @param prompt the full prompt. Callers MUST have already stripped any private fields out of it.
     * @param withheld names of fields that were deliberately left out of [prompt] (for the Routing Inspector).
     */
    suspend fun run(
        agent: String,
        task: String,
        prompt: String,
        withheld: List<String> = emptyList(),
    ): Result<AgentOutcome> = runCatching {
        val startedAt = System.currentTimeMillis()
        val response = model.generateContent(prompt)
        val durationMs = System.currentTimeMillis() - startedAt

        val lane = when (response.inferenceSource) {
            InferenceSource.ON_DEVICE -> Lane.ON_DEVICE
            InferenceSource.IN_CLOUD -> Lane.CLOUD
            else -> Lane.CLOUD
        }
        val text = response.text.orEmpty().trim()

        RoutingLog.record(
            RoutingEntry(
                agent = agent,
                task = task,
                lane = lane,
                modelName = CLOUD_FALLBACK_MODEL,
                withheld = withheld,
                durationMs = durationMs,
                outputPreview = text.take(180),
            ),
        )

        AgentOutcome(text = text, lane = lane, durationMs = durationMs)
    }
}
