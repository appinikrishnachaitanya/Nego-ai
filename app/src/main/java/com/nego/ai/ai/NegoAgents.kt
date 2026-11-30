package com.nego.ai.ai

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

object NegoAgents {

    /** Heavier generative task — a persuasive negotiation ask, still PREFER_ON_DEVICE first. */
    suspend fun negotiationWriter(
        productName: String,
        targetPriceCents: Int,
        reason: String,
        fromSeller: Boolean = false,
    ): Result<AgentOutcome> {
        val parties = if (fromSeller) "a seller to a shopper" else "a shopper to a seller"
        val action = if (fromSeller) "offering" else "asking for"
        val prompt = """
            Write a short, polite message (max 40 words) from $parties,
            $action "$productName" at ${formatCents(targetPriceCents)}.
            Direction: $reason.
            Friendly, direct, no fake urgency.
        """.trimIndent()
        return HybridAgent.run(agent = "Negotiation Writer", task = "Draft a negotiation message", prompt = prompt)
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
    suspend fun explainCart(lines: List<com.nego.ai.data.CartLine>): Result<AgentOutcome> {
        val items = lines.joinToString("\n") {
            "${it.quantity} × ${it.name.take(80)} at ${formatCents(it.unitPriceCents)} each"
        }
        val prompt = """
            Explain this USD shopping cart in two short sentences using only these facts.
            Items: $items
            Subtotal: ${formatCents(lines.sumOf { it.unitPriceCents * it.quantity })}.
            Shipping and taxes are not available. Explain the item subtotal without inventing other costs.
        """.trimIndent()
        return HybridAgent.run(agent = "Cart Assistant", task = "Explain items and total", prompt = prompt)
    }

    suspend fun explainOrder(order: com.nego.ai.data.OrderRecord): Result<AgentOutcome> {
        val prompt = """
            Explain this order in one short sentence using these recorded facts.
            Item: "${order.productName.take(120)}".
            Status: ${order.paymentLabel}
            Recorded savings: ${formatCents(order.savedCents)}.
            Do not infer an order total, shipping, or payment details.
        """.trimIndent()
        return HybridAgent.run(
            agent = "Order Assistant",
            task = "Explain a purchase record",
            prompt = prompt,
            withheld = listOf("paymentId", "captureId"),
        )
    }

    suspend fun orderInsights(orderCount: Int, totalSavedCents: Int): Result<AgentOutcome> {
        val prompt = """
            This purchase history has $orderCount order records.
            Recorded savings are ${formatCents(totalSavedCents)}.
            Summarize this in one short sentence.
            Do not invent prices, payment status, trends, or savings.
        """.trimIndent()
        return HybridAgent.run(agent = "Order Insights Agent", task = "Summarize purchase history", prompt = prompt)
    }

    /** Narrates the result of a local checkout check using public terms. */
    suspend fun explainCheckoutDecision(
        productName: String,
        chosenLabel: String?,
        totalCents: Int,
        approved: Boolean,
    ): Result<AgentOutcome> = HybridAgent.run(
        agent = "Checkout Verifier",
        task = "Explain checkout total decision",
        prompt = checkoutDecisionPrompt(productName, chosenLabel, totalCents, approved),
        withheld = listOf("buyerLimitCents"),
    )

    internal fun checkoutDecisionPrompt(
        productName: String,
        chosenLabel: String?,
        totalCents: Int,
        approved: Boolean,
    ): String {
        val terms = chosenLabel ?: "the selected fulfillment"
        val decision = if (approved) {
            "The local checkout check approved this total. Say checkout can proceed."
        } else {
            "The local checkout check declined this total. Say checkout was blocked and nothing was charged."
        }
        return """
            The checkout total for "$productName" with $terms is ${formatCents(totalCents)}.
            $decision Explain in one short sentence. Do not invent numbers or mention a spending limit.
        """.trimIndent()
    }

    private fun formatCents(cents: Int): String = "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}
