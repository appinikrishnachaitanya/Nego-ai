package com.nego.ai.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.ai.AgentOutcome
import com.nego.ai.ai.BuyerDecision
import com.nego.ai.ai.BuyerDecisionKind
import com.nego.ai.ai.NegoAgents
import com.nego.ai.ai.SellerCounter
import com.nego.ai.data.ConnectivityStatus
import com.nego.ai.data.NegoAuth
import com.nego.ai.data.NegotiationMemory
import com.nego.ai.data.NegotiationRepository
import com.nego.ai.data.SelectedProduct
import com.nego.ai.trust.MandateAuthority
import com.nego.ai.trust.PaymentMandate
import com.nego.ai.trust.SignedMandate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Shared across every phone in the same negotiation — see NegotiationRepository. */
private const val ROOM_ID = "demo-room"

enum class Fulfillment { PICKUP, DELIVERY }

data class FulfillmentOption(val fulfillment: Fulfillment, val label: String, val totalCents: Int)

/**
 * The result of re-checking the *full* checkout total (item + delivery/pickup
 * terms) against the buyer's signed limit, after the item price alone was
 * already accepted. [chosen] is null when neither option fits — a real
 * decline, not an error. [termsMatchVerified] stands in for what a real
 * seller device would independently check: that the final terms it sees
 * match exactly what the buyer's device signed.
 */
data class CheckoutVerification(
    val chosen: FulfillmentOption?,
    val explanation: String,
    val lane: com.nego.ai.ai.Lane,
    val termsMatchVerified: Boolean,
)

data class NegotiationUiState(
    val productName: String = "Standing Desk + Chair Bundle",
    val offerCents: Int = 29_000,
    val buyerLimitCents: Int = 25_000, // never leaves this screen's state — never read by HybridAgent
    val buyerDecision: BuyerDecision? = null,
    val buyerBusy: Boolean = false,
    val personalizationHint: String? = null,

    val demandSummary: String = "a standing desk and ergonomic chair bundle",
    val requestedPriceCents: Int = 20_000, // the shopper's opening bid
    val floorPriceCents: Int = 23_000, // never leaves this screen's state — never read by HybridAgent
    val sellerCounter: SellerCounter? = null,
    val sellerBusy: Boolean = false,

    val mediatorOutcome: AgentOutcome? = null,
    val mediatorBusy: Boolean = false,

    val signedMandate: SignedMandate? = null,
    val mandateVerified: Boolean = false,

    val openMandate: SignedMandate? = null,
    val autopilotRunning: Boolean = false,
    val autopilotRounds: List<AutopilotRound> = emptyList(),
    val autopilotSummary: String? = null,

    val online: Boolean = true,

    /**
     * ShopSide's real merchant-side "Deal Rescue" page isn't deployed, so
     * there's no way to get a real seller-offer id for checkout. This is a
     * clearly-labeled stand-in generated once the deal is accepted, so the
     * rest of the checkout → receipt → order-history path can still be
     * exercised end to end.
     */
    val simulatedOfferCode: String? = null,

    val deliveryFeeCents: Int = 1_200,
    val preferredFulfillment: Fulfillment = Fulfillment.DELIVERY,
    val checkoutVerification: CheckoutVerification? = null,
)

/** One round of agent-vs-agent haggling, as shown in the Autopilot timeline. */
data class AutopilotRound(
    val round: Int,
    val buyerBidCents: Int,
    val sellerCounterCents: Int,
    val sellerMessage: String,
    val sellerLane: com.nego.ai.ai.Lane,
    val buyerKind: BuyerDecisionKind,
    val buyerLine: String,
    val buyerLane: com.nego.ai.ai.Lane,
)

private const val AUTOPILOT_MAX_ROUNDS = 5
private const val AUTOPILOT_ROUND_DELAY_MS = 700L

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
        viewModelScope.launch {
            ConnectivityStatus.observe(getApplication()).collect { online ->
                _state.update { it.copy(online = online) }
            }
        }

        // Carries the real product the shopper picked on the Catalog screen
        // into this negotiation, replacing the old hardcoded demo numbers.
        // The seller's floor and the buyer's default ceiling are synthesized
        // from the real list price in plain Kotlin (this demo has no real
        // merchant floor data) — both stay editable before Autopilot runs.
        val pickedName = SelectedProduct.name
        val listPrice = SelectedProduct.listPriceCents
        if (pickedName != null && listPrice != null) {
            _state.update {
                it.copy(
                    productName = pickedName,
                    demandSummary = pickedName,
                    offerCents = listPrice,
                    requestedPriceCents = (listPrice * 0.75).toInt(),
                    floorPriceCents = (listPrice * 0.85).toInt(),
                    buyerLimitCents = (listPrice * 0.95).toInt(),
                )
            }
        }
    }

    fun setOffer(cents: Int) = _state.update { it.copy(offerCents = cents) }
    fun setBuyerLimit(cents: Int) = _state.update { it.copy(buyerLimitCents = cents) }
    fun setRequestedPrice(cents: Int) = _state.update { it.copy(requestedPriceCents = cents) }
    fun setFloorPrice(cents: Int) = _state.update { it.copy(floorPriceCents = cents) }
    fun setPreferredFulfillment(f: Fulfillment) = _state.update { it.copy(preferredFulfillment = f) }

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
                recordAcceptance(decision.offerCents)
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
     * ShopSide's merchant-facing "Deal Rescue" page (where a real seller
     * would accept this negotiated price and issue a seller-offer id) isn't
     * deployed, so there's no legitimate way to obtain one. This generates a
     * clearly-labeled stand-in instead, so checkout → receipt → order
     * history can still be exercised end to end rather than dead-ending here.
     */
    private fun recordAcceptance(finalPriceCents: Int) {
        val listPrice = SelectedProduct.listPriceCents ?: NegotiationUiState().offerCents
        SelectedProduct.finalPriceCents = finalPriceCents
        SelectedProduct.savedCents = (listPrice - finalPriceCents).coerceAtLeast(0)
        val suffix = System.currentTimeMillis().toString(36).takeLast(6).uppercase()
        _state.update { it.copy(simulatedOfferCode = "SIM-$suffix") }
        verifyCheckoutAndTerms(finalPriceCents)
    }

    /**
     * Checkout can add terms the negotiated item price never covered — here,
     * a delivery fee if the buyer wants delivery instead of pickup. This
     * re-checks the *full* total against the buyer's signed limit in plain
     * Kotlin, same as every other decision in this app: the AI only narrates
     * a verdict that's already been decided, never makes it. If neither
     * fulfillment option fits, checkout is refused outright — the seller
     * only ever learns that terms were declined, never why, and the buyer's
     * limit never leaves this function.
     */
    private fun verifyCheckoutAndTerms(finalPriceCents: Int) {
        viewModelScope.launch {
            val s = _state.value
            val pickup = FulfillmentOption(Fulfillment.PICKUP, "Pickup", finalPriceCents)
            val delivery = FulfillmentOption(Fulfillment.DELIVERY, "Delivery", finalPriceCents + s.deliveryFeeCents)
            val preferred = if (s.preferredFulfillment == Fulfillment.PICKUP) pickup else delivery
            val fallback = if (s.preferredFulfillment == Fulfillment.PICKUP) delivery else pickup
            val chosen = when {
                preferred.totalCents <= s.buyerLimitCents -> preferred
                fallback.totalCents <= s.buyerLimitCents -> fallback
                else -> null
            }

            val result = NegoAgents.explainCheckoutDecision(
                productName = s.productName,
                chosenLabel = chosen?.label,
                totalCents = chosen?.totalCents ?: preferred.totalCents,
                limitCents = s.buyerLimitCents,
                approved = chosen != null,
            )
            val outcome = result.getOrNull()

            if (chosen != null) {
                val mandate = PaymentMandate(offerId = ROOM_ID, productName = s.productName, maxAmountCents = chosen.totalCents)
                val signed = MandateAuthority.sign(mandate)
                val verified = MandateAuthority.verify(signed)
                // Stands in for the seller's own device independently re-deriving
                // these exact terms and checking them against what the buyer signed.
                val termsMatch = verified && signed.mandate.productName == s.productName &&
                    signed.mandate.maxAmountCents == chosen.totalCents
                SelectedProduct.finalPriceCents = chosen.totalCents
                SelectedProduct.savedCents = (
                    (SelectedProduct.listPriceCents ?: finalPriceCents) - finalPriceCents
                    ).coerceAtLeast(0)
                _state.update {
                    it.copy(
                        signedMandate = signed,
                        mandateVerified = verified,
                        checkoutVerification = CheckoutVerification(
                            chosen = chosen,
                            explanation = outcome?.text.orEmpty(),
                            lane = outcome?.lane ?: com.nego.ai.ai.Lane.UNAVAILABLE,
                            termsMatchVerified = termsMatch,
                        ),
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        checkoutVerification = CheckoutVerification(
                            chosen = null,
                            explanation = outcome?.text.orEmpty(),
                            lane = outcome?.lane ?: com.nego.ai.ai.Lane.UNAVAILABLE,
                            termsMatchVerified = false,
                        ),
                    )
                }
            }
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
                currentAskCents = s.offerCents,
                floorPriceCents = s.floorPriceCents, // stays local — only used for the Kotlin max() inside this call
            )
            _state.update { it.copy(sellerCounter = counter, sellerBusy = false) }

            runCatching {
                NegotiationRepository.pushSellerCounter(ROOM_ID, counter.counterPriceCents, counter.lane)
            }
            maybeRunMediator()
        }
    }

    /**
     * Autopilot: the human signs ONE open mandate (ceiling = their limit,
     * signed by this device's Keystore key, never synced anywhere), then the
     * Buyer and Seller Agents haggle round by round on their own.
     *
     * Every move is plain Kotlin: the seller concedes halfway from its ask
     * toward the bid (never below its floor); the buyer accepts only once the
     * counter is within 3% of its own bid — so it actively pushes the price
     * down instead of grabbing the first thing under the limit — and
     * otherwise raises halfway toward the counter, never above the limit.
     * The agents only narrate each move. A deal only counts if its CLOSED
     * mandate verifies inside the OPEN one — AP2's human-not-present split.
     */
    fun runAutopilot() {
        val s = _state.value
        if (s.autopilotRunning) return

        val open = MandateAuthority.sign(
            PaymentMandate(
                offerId = ROOM_ID,
                productName = s.productName,
                maxAmountCents = s.buyerLimitCents,
                type = com.nego.ai.trust.MandateType.OPEN,
            ),
        )
        _state.update {
            it.copy(
                openMandate = open,
                autopilotRunning = true,
                autopilotRounds = emptyList(),
                autopilotSummary = null,
                buyerDecision = null,
                sellerCounter = null,
                mediatorOutcome = null,
                signedMandate = null,
                mandateVerified = false,
                simulatedOfferCode = null,
            )
        }

        viewModelScope.launch {
            val listPrice = s.offerCents
            var sellerAsk = listPrice
            var buyerBid = s.requestedPriceCents
            var finalDecision: BuyerDecision? = null

            for (round in 1..AUTOPILOT_MAX_ROUNDS) {
                val counter = NegoAgents.sellerAgentCounter(
                    demandSummary = s.demandSummary,
                    requestedPriceCents = buyerBid,
                    currentAskCents = sellerAsk,
                    floorPriceCents = s.floorPriceCents,
                )
                sellerAsk = counter.counterPriceCents

                val isLastRound = round == AUTOPILOT_MAX_ROUNDS
                val kind = when {
                    counter.counterPriceCents <= buyerBid * 103 / 100 &&
                        counter.counterPriceCents <= s.buyerLimitCents -> BuyerDecisionKind.ACCEPT
                    isLastRound && counter.counterPriceCents <= s.buyerLimitCents -> BuyerDecisionKind.ACCEPT
                    isLastRound -> BuyerDecisionKind.WALK_AWAY
                    else -> BuyerDecisionKind.COUNTER
                }
                val narrated = NegoAgents.narrateBuyer(kind, counter.counterPriceCents, s.productName, s.personalizationHint)

                _state.update {
                    it.copy(
                        offerCents = buyerBid,
                        sellerCounter = counter,
                        autopilotRounds = it.autopilotRounds + AutopilotRound(
                            round = round,
                            buyerBidCents = buyerBid,
                            sellerCounterCents = counter.counterPriceCents,
                            sellerMessage = counter.message,
                            sellerLane = counter.lane,
                            buyerKind = kind,
                            buyerLine = narrated.explanation,
                            buyerLane = narrated.lane,
                        ),
                    )
                }

                if (kind != BuyerDecisionKind.COUNTER) {
                    finalDecision = narrated
                    break
                }
                buyerBid = minOf(s.buyerLimitCents, (buyerBid + counter.counterPriceCents) / 2)
                delay(AUTOPILOT_ROUND_DELAY_MS)
            }

            val decision = finalDecision
            if (decision != null && decision.kind == BuyerDecisionKind.ACCEPT) {
                val closed = MandateAuthority.sign(
                    PaymentMandate(
                        offerId = ROOM_ID,
                        productName = s.productName,
                        maxAmountCents = decision.offerCents,
                        type = com.nego.ai.trust.MandateType.CLOSED,
                    ),
                )
                val valid = MandateAuthority.closedWithinOpen(open, closed)
                NegotiationMemory.recordOutcome(getApplication(), s.buyerLimitCents, decision.offerCents, decision.kind)
                recordAcceptance(decision.offerCents)
                val savedVsList = listPrice - decision.offerCents
                _state.update {
                    it.copy(
                        buyerDecision = decision,
                        offerCents = decision.offerCents,
                        signedMandate = closed,
                        mandateVerified = valid,
                        autopilotRunning = false,
                        autopilotSummary = "Deal in ${it.autopilotRounds.size} rounds at " +
                            "${formatCentsVm(decision.offerCents)} — ${formatCentsVm(savedVsList)} off list, " +
                            "settled inside the ceiling you signed.",
                    )
                }
                runCatching {
                    NegotiationRepository.pushBuyerDecision(ROOM_ID, s.productName, decision.offerCents, decision.kind.name, decision.lane)
                    NegotiationRepository.pushSellerCounter(ROOM_ID, sellerAsk, decision.lane)
                }
                maybeRunMediator()
            } else {
                _state.update {
                    it.copy(
                        buyerDecision = decision,
                        autopilotRunning = false,
                        autopilotSummary = "No deal — the seller wouldn't come inside your signed ceiling. Nothing was authorized.",
                    )
                }
            }
        }
    }

    private fun formatCentsVm(cents: Int): String = "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"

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
