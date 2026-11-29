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

/**
 * A real product from the already-deployed backend's catalog
 * (`GET /api/catalog`) — verified live: id/name/price/currency/description/
 * category are always present; everything else the backend returns is
 * ignored here on purpose (Moshi skips unknown fields).
 */
data class CatalogProduct(
    val id: String,
    val name: String,
    val price: Int,
    val currency: String,
    val description: String,
    val category: String,
)

data class SellerOffer(
    val id: String,
    @Json(name = "price_cents") val priceCents: Int,
    @Json(name = "reference_price_cents") val referencePriceCents: Int,
    @Json(name = "merchant_name") val merchantName: String,
    val status: String,
)
