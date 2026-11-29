package com.nego.ai.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.ai.AgentOutcome
import com.nego.ai.ai.BuyerDecision
import com.nego.ai.ai.BuyerDecisionKind
import com.nego.ai.ai.NegoAgents
import com.nego.ai.ai.SellerCounter
import com.nego.ai.data.NegoAuth
import com.nego.ai.data.NegotiationMemory
import com.nego.ai.data.NegotiationRepository
import com.nego.ai.trust.MandateAuthority
import com.nego.ai.trust.PaymentMandate
import com.nego.ai.trust.SignedMandate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Shared across every phone in the same negotiation — see NegotiationRepository. */
private const val ROOM_ID = "demo-room"

data class NegotiationUiState(
    val productName: String = "Standing Desk + Chair Bundle",
    val offerCents: Int = 29_000,
    val buyerLimitCents: Int = 25_000, // never leaves this screen's state — never read by HybridAgent
    val buyerDecision: BuyerDecision? = null,
    val buyerBusy: Boolean = false,
    val personalizationHint: String? = null,

    val demandSummary: String = "a standing desk and ergonomic chair bundle",
    val requestedPriceCents: Int = 25_000,
    val floorPriceCents: Int = 23_000, // never leaves this screen's state — never read by HybridAgent
    val sellerCounter: SellerCounter? = null,
    val sellerBusy: Boolean = false,

    val mediatorOutcome: AgentOutcome? = null,
    val mediatorBusy: Boolean = false,

    val signedMandate: SignedMandate? = null,
    val mandateVerified: Boolean = false,
)

/**
 * Orchestrates three independent agents (see [NegoAgents]) and syncs their
 * *public* outputs to Firestore via [NegotiationRepository] so a second
 * phone in the same room sees the negotiation progress live. Also drives
 * two frontier features that are genuinely still being worked out
 * industry-wide, not settled: a device-signed payment mandate
 * ([com.nego.ai.trust.MandateAuthority], inspired by Google's early-stage
 * Agent Payments Protocol) and on-device negotiation personalization
 * ([NegotiationMemory]) that never syncs off this phone.
 */
class NegotiationViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(NegotiationUiState())
    val state: StateFlow<NegotiationUiState> = _state

    init {
        viewModelScope.launch { runCatching { NegoAuth.ensureSignedIn() } }
        _state.update { it.copy(personalizationHint = NegotiationMemory.personalizationHint(getApplication())) }
    }

    fun setOffer(cents: Int) = _state.update { it.copy(offerCents = cents) }
    fun setBuyerLimit(cents: Int) = _state.update { it.copy(buyerLimitCents = cents) }
    fun setRequestedPrice(cents: Int) = _state.update { it.copy(requestedPriceCents = cents) }
    fun setFloorPrice(cents: Int) = _state.update { it.copy(floorPriceCents = cents) }

    fun runBuyerAgent() {
        val s = _state.value
        _state.update { it.copy(buyerBusy = true) }
        viewModelScope.launch {
            val decision = NegoAgents.buyerAgentDecide(
                offerCents = s.offerCents,
                productName = s.productName,
                buyerLimitCents = s.buyerLimitCents, // stays local — only used for the Kotlin comparison inside this call
                personalizationHint = s.personalizationHint,
            )
            _state.update { it.copy(buyerDecision = decision, buyerBusy = false) }

            NegotiationMemory.recordOutcome(getApplication(), s.buyerLimitCents, decision.offerCents, decision.kind)

            if (decision.kind == BuyerDecisionKind.ACCEPT) {
                signMandateFor(decision)
            }

            runCatching {
                NegotiationRepository.pushBuyerDecision(
                    roomId = ROOM_ID,
                    productName = s.productName,
                    offerCents = decision.offerCents,
                    kind = decision.kind.name,
                    lane = decision.lane,
                )
            }
            maybeRunMediator()
        }
    }

    /**
     * Signs a [PaymentMandate] capping what Nego may pay at exactly the
     * already-decided offer amount — the signature comes from this device's
     * Android Keystore key, never from the LLM. See MandateAuthority's doc
     * for why that split matters.
     */
    private fun signMandateFor(decision: BuyerDecision) {
        val mandate = PaymentMandate(
            offerId = ROOM_ID,
            productName = _state.value.productName,
            maxAmountCents = decision.offerCents,
        )
        val signed = MandateAuthority.sign(mandate)
        val verified = MandateAuthority.verify(signed)
        _state.update { it.copy(signedMandate = signed, mandateVerified = verified) }
    }

    fun runSellerAgent() {
        val s = _state.value
        _state.update { it.copy(sellerBusy = true) }
        viewModelScope.launch {
            val counter = NegoAgents.sellerAgentCounter(
                demandSummary = s.demandSummary,
                requestedPriceCents = s.requestedPriceCents,
                floorPriceCents = s.floorPriceCents, // stays local — only used for the Kotlin max() inside this call
            )
            _state.update { it.copy(sellerCounter = counter, sellerBusy = false) }

            runCatching {
                NegotiationRepository.pushSellerCounter(ROOM_ID, counter.counterPriceCents, counter.lane)
            }
            maybeRunMediator()
        }
    }

    /** The Mediator Agent only has something to say once both other agents have spoken. */
    private suspend fun maybeRunMediator() {
        val s = _state.value
        val buyer = s.buyerDecision ?: return
        val seller = s.sellerCounter ?: return
        if (s.mediatorBusy || s.mediatorOutcome != null) return

        _state.update { it.copy(mediatorBusy = true) }
        val result = NegoAgents.mediatorAgent(
            productName = s.productName,
            buyerDecisionKind = buyer.kind,
            buyerOfferCents = buyer.offerCents,
            sellerCounterCents = seller.counterPriceCents,
        )
        val outcome = result.getOrNull()
        _state.update { it.copy(mediatorOutcome = outcome, mediatorBusy = false) }
        if (outcome != null) {
            runCatching { NegotiationRepository.pushMediatorVerdict(ROOM_ID, outcome.text, outcome.lane) }
        }
    }
}
