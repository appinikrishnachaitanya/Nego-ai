package com.nego.ai.data

import com.nego.ai.data.model.CatalogProduct
import com.nego.ai.data.model.CreateRoomRequest
import com.nego.ai.data.model.ProductSearchRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

internal object ProductCatalog {
    const val LIVE_PRODUCT_PREFIX = "channel3:"
    private val searchLock = Mutex()
    private var roomId: String? = null

    suspend fun search(query: String): List<CatalogProduct> = searchLock.withLock {
        val api = BackendClient.discoveryApi
        suspend fun searchRoom() = roomId ?: api.createRoom(
            CreateRoomRequest(name = "Catalog shopper", title = "Product discovery"),
        ).room.id.also { roomId = it }

        val request = ProductSearchRequest(query)
        val response = try {
            api.searchProducts(searchRoom(), request)
        } catch (error: HttpException) {
            if (error.code() !in setOf(401, 403, 404)) throw error
            roomId = null
            api.searchProducts(searchRoom(), request)
        }
        response.products.mapNotNull { product ->
            if (product.source != "CHANNEL3_LIVE" || !product.id.startsWith(LIVE_PRODUCT_PREFIX) ||
                product.name.isBlank()
            ) return@mapNotNull null
            val offer = product.offers.filter {
                it.currency == "USD" && it.availability == "InStock" &&
                    it.priceCents?.let { cents -> cents in 1..MAX_LIVE_DEAL_CENTS.toLong() } == true
            }.minByOrNull { it.priceCents ?: Long.MAX_VALUE } ?: return@mapNotNull null
            CatalogProduct(
                id = product.id,
                name = product.name,
                price = checkNotNull(offer.priceCents).toInt(),
                currency = offer.currency,
                description = product.description.orEmpty(),
                category = product.category.orEmpty(),
                retailer = offer.retailer,
            )
        }.distinctBy { it.id }
    }
}
