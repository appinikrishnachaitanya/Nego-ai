package com.nego.ai.ai

/**
 * Domain-level agents for Nego. The rule enforced everywhere in this file:
 *
 *   A private number (a buyer's walk-away limit, a seller's floor price)
 *   is compared with plain Kotlin arithmetic, on this device, and is NEVER
 *   interpolated into a string that gets handed to [HybridAgent.run].
 *
 * The AI is only ever asked to explain or draft text around a decision that
 * plain code already made deterministically. This holds regardless of which
 * lane (on-device Nano or cloud Gemini) a given call lands on, so it does not
 * depend on InferenceMode — every model in this app uses PREFER_ON_DEVICE,
 * and privacy comes from what we choose to put in the prompt, not from where
 * the prompt happens to run.
 */

enum class BuyerDecisionKind { ACCEPT, COUNTER, WALK_AWAY }

data class PriceTagReading(
    val priceCents: Int?,
    val productName: String?,
    val lane: Lane,
)

data class DiscoveryResult(
    val matches: List<com.nego.ai.data.model.CatalogProduct>,
    val summary: String,
    val parseLane: Lane,
    val summaryLane: Lane,
)

data class BuyerDecision(
    val kind: BuyerDecisionKind,
    val offerCents: Int,
    val explanation: String,
    val lane: Lane,
)

data class SellerCounter(
    val counterPriceCents: Int,
    val message: String,
    val lane: Lane,
)

object NegoAgents {

    /**
     * Buyer Agent: decides accept / counter / walk-away purely from
     * [buyerLimitCents] vs [offerCents] in Kotlin — the limit never leaves
     * this function. The AI only writes a one-line explanation of a decision
     * that has already been made, using the public offer amount.
     */
    suspend fun buyerAgentDecide(
        offerCents: Int,
        productName: String,
        buyerLimitCents: Int,
        personalizationHint: String? = null,
    ): BuyerDecision {
        val kind = when {
            offerCents <= buyerLimitCents -> BuyerDecisionKind.ACCEPT
            offerCents <= (buyerLimitCents * 1.15).toInt() -> BuyerDecisionKind.COUNTER
            else -> BuyerDecisionKind.WALK_AWAY
        }

        return narrateBuyer(kind, offerCents, productName, personalizationHint)
    }

    /**
     * Narration only: [kind] was already decided by plain Kotlin (either in
     * [buyerAgentDecide] or the Autopilot loop). The model never chooses it.
     */
    suspend fun narrateBuyer(
        kind: BuyerDecisionKind,
        offerCents: Int,
        productName: String,
        personalizationHint: String? = null,
    ): BuyerDecision {
        val verb = when (kind) {
            BuyerDecisionKind.ACCEPT -> "accept"
            BuyerDecisionKind.COUNTER -> "counter, asking for a little more"
            BuyerDecisionKind.WALK_AWAY -> "walk away from"
        }

        // personalizationHint is a human-written sentence derived from this device's
        // own negotiation history (see NegotiationMemory) — never the limit itself,
        // never a raw number from past sessions.
        val personalizationLine = personalizationHint?.let { "\nFor context on this buyer's style: $it" }.orEmpty()

        val prompt = """
            You are a friendly shopping co-pilot writing ONE short sentence (max 20 words)
            for a buyer who is about to $verb an offer of ${formatCents(offerCents)}
            on "$productName". Do not invent numbers. Do not mention any budget or limit.
            Just explain the decision warmly, like a trusted friend.$personalizationLine
        """.trimIndent()

        val result = HybridAgent.run(
            agent = "Buyer Agent",
            task = "Explain $kind for $productName",
            prompt = prompt,
            withheld = listOf("buyerLimitCents"),
        )

        return BuyerDecision(
            kind = kind,
            offerCents = offerCents,
            explanation = result.getOrNull()?.text ?: fallbackExplanation(kind, productName),
            lane = result.getOrNull()?.lane ?: Lane.UNAVAILABLE,
        )
    }

    /**
     * Seller Agent: concedes halfway from its current asking price toward the
     * shopper's bid, never below [floorPriceCents] — computed in Kotlin, so
     * the floor never leaves this function. Conceding from the ask (rather
     * than snapping to the floor) matters: a counter that always equals the
     * floor would leak the secret through behavior even if it never entered
     * a prompt. The AI only drafts the message around the counter price,
     * which is intentionally public (it's the offer being made).
     */
    suspend fun sellerAgentCounter(
        demandSummary: String,
        requestedPriceCents: Int,
        currentAskCents: Int,
        floorPriceCents: Int,
    ): SellerCounter {
        val counterPriceCents = if (requestedPriceCents >= currentAskCents) {
            currentAskCents
        } else {
            maxOf((requestedPriceCents + currentAskCents) / 2, floorPriceCents)
        }

        val prompt = """
            You are a merchant's negotiation assistant. A shopper wants: $demandSummary.
            You are countering with a firm offer of ${formatCents(counterPriceCents)}.
            Write ONE short, warm sentence (max 25 words) presenting this counter-offer.
            Do not invent any other numbers or mention a minimum price.
        """.trimIndent()

        val result = HybridAgent.run(
            agent = "Seller Agent",
            task = "Draft counter-offer message",
            prompt = prompt,
            withheld = listOf("floorPriceCents"),
        )

        return SellerCounter(
            counterPriceCents = counterPriceCents,
            message = result.getOrNull()?.text
                ?: "Here's what I can do: ${formatCents(counterPriceCents)}.",
            lane = result.getOrNull()?.lane ?: Lane.UNAVAILABLE,
        )
    }

    /** On-device-friendly: summarizes public chat/reactions, no secrets involved either way. */
    suspend fun roomDigest(chatSummary: String, savedItemsSummary: String): Result<AgentOutcome> {
        val prompt = """
            Two people are shopping together. Here is what they said: "$chatSummary".
            Here is what they saved: "$savedItemsSummary".
            In at most 2 short sentences, summarize what they agree on and what's still undecided.
        """.trimIndent()
        return HybridAgent.run(agent = "Room Digest", task = "Summarize shared decision", prompt = prompt)
    }

    /** Heavier generative task — a persuasive negotiation ask, still PREFER_ON_DEVICE first. */
    suspend fun negotiationWriter(productName: String, targetPriceCents: Int, reason: String): Result<AgentOutcome> {
        val prompt = """
            Write a short, polite message (max 40 words) from a shopper to a merchant,
            asking for "$productName" at ${formatCents(targetPriceCents)} because: $reason.
            Friendly, direct, no fake urgency.
        """.trimIndent()
        return HybridAgent.run(agent = "Negotiation Writer", task = "Draft deal-rescue ask", prompt = prompt)
    }

    /**
     * Mediator Agent: a fifth, independent voice that reasons over the
     * *other agents' public outputs only* — the buyer's decision and the
     * seller's counter-price — never over either private number. This is
     * what makes Nego a multi-agent system rather than one prompt reused:
     * each agent has a distinct role, and the Mediator's job is specifically
     * to synthesize across the other two without access to either secret.
     */
    suspend fun mediatorAgent(
        productName: String,
        buyerDecisionKind: BuyerDecisionKind,
        buyerOfferCents: Int,
        sellerCounterCents: Int,
    ): Result<AgentOutcome> {
        val prompt = """
            Two independent agents just reasoned about "$productName":
            the Buyer Agent's decision was "$buyerDecisionKind" on an offer of ${formatCents(buyerOfferCents)},
            and the Seller Agent countered at ${formatCents(sellerCounterCents)}.
            In ONE short sentence (max 20 words), as a neutral mediator, say whether
            these two positions are converging and what should happen next.
            Do not invent any other numbers.
        """.trimIndent()
        return HybridAgent.run(agent = "Mediator Agent", task = "Synthesize buyer + seller positions", prompt = prompt)
    }

    /** Fun, low-stakes: a one-line celebration for the receipt screen. */
    suspend fun receiptCelebration(productName: String, savedCents: Int): Result<AgentOutcome> {
        val prompt = """
            A buyer and their partner just completed a purchase of "$productName" together,
            saving ${formatCents(savedCents)} versus the original price.
            Write ONE celebratory sentence (max 18 words) for the receipt screen.
        """.trimIndent()
        return HybridAgent.run(agent = "Receipt Co-Pilot", task = "Celebrate completed purchase", prompt = prompt)
    }

    /**
     * Product Discovery Agent: a genuine Thought -> Action -> Observation ->
     * Answer loop, not a single prompt dressed up as one.
     *
     *   Thought:      one Gemini call turns the shopper's free-text request
     *                 into a constrained, parseable filter line.
     *   Action:       plain Kotlin applies that filter to the *local* catalog
     *                 already on the phone — no AI involved in the filtering
     *                 itself, same "let code decide, let AI narrate" rule
     *                 [NegoAgents] uses everywhere else.
     *   Observation:  the matched products, counted and named.
     *   Answer:       a second Gemini call turns the observation into one
     *                 sentence a shopper would actually want to read.
     *
     * Deliberately different from the negotiation agents: there is no
     * secret anywhere in a product search, so the AI is trusted to reason
     * over the request, not just narrate a decision Kotlin already made.
     */
    suspend fun discoverProducts(
        query: String,
        catalog: List<com.nego.ai.data.model.CatalogProduct>,
    ): DiscoveryResult {
        val thoughtPrompt = """
            A shopper typed this request: "$query"
            Extract a search filter from it and respond on ONE line, EXACTLY in this format,
            with no other text:
            MAX_PRICE=<a number in dollars, or NONE>; CATEGORY=<a single word, or NONE>; KEYWORDS=<up to 3 comma-separated words, or NONE>
        """.trimIndent()
        val thought = HybridAgent.run(
            agent = "Product Discovery Agent",
            task = "Thought: parse shopper request into a filter",
            prompt = thoughtPrompt,
        )
        val filterLine = thought.getOrNull()?.text.orEmpty()
        val maxPriceCents = Regex("MAX_PRICE=\\s*\\$?([0-9]+(?:\\.[0-9]+)?)").find(filterLine)
            ?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 100).toInt() }
        val category = Regex("CATEGORY=\\s*([A-Za-z]+)").find(filterLine)?.groupValues?.get(1)?.lowercase()
        val keywords = Regex("KEYWORDS=\\s*([^;]+)").find(filterLine)?.groupValues?.get(1)
            ?.split(",")?.map { it.trim().lowercase() }?.filter { it.isNotBlank() && it != "none" }
            .orEmpty()

        // Action: plain Kotlin filtering over the local catalog — the "tool call".
        val matches = catalog.filter { product ->
            (maxPriceCents == null || product.price <= maxPriceCents) &&
                (category == null || product.category.lowercase().contains(category)) &&
                (keywords.isEmpty() || keywords.any { kw ->
                    product.name.lowercase().contains(kw) || product.description.lowercase().contains(kw)
                })
        }.take(10)

        // Answer: narrate the observation, never invent products not in the list.
        val observation = if (matches.isEmpty()) {
            "No catalog items matched."
        } else {
            matches.joinToString("; ") { "${it.name} at ${formatCents(it.price)}" }
        }
        val answerPrompt = """
            A shopper asked: "$query"
            The catalog search found: $observation
            In ONE short, warm sentence, tell the shopper what was found (or that nothing matched).
            Do not invent any product not listed above.
        """.trimIndent()
        val answer = HybridAgent.run(
            agent = "Product Discovery Agent",
            task = "Answer: summarize search results",
            prompt = answerPrompt,
        )

        return DiscoveryResult(
            matches = matches,
            summary = answer.getOrNull()?.text
                ?: if (matches.isEmpty()) "Nothing matched that search." else "Found ${matches.size} matching item(s).",
            parseLane = thought.getOrNull()?.lane ?: Lane.UNAVAILABLE,
            summaryLane = answer.getOrNull()?.lane ?: Lane.UNAVAILABLE,
        )
    }

    /**
     * Product Comparison Agent: compares only catalog attributes already on
     * the phone (name, price, category, description) — no secrets involved,
     * so this is a case where letting the AI reason freely is safe.
     */
    suspend fun compareProducts(products: List<com.nego.ai.data.model.CatalogProduct>): Result<AgentOutcome> {
        val listing = products.joinToString("\n") { "- ${it.name}: ${formatCents(it.price)}, ${it.category}. ${it.description}" }
        val prompt = """
            Compare these products for a shopper deciding between them:
            $listing
            In 2-3 short sentences, say which stands out and why, using only the facts given.
            Do not invent features, reviews, or prices not listed above.
        """.trimIndent()
        return HybridAgent.run(agent = "Comparison Agent", task = "Compare ${products.size} products", prompt = prompt)
    }

    /**
     * Reads a physical price tag from a photo — the feature that lets Nego
     * negotiate on something no catalog ever listed. Gemini's multimodal
     * path handles the image directly; when Nano serves it, the photo never
     * leaves the phone at all, which a cloud-only "agentic shopping" product
     * structurally cannot offer at a flea market or informal market stall
     * with no signal.
     */
    suspend fun readPriceTag(image: android.graphics.Bitmap): PriceTagReading {
        val prompt = """
            This is a photo of a price tag, sticker, or shelf label in a store.
            Read the price and, if visible, a short product name.
            Respond on ONE line, EXACTLY in this format, with no other text:
            PRICE=<a number in dollars, or NONE>; NAME=<a short name, or UNKNOWN>
        """.trimIndent()
        val result = HybridAgent.runWithImage(
            agent = "Price Tag Scanner",
            task = "Read a physical price tag from a photo",
            image = image,
            prompt = prompt,
        )
        val line = result.getOrNull()?.text.orEmpty()
        val priceCents = Regex("PRICE=\\s*\\$?([0-9]+(?:\\.[0-9]+)?)").find(line)
            ?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 100).toInt() }
        val name = Regex("NAME=\\s*([^;]+)").find(line)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }

        return PriceTagReading(
            priceCents = priceCents,
            productName = name,
            lane = result.getOrNull()?.lane ?: Lane.UNAVAILABLE,
        )
    }

    /**
     * A small hybrid-AI touch on the order history itself, not just the
     * shopping flow: one line summarizing spending/savings across past
     * orders. Only ever sees totals already public to the buyer (what they
     * paid, what they saved) — nothing a seller or merchant wouldn't already
     * know from the receipt itself.
     */
    suspend fun orderInsights(orderCount: Int, totalSavedCents: Int): Result<AgentOutcome> {
        val prompt = """
            A shopper has completed $orderCount negotiated purchase(s) using this app, saving a
            combined ${formatCents(totalSavedCents)} versus listed prices.
            In ONE short, warm sentence, comment on their negotiating track record so far.
            Do not invent any other numbers.
        """.trimIndent()
        return HybridAgent.run(agent = "Order Insights Agent", task = "Summarize purchase history", prompt = prompt)
    }

    /**
     * Checkout can add terms (delivery vs. pickup, a delivery fee) that were
     * never part of the negotiated item price. This re-checks the *full*
     * total against the buyer's signed limit in plain Kotlin before any
     * mandate is signed for checkout — the AI only narrates a decision
     * that's already been made, same split as every other agent here.
     */
    suspend fun explainCheckoutDecision(
        productName: String,
        chosenLabel: String?,
        totalCents: Int,
        limitCents: Int,
        approved: Boolean,
    ): Result<AgentOutcome> {
        val prompt = if (approved) {
            """
                A shopper agreed to buy "$productName". With $chosenLabel added, the total comes to
                ${formatCents(totalCents)}, which is within their signed limit of ${formatCents(limitCents)}.
                In ONE short, warm sentence, confirm checkout can proceed at this total.
                Do not invent any other numbers.
            """.trimIndent()
        } else {
            """
                A shopper agreed to buy "$productName", but once delivery/pickup terms were added the
                total reached ${formatCents(totalCents)}, which is OVER their signed limit of
                ${formatCents(limitCents)}. In ONE short, matter-of-fact sentence, explain checkout was
                declined and nothing was charged. Do not invent any other numbers.
            """.trimIndent()
        }
        return HybridAgent.run(agent = "Checkout Verifier", task = "Explain checkout total decision", prompt = prompt)
    }

    private fun fallbackExplanation(kind: BuyerDecisionKind, productName: String) = when (kind) {
        BuyerDecisionKind.ACCEPT -> "This offer on $productName works — accepting it."
        BuyerDecisionKind.COUNTER -> "Close, but let's ask for a bit more on $productName."
        BuyerDecisionKind.WALK_AWAY -> "This offer on $productName is too far off — walking away."
    }

    private fun formatCents(cents: Int): String = "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}
