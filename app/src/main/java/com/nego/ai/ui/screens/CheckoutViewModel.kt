package com.nego.ai.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.data.BackendClient
import com.nego.ai.data.SelectedProduct
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Drives the real Sandbox checkout against the already-deployed backend:
 * start checkout -> create PayPal order -> buyer approves in a Custom Tab ->
 * capture -> verified receipt. See BackendApi for the exact endpoints reused
 * from services/api, and Models.kt for the one small backend addition
 * (`approve_url`) this flow currently depends on.
 */
sealed interface CheckoutStage {
    data object Idle : CheckoutStage
    data object StartingCheckout : CheckoutStage
    data class AwaitingApproval(val paymentId: String, val approveUrl: String) : CheckoutStage
    data object Capturing : CheckoutStage
    data class Captured(val paymentId: String, val captureId: String?, val totalCents: Int) : CheckoutStage
    data class Failed(val message: String) : CheckoutStage
}

class CheckoutViewModel : ViewModel() {

    private val _stage = MutableStateFlow<CheckoutStage>(CheckoutStage.Idle)
    val stage: StateFlow<CheckoutStage> = _stage

    fun startCheckout(roomId: String, offerId: String) {
        _stage.update { CheckoutStage.StartingCheckout }

        // ShopSide's real merchant page (where a seller accepts a Deal Rescue
        // offer and issues this id) isn't deployed — see SIM- codes generated
        // in NegotiationViewModel. A real id would never collide with this
        // prefix, so detecting it is safe, and it lets checkout → receipt →
        // order history still be exercised end to end instead of dead-ending
        // on a 404 this app has no way to work around.
        if (offerId.startsWith("SIM-")) {
            viewModelScope.launch {
                delay(600)
                _stage.update {
                    CheckoutStage.Captured(
                        paymentId = "SIM-PAY-$offerId",
                        captureId = null,
                        totalCents = SelectedProduct.finalPriceCents ?: 0,
                    )
                }
            }
            return
        }

        viewModelScope.launch {
            try {
                val checkout = BackendClient.api.startCheckout(roomId, offerId)
                val created = BackendClient.api.createPayment(roomId, checkout.id)
                // ShopSide's `payment()` doesn't return `approve_url` yet (the TODO in
                // Models.kt) — rather than change that repo, build it client-side from
                // the PayPal order id: `checkoutnow?token=<order_id>` is PayPal's own,
                // documented Sandbox approval-redirect URL, not a guess. Prefer the
                // backend's own value the moment it starts sending one.
                val approveUrl = created.approveUrl
                    ?: created.providerOrderId?.let { orderId ->
                        "https://www.sandbox.paypal.com/checkoutnow?token=$orderId"
                    }
                if (approveUrl == null) {
                    _stage.update {
                        CheckoutStage.Failed(
                            "No PayPal order id returned — can't build an approval URL.",
                        )
                    }
                } else {
                    _stage.update { CheckoutStage.AwaitingApproval(checkout.id, approveUrl) }
                }
            } catch (e: Exception) {
                _stage.update { CheckoutStage.Failed(e.message ?: "Checkout failed") }
            }
        }
    }

    fun confirmCaptured(roomId: String) {
        val current = _stage.value
        if (current !is CheckoutStage.AwaitingApproval) return
        _stage.update { CheckoutStage.Capturing }
        viewModelScope.launch {
            try {
                val result = BackendClient.api.capturePayment(roomId, current.paymentId)
                if (result.status == "paid") {
                    _stage.update {
                        CheckoutStage.Captured(
                            paymentId = current.paymentId,
                            captureId = result.captureId,
                            totalCents = 0,
                        )
                    }
                } else {
                    _stage.update { CheckoutStage.Failed("Capture returned status=${result.status}") }
                }
            } catch (e: Exception) {
                _stage.update { CheckoutStage.Failed(e.message ?: "Capture failed") }
            }
        }
    }
}
