package com.nego.ai.trust

import com.nego.ai.data.CartLine
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest

enum class CheckoutFulfillment(val label: String) {
    PICKUP("Pickup"),
    DELIVERY("Delivery"),
    MERCHANT_TERMS("Merchant terms"),
}

data class CheckoutQuote(
    val offerId: String,
    val lines: List<CartLine>,
    val fulfillment: CheckoutFulfillment,
    val feeCents: Int,
    val currency: String = "USD",
    val merchantTotalCents: Int? = null,
    val merchantName: String? = null,
) {
    val subtotalCents: Int get() = lines.sumOf { it.unitPriceCents * it.quantity }
    val totalCents: Int get() = merchantTotalCents ?: (subtotalCents + feeCents)

    fun toMandate(): PaymentMandate = PaymentMandate(
        offerId = offerId,
        productName = lines.singleOrNull()?.name ?: "Shopping cart",
        maxAmountCents = totalCents,
        checkoutTermsDigest = termsDigest(),
    )

    fun matches(mandate: PaymentMandate): Boolean =
        mandate.type == MandateType.CLOSED &&
            mandate.offerId == offerId &&
            mandate.maxAmountCents == totalCents &&
            mandate.checkoutTermsDigest == termsDigest()

    private fun termsDigest(): String {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { data ->
            data.writeUTF(currency)
            data.writeUTF(fulfillment.name)
            data.writeInt(feeCents)
            data.writeUTF(merchantName.orEmpty())
            data.writeInt(lines.size)
            for (line in lines.sortedBy { it.productId }) {
                data.writeUTF(line.productId)
                data.writeUTF(line.name)
                data.writeInt(line.unitPriceCents)
                data.writeInt(line.quantity)
            }
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(bytes.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
