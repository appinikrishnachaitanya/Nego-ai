package com.nego.ai.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

internal data class MarketSettings(val name: String = "", val notifications: Boolean = false, val autoAccept: Boolean = false)

internal data class MarketListing(
    val id: String,
    val sellerUid: String,
    val sellerName: String,
    val name: String,
    val priceCents: Int,
    val stock: Int,
    val active: Boolean,
)

internal data class MarketOffer(
    val id: String,
    val listingId: String,
    val name: String,
    val sellerName: String,
    val quantity: Int,
    val unitCents: Int,
    val status: String,
    val paid: Boolean = false,
)

internal object Marketplace {
    private val db get() = Firebase.firestore
    private val listings get() = db.collection("marketListings")
    private val offers get() = db.collection("marketOffers")
    private val settings get() = db.collection("marketSellerSettings")

    suspend fun settings(uid: String): MarketSettings {
        val doc = settings.document(uid).get().await()
        return MarketSettings(
            name = doc.getString("name").orEmpty(),
            notifications = doc.getBoolean("notifications") == true,
            autoAccept = doc.getBoolean("autoAccept") == true,
        )
    }

    suspend fun saveSettings(uid: String, value: MarketSettings) {
        require(value.name.trim().length in 1..80)
        settings.document(uid).set(mapOf(
            "name" to value.name.trim(), "notifications" to value.notifications, "autoAccept" to value.autoAccept,
        )).await()
    }

    private val publishedListings get() = listings.whereEqualTo("active", true)

    suspend fun activeListings(): List<MarketListing> {
        val uid = NegoAuth.ensureSignedIn().uid
        return publishedListings.get().await().documents.toAvailableListings(uid)
    }

    fun activeListingUpdates() = callbackFlow {
        val uid = NegoAuth.ensureSignedIn().uid
        val listener = publishedListings.addSnapshotListener { snapshot, error ->
            if (error != null) close(error)
            else if (snapshot != null) trySend(snapshot.documents.toAvailableListings(uid))
        }
        awaitClose { listener.remove() }
    }

    private fun List<DocumentSnapshot>.toAvailableListings(uid: String) =
        mapNotNull { it.toListing() }.filter { it.stock > 0 && it.sellerUid != uid }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.priceCents }))

    suspend fun sellerListings(uid: String): List<MarketListing> =
        listings.whereEqualTo("sellerUid", uid).get().await().documents.mapNotNull { it.toListing() }
            .sortedBy { it.name.lowercase() }

    suspend fun publish(uid: String, name: String, priceCents: Int, stock: Int, previous: MarketListing?) {
        require(name.trim().length in 1..80 && priceCents in 1..MAX_LIVE_DEAL_CENTS && stock in 0..9999)
        val sellerName = settings(uid).name.trim()
        check(sellerName.isNotEmpty()) { "Set your store name in Seller settings first." }
        val ref = previous?.let { listings.document(it.id) } ?: listings.document()
        val data = mapOf("sellerUid" to uid, "sellerName" to sellerName, "name" to name.trim(),
            "priceCents" to priceCents, "stock" to stock, "active" to (previous?.active ?: true))
        if (previous == null) {
            ref.set(data).await()
        } else {
            db.runTransaction { transaction ->
                check(transaction.get(ref).toListing() == previous) { "Inventory changed. Refresh before editing." }
                transaction.set(ref, data)
            }.await()
        }
    }

    suspend fun setActive(listing: MarketListing, active: Boolean) {
        listings.document(listing.id).update("active", active).await()
    }

    suspend fun submit(listing: MarketListing, quantity: Int, unitCents: Int) {
        require(quantity in 1..minOf(99, listing.stock) && unitCents in 1..MAX_LIVE_DEAL_CENTS)
        val buyer = NegoAuth.ensureSignedIn().uid
        offers.add(mapOf(
            "listingId" to listing.id, "buyerUid" to buyer, "sellerUid" to listing.sellerUid,
            "sellerName" to listing.sellerName, "name" to listing.name, "quantity" to quantity,
            "unitCents" to unitCents, "status" to "pending", "createdAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    suspend fun offers(uid: String, forSeller: Boolean): List<MarketOffer> {
        val field = if (forSeller) "sellerUid" else "buyerUid"
        return offers.whereEqualTo(field, uid).get().await().documents
            .sortedByDescending { it.getTimestamp("createdAt") }
            .mapNotNull { it.toOffer() }
    }

    suspend fun buyerOrder(offerId: String): MarketOffer? {
        val buyerUid = Firebase.auth.currentUser?.uid ?: return null
        val document = offers.document(offerId).get(Source.SERVER).await()
        if (!document.exists() || document.getString("buyerUid") != buyerUid ||
            Firebase.auth.currentUser?.uid != buyerUid) return null
        return document.toOffer()?.takeIf { it.status == "accepted" }
    }

    suspend fun paidBuyerOrders(uid: String): List<MarketOffer> =
        offers.whereEqualTo("buyerUid", uid).whereEqualTo("paymentStatus", "paid")
            .get().await().documents
            .sortedByDescending { it.getTimestamp("createdAt") }
            .mapNotNull { it.toOffer()?.takeIf { offer -> offer.status == "accepted" } }

    suspend fun respond(offer: MarketOffer, accept: Boolean) {
        val ref = offers.document(offer.id)
        if (!accept) {
            ref.update("status", "declined").await()
            return
        }
        val listing = listings.document(offer.listingId)
        db.runTransaction { transaction ->
            val latestOffer = transaction.get(ref)
            if (latestOffer.getString("status") == "accepted") return@runTransaction
            check(latestOffer.getString("status") == "pending") { "This offer is already closed." }
            val current = transaction.get(listing).toListing()
            check(current != null && current.active && current.name == offer.name && current.stock >= offer.quantity) {
                "This listing has changed or has insufficient stock."
            }
            transaction.update(listing, mapOf("stock" to current.stock - offer.quantity, "lastReservationId" to offer.id))
            transaction.update(ref, "status", "accepted")
        }.await()
    }

    private fun DocumentSnapshot.toListing(): MarketListing? {
        if (!exists()) return null
        return MarketListing(id, getString("sellerUid").orEmpty(), getString("sellerName").orEmpty(),
            getString("name").orEmpty(), getLong("priceCents")?.toInt() ?: return null,
            getLong("stock")?.toInt() ?: return null, getBoolean("active") == true)
    }

    private fun DocumentSnapshot.toOffer(): MarketOffer? {
        return MarketOffer(
            id = id,
            listingId = getString("listingId") ?: return null,
            name = getString("name").orEmpty(),
            sellerName = getString("sellerName").orEmpty(),
            quantity = getLong("quantity")?.toInt() ?: return null,
            unitCents = getLong("unitCents")?.toInt() ?: return null,
            status = getString("status").orEmpty(),
            paid = getString("paymentStatus") == "paid",
        )
    }
}
