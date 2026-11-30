package com.nego.ai.data

import com.nego.ai.data.model.ProductSearchRequest
import com.nego.ai.data.model.ProductSearchResponse
import com.nego.ai.data.model.CheckoutResponse
import com.nego.ai.data.model.CreateRoomRequest
import com.nego.ai.data.model.MerchantCheckout
import com.nego.ai.data.model.MerchantOfferAcceptance
import com.nego.ai.data.model.MerchantOfferConsent
import com.nego.ai.data.model.MerchantOffers
import com.nego.ai.data.model.MerchantOffersRequestResult
import com.nego.ai.data.model.PaymentActionResponse
import com.nego.ai.data.model.RoomEnvelope
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Thin Retrofit mirror of the real, already-deployed ShopSide/Nego backend
 * (services/api/app/main.py in the main repo). Only the endpoints this
 * Android app calls for quote review, approval, capture and receipts
 * are declared here; everything else (Smart Bundle, Channel3
 * discovery, 3D Move-in Studio, ...) deliberately stays server-side and
 * out of scope for this client.
 */
interface BackendApi {

    @POST("/api/rooms/{room}/discovery")
    suspend fun searchProducts(
        @Path("room") room: String,
        @Body body: ProductSearchRequest,
    ): ProductSearchResponse

    /** Response is {"room": {...}, "invite": "<bare code>"} — verified against a live call. */
    @POST("/api/rooms")
    suspend fun createRoom(@Body body: CreateRoomRequest): RoomEnvelope

    @GET("/api/rooms/{room}")
    suspend fun merchantOffers(@Path("room") room: String): MerchantOffers

    @POST("/api/rooms/{room}/seller-offers/consent")
    suspend fun enableMerchantOffers(
        @Path("room") room: String,
        @Body body: MerchantOfferConsent,
    ): MerchantOffers

    @POST("/api/rooms/{room}/seller-offers/request")
    suspend fun requestMerchantOffers(@Path("room") room: String): MerchantOffersRequestResult

    @POST("/api/rooms/{room}/seller-offers/action")
    suspend fun acceptMerchantOffer(
        @Path("room") room: String,
        @Body body: MerchantOfferAcceptance,
    ): MerchantOffers

    @POST("/api/rooms/{room}/seller-offers/{offerId}/checkout")
    suspend fun startCheckout(
        @Path("room") room: String,
        @Path("offerId") offerId: String,
    ): CheckoutResponse

    @GET("/api/rooms/{room}/checkout")
    suspend fun currentCheckout(@Path("room") room: String): Response<MerchantCheckout>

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
