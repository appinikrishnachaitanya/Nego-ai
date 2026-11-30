package com.nego.ai.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveDealTest {
    @Test
    fun bothRolesEnforceTheirOwnPrivateLimit() {
        assertTrue(fitsDealLimit(DealRole.BUYER, 8400, 9000))
        assertFalse(fitsDealLimit(DealRole.BUYER, 9600, 9000))
        assertTrue(fitsDealLimit(DealRole.SELLER, 8400, 8400))
        assertFalse(fitsDealLimit(DealRole.SELLER, 8300, 8400))
        assertFalse(fitsDealLimit(DealRole.SELLER, 8400, 0))
    }

    @Test
    fun onlyTheOtherParticipantCanRespondBeforeAgreement() {
        val deal = LiveDeal("code", "buyer", "seller", "Headphones", 8400, DealRole.SELLER, 1, false)

        assertTrue(deal.canRespond(DealRole.BUYER))
        assertFalse(deal.canRespond(DealRole.SELLER))
        assertFalse(deal.copy(sellerUid = "").canRespond(DealRole.BUYER))
        assertFalse(deal.copy(accepted = true).canRespond(DealRole.BUYER))
    }
}
