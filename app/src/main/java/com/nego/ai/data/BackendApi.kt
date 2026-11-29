package com.nego.ai.data

import com.nego.ai.data.model.CatalogProduct
import com.nego.ai.data.model.CheckoutResponse
import com.nego.ai.data.model.CreateRoomRequest
import com.nego.ai.data.model.PaymentActionResponse
import com.nego.ai.data.model.RoomEnvelope
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Thin Retrofit mirror of the real, already-deployed ShopSide/Nego backend
 * (services/api/app/main.py in the main repo). Only the endpoints this
 * Android app calls for the negotiate -> approve -> capture -> receipt
 * demo are declared here; everything else (Smart Bundle, Channel3
 * discovery, 3D Move-in Studio, ...) deliberately stays server-side and
 * out of scope for this client.
 */
interface BackendApi {

    /** The real product catalog this backend already serves — verified live, not a guess. */
    @GET("/api/catalog")
    suspend fun getCatalog(): List<CatalogProduct>

    /** Response is {"room": {...}, "invite": "<bare code>"} — verified against a live call. */
    @POST("/api/rooms")
    suspend fun createRoom(@Body body: CreateRoomRequest): RoomEnvelope

    @POST("/api/rooms/{room}/seller-offers/{offerId}/checkout")
    suspend fun startCheckout(
        @Path("room") room: String,
        @Path("offerId") offerId: String,
    ): CheckoutResponse

    @POST("/api/rooms/{room}/payments/{paymentId}/create")
    suspend fun createPayment(
        @Path("room") room: String,
        @Path("paymentId") paymentId: String,
    ): PaymentActionResponse

    @POST("/api/rooms/{room}/payments/{paymentId}/capture")
    suspend fun capturePayment(
        @Path("room") room: String,
        @Path("paymentId") paymentId: String,
    ): PaymentActionResponse

    @POST("/api/rooms/{room}/payments/{paymentId}/status")
    suspend fun paymentStatus(
        @Path("room") room: String,
        @Path("paymentId") paymentId: String,
    ): PaymentActionResponse
}
