package com.nego.ai.data.model

import com.squareup.moshi.Json

/**
 * Wire models for the existing deployed ShopSide/Nego backend
 * (services/api in the main repo). Only the fields this app actually
 * reads/writes are modeled — the backend returns much more per room.
 */

/** Matches the backend's `Entry` Pydantic model exactly — verified against a live POST /api/rooms call. */
data class CreateRoomRequest(
    val name: String,
    val title: String,
    val mode: String = "general",
    @Json(name = "initial_request") val initialRequest: String = "",
)

data class RoomDetail(
    val id: String,
    val payer: String,
)

/** POST /api/rooms returns {"room": {...}, "invite": "<bare code, not a URL>"}. */
data class RoomEnvelope(
    val room: RoomDetail,
    val invite: String,
)

data class CheckoutResponse(
    val id: String,
    val total: Int,
    val currency: String,
    val status: String,
)

data class MerchantCheckoutLine(
    val product: String,
    val variant: String,
    val quantity: Int,
    val price: Int,
    val name: String,
)

data class MerchantCheckout(
    val id: String,
    val items: List<MerchantCheckoutLine>,
    val total: Int,
    val currency: String,
    val status: String,
    val capture: String?,
    @Json(name = "quote_id") val quoteId: String?,
    @Json(name = "merchant_name") val merchantName: String?,
    @Json(name = "reference_total") val referenceTotal: Int?,
)

/**
 * NOTE for whoever owns services/api: `POST /api/rooms/{r}/payments/{id}/create`
 * currently returns only {status, order_id, local_order_id, capture} — the raw
 * PayPal order id, not the hosted approval link. PayPal's own `/v2/checkout/orders`
 * response already contains a `links` array with `rel: "approve"`; that `href`
 * just needs to be passed through as `approve_url` so a native client (this app)
 * can open it. Everything else about the payment flow is reused as-is.
 */
data class PaymentActionResponse(
    val status: String,
    @Json(name = "order_id") val providerOrderId: String? = null,
    @Json(name = "local_order_id") val localOrderId: String? = null,
    @Json(name = "capture") val captureId: String? = null,
    @Json(name = "approve_url") val approveUrl: String? = null,
)

/** A retailer listing with the current eligible USD offer, priced in cents. */
data class CatalogProduct(
    val id: String,
    val name: String,
    val price: Int,
    val currency: String,
    val description: String,
    val category: String,
    val retailer: String = "",
)

data class ProductSearchRequest(val query: String)

data class ProductSearchResponse(val products: List<ProviderProduct>)

data class ProviderProduct(
    val id: String,
    val name: String,
    val description: String?,
    val category: String?,
    val source: String,
    val offers: List<ProviderOffer>,
)

data class ProviderOffer(
    val retailer: String,
    @Json(name = "price_cents") val priceCents: Long?,
    val currency: String,
    val availability: String?,
)

data class SellerOffer(
    val id: String,
    @Json(name = "price_cents") val priceCents: Int,
    @Json(name = "merchant_name") val merchantName: String? = null,
    val status: String,
)

data class MerchantOffers(
    @Json(name = "flash_offers") val offers: List<SellerOffer> = emptyList(),
)

data class MerchantOfferConsent(
    val enabled: Boolean = true,
    @Json(name = "command_id") val commandId: String,
    @Json(name = "require_human_approval") val requireHumanApproval: Boolean = true,
)

data class MerchantOffersRequestResult(
    @Json(name = "opportunity_count") val opportunityCount: Int,
)

data class MerchantOfferAcceptance(
    @Json(name = "command_id") val commandId: String,
    @Json(name = "offer_id") val offerId: String,
    val action: String = "accept",
)
