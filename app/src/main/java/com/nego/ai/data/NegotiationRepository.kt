package com.nego.ai.data

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.nego.ai.ai.Lane
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Real-time shared negotiation state in Firestore, at `negotiations/{roomId}`.
 * This is deliberately public-only: it mirrors what [com.nego.ai.ai.NegoAgents]
 * already treats as safe to share (offer price, decision kind, counter price,
 * the mediator's verdict) — the buyer's limit and the seller's floor are never
 * written here, the same rule that keeps them out of AI prompts.
 *
 * Two phones pointed at the same roomId see each other's agent output live —
 * this is what "use Firestore properly" means for Nego: not just storage, but
 * the actual shared state the negotiation demo runs on.
 */
data class NegotiationDoc(
    val productName: String = "",
    val buyerOfferCents: Int = 0,
    val buyerDecisionKind: String? = null,
    val buyerLane: String? = null,
    val sellerCounterCents: Int? = null,
    val sellerLane: String? = null,
    val mediatorVerdict: String? = null,
    val mediatorLane: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

object NegotiationRepository {

    private fun doc(roomId: String) = Firebase.firestore.collection("negotiations").document(roomId)

    suspend fun pushBuyerDecision(roomId: String, productName: String, offerCents: Int, kind: String, lane: Lane) {
        doc(roomId).set(
            mapOf(
                "productName" to productName,
                "buyerOfferCents" to offerCents,
                "buyerDecisionKind" to kind,
                "buyerLane" to lane.name,
                "updatedAtMs" to System.currentTimeMillis(),
            ),
            com.google.firebase.firestore.SetOptions.merge(),
        ).await()
    }

    suspend fun pushSellerCounter(roomId: String, counterCents: Int, lane: Lane) {
        doc(roomId).set(
            mapOf(
                "sellerCounterCents" to counterCents,
                "sellerLane" to lane.name,
                "updatedAtMs" to System.currentTimeMillis(),
            ),
            com.google.firebase.firestore.SetOptions.merge(),
        ).await()
    }

    suspend fun pushMediatorVerdict(roomId: String, verdict: String, lane: Lane) {
        doc(roomId).set(
            mapOf(
                "mediatorVerdict" to verdict,
                "mediatorLane" to lane.name,
                "updatedAtMs" to System.currentTimeMillis(),
            ),
            com.google.firebase.firestore.SetOptions.merge(),
        ).await()
    }

    /** Live updates for this room — what a second phone watching the same negotiation sees. */
    fun observe(roomId: String): Flow<NegotiationDoc> = callbackFlow {
        val registration = doc(roomId).addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            trySend(
                NegotiationDoc(
                    productName = snapshot.getString("productName").orEmpty(),
                    buyerOfferCents = (snapshot.getLong("buyerOfferCents") ?: 0L).toInt(),
                    buyerDecisionKind = snapshot.getString("buyerDecisionKind"),
                    buyerLane = snapshot.getString("buyerLane"),
                    sellerCounterCents = snapshot.getLong("sellerCounterCents")?.toInt(),
                    sellerLane = snapshot.getString("sellerLane"),
                    mediatorVerdict = snapshot.getString("mediatorVerdict"),
                    mediatorLane = snapshot.getString("mediatorLane"),
                    updatedAtMs = snapshot.getLong("updatedAtMs") ?: 0L,
                ),
            )
        }
        awaitClose { registration.remove() }
    }
}
