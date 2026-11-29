package com.nego.ai.data

import android.content.Context
import com.nego.ai.ai.BuyerDecisionKind
import kotlin.math.abs

/**
 * Makes the Buyer Agent *more personal the more you use it* — without ever
 * storing or syncing the thing that would make that personal: the buyer's
 * actual limit. Stanford HAI's 2026 work on portable personal memory and
 * the broader "AI memory market" all converge on the same open problem:
 * personalization that survives across sessions without becoming a privacy
 * liability. This is a small, honest answer to that, scoped to one number.
 *
 * What's stored, in plain Android SharedPreferences, device-local only,
 * never written to Firestore or any network call: the *ratio* of an
 * accepted offer to the buyer's limit for that session (e.g. 0.92 — "9%
 * under limit"). Never the limit itself, never the offer in isolation.
 * Even that ratio never enters an AI prompt directly — only a short,
 * human-written sentence derived from the aggregate across sessions does
 * (see [personalizationHint]), the same "describe the pattern, not the
 * number" rule the rest of the app follows.
 */
object NegotiationMemory {
    private const val PREFS = "nego_negotiation_memory"
    private const val KEY_RATIOS = "accepted_ratios"
    private const val MAX_SAMPLES = 20
    private const val MIN_SAMPLES_FOR_HINT = 3

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordOutcome(context: Context, buyerLimitCents: Int, offerCents: Int, kind: BuyerDecisionKind) {
        if (kind != BuyerDecisionKind.ACCEPT || buyerLimitCents <= 0) return
        val ratio = offerCents.toFloat() / buyerLimitCents

        val existing = readRatios(context)
        val updated = (existing + ratio).takeLast(MAX_SAMPLES)
        prefs(context).edit().putString(KEY_RATIOS, updated.joinToString(",")).apply()
    }

    private fun readRatios(context: Context): List<Float> =
        prefs(context).getString(KEY_RATIOS, null)
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull() }
            ?: emptyList()

    /**
     * A one-line, non-numeric-secret description of this buyer's negotiating
     * style, built from past sessions on this device only. Returns null
     * until there's enough history to say something meaningful — a cold
     * agent should say nothing, not guess.
     */
    fun personalizationHint(context: Context): String? {
        val ratios = readRatios(context)
        if (ratios.size < MIN_SAMPLES_FOR_HINT) return null

        val avgPercentOverLimit = ((ratios.average() - 1.0) * 100)
        return when {
            abs(avgPercentOverLimit) < 2 -> "This buyer's past accepted deals have landed almost exactly at their limit."
            avgPercentOverLimit > 0 -> "This buyer has historically accepted deals averaging about ${avgPercentOverLimit.toInt()}% over their stated limit when the deal felt fair."
            else -> "This buyer tends to hold firm, historically accepting deals a little under their stated limit."
        }
    }

    fun clear(context: Context) = prefs(context).edit().clear().apply()
}
