package com.nego.ai.ui.screens

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nego.ai.data.BackendClient
import com.nego.ai.data.CartLine
import com.nego.ai.data.model.MerchantCheckout
import com.nego.ai.trust.CheckoutFulfillment
import com.nego.ai.trust.CheckoutQuote
import com.nego.ai.trust.MandateAuthority
import com.nego.ai.trust.SignedMandate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

sealed interface CheckoutStage {
    data object Idle : CheckoutStage
    data object Loading : CheckoutStage
    data class Review(val checkout: MerchantCheckout, val message: String? = null) : CheckoutStage
    data class AwaitingApproval(
        val checkout: MerchantCheckout,
        val approval: SignedMandate,
        val approveUrl: String,
        val message: String? = null,
    ) : CheckoutStage
    data class Captured(val checkout: MerchantCheckout, val captureId: String) : CheckoutStage
    data class Failed(val message: String) : CheckoutStage
}

class CheckoutViewModel : ViewModel() {
    private val api get() = BackendClient.api
    private val _stage = MutableStateFlow<CheckoutStage>(CheckoutStage.Idle)
    val stage: StateFlow<CheckoutStage> = _stage

    fun startCheckout(roomId: String, offerId: String) {
        if (_stage.value != CheckoutStage.Idle && _stage.value !is CheckoutStage.Failed) return
        runCheckout {
            val checkout = currentCheckout(roomId) ?: run {
                val created = api.startCheckout(roomId, offerId)
                checkNotNull(currentCheckout(roomId)).also { check(it.id == created.id) }
            }
            check(checkout.quoteId == offerId && checkout.total > 0 && checkout.currency == "USD" &&
                checkout.items.isNotEmpty()) {
                "The selected offer does not match the seller’s checkout."
            }
            if (checkout.status == "paid" && !checkout.capture.isNullOrBlank()) {
                CheckoutStage.Captured(checkout, checkout.capture)
            } else {
                CheckoutStage.Review(checkout)
            }
        }
    }

    fun approveQuote(roomId: String) {
        val review = _stage.value as? CheckoutStage.Review ?: return
        runCheckout(onFailure = { review.copy(message = it) }) {
            val approval = MandateAuthority.sign(review.checkout.asQuote().toMandate())
            val latest = requireMatchingQuote(roomId, review.checkout, approval)
            val payment = api.createPayment(roomId, latest.id)
            if (payment.status == "paid" && !payment.captureId.isNullOrBlank()) {
                CheckoutStage.Captured(latest, payment.captureId)
            } else {
                val url = payment.approveUrl ?: payment.providerOrderId?.let {
                    "https://www.sandbox.paypal.com/checkoutnow?token=${Uri.encode(it)}"
                } ?: error("PayPal approval is unavailable.")
                val target = Uri.parse(url)
                check(target.scheme == "https" && target.host == "www.sandbox.paypal.com" &&
                    target.userInfo == null && target.port in listOf(-1, 443)) {
                    "PayPal returned an unexpected approval address."
                }
                CheckoutStage.AwaitingApproval(latest, approval, url)
            }
        }
    }

    fun confirmCaptured(roomId: String) {
        val pending = _stage.value as? CheckoutStage.AwaitingApproval ?: return
        runCheckout(onFailure = { pending.copy(message = it) }) {
            val latest = requireMatchingQuote(roomId, pending.checkout, pending.approval)
            if (latest.status == "paid" && !latest.capture.isNullOrBlank()) {
                return@runCheckout CheckoutStage.Captured(latest, latest.capture)
            }
            val result = try {
                api.capturePayment(roomId, latest.id)
            } catch (_: HttpException) {
                api.paymentStatus(roomId, latest.id)
            }
            if (result.status == "paid" && !result.captureId.isNullOrBlank()) {
                CheckoutStage.Captured(latest, result.captureId)
            } else {
                pending.copy(message = "Payment is still unverified. Check PayPal and try confirming again.")
            }
        }
    }

    private fun runCheckout(
        onFailure: (String) -> CheckoutStage = { CheckoutStage.Failed(it) },
        action: suspend () -> CheckoutStage,
    ) {
        _stage.value = CheckoutStage.Loading
        viewModelScope.launch {
            _stage.value = try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: HttpException) {
                onFailure(
                    when (error.code()) {
                        401, 403 -> "Only the merchant room’s payer can review this checkout."
                        404, 409 -> "The seller offer is unavailable. Confirm it has been accepted and is still valid."
                        else -> "The payment service is unavailable. Check your connection and try again."
                    },
                )
            } catch (error: IllegalStateException) {
                onFailure(error.message ?: "The seller’s quote could not be verified.")
            } catch (_: Exception) {
                onFailure("Couldn’t reach the payment service. Try again.")
            }
        }
    }

    private suspend fun requireMatchingQuote(
        roomId: String,
        previous: MerchantCheckout,
        signed: SignedMandate,
    ): MerchantCheckout {
        val latest = currentCheckout(roomId)
        check(latest != null && latest.quoteId == previous.quoteId &&
            MandateAuthority.verifyCheckout(signed, latest.asQuote())) {
            "The seller’s quote changed. Return to checkout and review the updated terms."
        }
        return latest
    }

    private suspend fun currentCheckout(roomId: String): MerchantCheckout? {
        val response = api.currentCheckout(roomId)
        if (!response.isSuccessful) throw HttpException(response)
        return response.body()
    }

    private fun MerchantCheckout.asQuote(): CheckoutQuote = CheckoutQuote(
        offerId = id,
        lines = items.map { CartLine("${it.product}:${it.variant}", it.name, it.price, it.quantity) },
        fulfillment = CheckoutFulfillment.MERCHANT_TERMS,
        feeCents = 0,
        currency = currency,
        merchantTotalCents = total,
        merchantName = merchantName,
    )
}
