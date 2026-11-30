package com.nego.ai.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutDecisionPromptTest {
    @Test
    fun approvalIncludesPublicTermsAndDecision() {
        val prompt = NegoAgents.checkoutDecisionPrompt("Headphones", "pickup", 8_400, approved = true)

        assertTrue(prompt.contains("Headphones"))
        assertTrue(prompt.contains("pickup"))
        assertTrue(prompt.contains("$84.00"))
        assertTrue(prompt.contains("checkout can proceed"))
        assertFalse(prompt.contains("declined this total"))
    }

    @Test
    fun declineIncludesPublicTotalWithoutAPrivateAmount() {
        val prompt = NegoAgents.checkoutDecisionPrompt("Headphones", "delivery", 9_600, approved = false)

        assertTrue(prompt.contains("checkout was blocked and nothing was charged"))
        assertEquals(listOf("$96.00"), Regex("""\$[0-9]+\.[0-9]{2}""").findAll(prompt).map { it.value }.toList())
    }
}
