package com.nego.ai.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import java.util.Date

internal data class SellerRequest(val code: String, val item: String, val openingCents: Int)

internal object SellerRequests {
    private const val MAX_REQUESTS = 30L
    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    suspend fun isApprovedSeller(): Boolean {
        val user = Firebase.auth.currentUser?.takeUnless { it.isAnonymous } ?: return false
        return Firebase.firestore.collection("sellerAccounts").document(user.uid)
            .get(Source.SERVER).await().getBoolean("enabled") == true
    }

    suspend fun list(): List<SellerRequest> {
        val uid = NegoAuth.ensureSignedIn().uid
        val cutoff = Timestamp(Date(System.currentTimeMillis() - DAY_MILLIS + 60_000))
        return Firebase.firestore.collection("sellerRequests")
            .whereEqualTo("open", true)
            .whereGreaterThan("createdAt", cutoff)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(MAX_REQUESTS)
            .get(Source.SERVER).await().documents.mapNotNull { document ->
                if (document.getString("buyerUid") == uid) return@mapNotNull null
                val item = document.getString("item") ?: return@mapNotNull null
                val price = document.getLong("openingCents")?.toInt() ?: return@mapNotNull null
                SellerRequest(document.id, item, price)
            }
    }

    suspend fun offer(request: SellerRequest, priceCents: Int): String {
        require(priceCents in 1..MAX_LIVE_DEAL_CENTS)
        val uid = NegoAuth.ensureSignedIn().uid
        val firestore = Firebase.firestore
        val deal = firestore.collection("liveDeals").document(request.code)
        val entry = firestore.collection("sellerRequests").document(request.code)
        firestore.batch()
            .update(
                deal,
                mapOf(
                    "sellerUid" to uid,
                    "offerCents" to priceCents,
                    "offeredBy" to DealRole.SELLER.name,
                    "revision" to 1,
                ),
            )
            .update(entry, "open", false)
            .commit().await()
        return request.code
    }
}
