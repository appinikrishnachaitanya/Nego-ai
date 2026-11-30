package com.nego.ai.trust

import com.nego.ai.data.CartLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutQuoteTest {
    private val quote = CheckoutQuote(
        offerId = "offer",
        lines = listOf(CartLine("headphones", "Headphones", 8400, 1)),
        fulfillment = CheckoutFulfillment.PICKUP,
        feeCents = 0,
    )

    @Test
    fun changedFulfillmentInvalidatesApprovalAtSameTotal() {
        val changed = quote.copy(fulfillment = CheckoutFulfillment.DELIVERY)

        assertEquals(quote.totalCents, changed.totalCents)
        assertTrue(quote.matches(quote.toMandate()))
        assertFalse(changed.matches(quote.toMandate()))
    }

    @Test
    fun sameTotalWithDifferentItemOrCurrencyRequiresNewApproval() {
        val mandate = quote.toMandate()

        assertFalse(quote.copy(lines = listOf(CartLine("other", "Other item", 8400, 1))).matches(mandate))
        assertFalse(quote.copy(currency = "EUR").matches(mandate))
        assertFalse(quote.copy(offerId = "different-offer").matches(mandate))
    }
}
