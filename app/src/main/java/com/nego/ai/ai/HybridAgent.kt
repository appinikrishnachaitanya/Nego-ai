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
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.content
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Result of one Firebase AI Logic call, with the real lane it ran on. */
data class AgentOutcome(
    val text: String,
    val lane: Lane,
    val durationMs: Long,
)

/**
 * Demo/judge-facing override of which lane the *next* calls are forced onto,
 * via [InferenceMode.ONLY_ON_DEVICE] / [InferenceMode.ONLY_IN_CLOUD] — so the
 * same prompt can be shown running on both lanes back to back, proving hybrid
 * inference rather than asserting it. The real app flow always uses [AUTO]
 * ([InferenceMode.PREFER_ON_DEVICE]).
 */
enum class ForcedLane { AUTO, ON_DEVICE, CLOUD }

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

    /**
     * Used only when a call falls back to the cloud; Nano is tried first for every call.
     * Matches the sibling VaultShield Android app's confirmed-working model name for this
     * same Firebase project's `agentPlatform` backend — `gemini-2.5-flash` returns
     * "Publisher model ... was not found or your project does not have access to it" here.
     */
    private const val CLOUD_FALLBACK_MODEL = "gemini-3.5-flash-lite"

    // Uses the Vertex-backed `agentPlatform` backend, not `googleAI()` — matching the
    // sibling VaultShield Android app (same Firebase project, same firebase-ai version),
    // which hits this backend successfully. `googleAI()` routes through AI Studio's
    // prepaid-credit billing, which this shared project has exhausted.
    private val model: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.agentPlatform("global"))
            .generativeModel(
                modelName = CLOUD_FALLBACK_MODEL,
                onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE),
            )
    }

    /** Forces the next calls onto one lane with [InferenceMode.ONLY_ON_DEVICE] / [InferenceMode.ONLY_IN_CLOUD]. */
    private val onlyOnDeviceModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.agentPlatform("global"))
            .generativeModel(
                modelName = CLOUD_FALLBACK_MODEL,
                onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_ON_DEVICE),
            )
    }
    private val onlyCloudModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.agentPlatform("global"))
            .generativeModel(
                modelName = CLOUD_FALLBACK_MODEL,
                onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_IN_CLOUD),
            )
    }

    /** Lets the UI show Nano download/availability state and trigger the download on a tap. */
    val onDeviceReadiness: OnDeviceReadiness by lazy { OnDeviceReadiness(model) }

    private val _forcedLane = MutableStateFlow(ForcedLane.AUTO)
    val forcedLane: StateFlow<ForcedLane> = _forcedLane

    /** Judge-facing control, exposed from the Routing Inspector — never used by the real negotiation flow. */
    fun setForcedLane(lane: ForcedLane) {
        _forcedLane.value = lane
    }

    private fun activeModel(): GenerativeModel = when (_forcedLane.value) {
        ForcedLane.AUTO -> model
        ForcedLane.ON_DEVICE -> onlyOnDeviceModel
        ForcedLane.CLOUD -> onlyCloudModel
    }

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
    ): Result<AgentOutcome> = runGenerating(agent, task, withheld) { activeModel().generateContent(prompt) }

    /**
     * Same front door, multimodal: lets an agent reason over a photo (e.g. a
     * physical price tag) instead of only text. Gemini Nano's multimodal path
     * is genuinely novel for commerce — it's what lets Nego react to a real
     * store shelf, not just a digital catalog, with the photo never leaving
     * the phone when the on-device lane handles it.
     */
    suspend fun runWithImage(
        agent: String,
        task: String,
        image: Bitmap,
        prompt: String,
        withheld: List<String> = emptyList(),
    ): Result<AgentOutcome> = runGenerating(agent, task, withheld) {
        activeModel().generateContent(content { image(image); text(prompt) })
    }

    private suspend fun runGenerating(
        agent: String,
        task: String,
        withheld: List<String>,
        call: suspend () -> GenerateContentResponse,
    ): Result<AgentOutcome> {
        val startedAt = System.currentTimeMillis()
        return runCatching {
            val response = call()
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
        }.onFailure { error ->
            // A failed call is still logged — honestly, as UNAVAILABLE — rather
            // than silently falling back and letting the UI mislabel a canned
            // string as a successful on-device or cloud response.
            RoutingLog.record(
                RoutingEntry(
                    agent = agent,
                    task = task,
                    lane = Lane.UNAVAILABLE,
                    modelName = CLOUD_FALLBACK_MODEL,
                    withheld = withheld,
                    durationMs = System.currentTimeMillis() - startedAt,
                    outputPreview = "Call failed: ${error.message?.take(160)}",
                ),
            )
        }
    }
}
