package com.nego.ai.data

import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

internal data class DealOption(val priceCents: Int, val terms: String)

internal data class DealMatch(
    val options: List<DealOption>,
    val result: Int,
    val buyerVoted: Boolean,
    val sellerVoted: Boolean,
    val buyerConfirmed: Boolean,
    val sellerConfirmed: Boolean,
) {
    val pending get() = result == -2
    val closed get() = result == -3 || result == -1
    val agreed get() = buyerConfirmed && sellerConfirmed
    val matchedOption get() = options.getOrNull(result)
    fun voted(role: DealRole) = if (role == DealRole.BUYER) buyerVoted else sellerVoted
    fun confirmed(role: DealRole) = if (role == DealRole.BUYER) buyerConfirmed else sellerConfirmed
}

internal object DealMatches {
    private fun deal(code: String) = Firebase.firestore.collection("liveDeals").document(code)
    private fun round(code: String) = deal(code).collection("dealMatch").document("round")
    private fun vote(code: String, role: DealRole) = deal(code).collection("matchVotes").document(role.name)

    fun observe(code: String): Flow<DealMatch?> = callbackFlow {
        val registration = round(code).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            when {
                error != null -> close(error)
                snapshot != null && !snapshot.metadata.hasPendingWrites() &&
                    (snapshot.exists() || !snapshot.metadata.isFromCache) -> {
                    runCatching { if (snapshot.exists()) snapshot.toMatch() else null }
                        .onSuccess { trySend(it) }
                        .onFailure { close(it) }
                }
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun publish(deal: LiveDeal, first: DealOption, second: DealOption) {
        require(first.terms != second.terms)
        round(deal.code).set(
            mapOf(
                "revision" to deal.revision,
                "first" to mapOf("priceCents" to first.priceCents, "terms" to first.terms),
                "second" to mapOf("priceCents" to second.priceCents, "terms" to second.terms),
                "result" to -2,
                "buyerVoted" to false,
                "sellerVoted" to false,
                "buyerConfirmed" to false,
                "sellerConfirmed" to false,
            ),
        ).await()
    }

    suspend fun submit(code: String, role: DealRole, selected: Set<Int>) {
        require(selected.all { it in 0..1 })
        val field = if (role == DealRole.BUYER) "buyerVoted" else "sellerVoted"
        Firebase.firestore.batch()
            .set(vote(code, role), mapOf("options" to selected.sorted()))
            .update(round(code), field, true)
            .commit().await()
    }

    suspend fun resolve(code: String, role: DealRole) {
        val ownVote = vote(code, role).get().await().get("options") as? List<*>
        val candidates = listOf(0, 1).filter { ownVote.orEmpty().contains(it.toLong()) } + -1
        val ref = round(code)
        for (candidate in candidates) {
            try {
                // The rules compare both immutable votes. Each client only reads its own vote.
                Firebase.firestore.runTransaction { transaction ->
                    val state = transaction.get(ref).toMatch()
                    if (state.pending && state.buyerVoted && state.sellerVoted) {
                        transaction.update(ref, "result", candidate)
                    }
                }.await()
                return
            } catch (error: FirebaseFirestoreException) {
                if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw error
            }
        }
        error("Couldn’t reveal the result. Reconnect and try again.")
    }

    suspend fun confirm(code: String, role: DealRole) {
        val field = if (role == DealRole.BUYER) "buyerConfirmed" else "sellerConfirmed"
        round(code).update(field, true).await()
    }

    suspend fun close(code: String) {
        round(code).update("result", -3).await()
    }

    private fun DocumentSnapshot.toMatch() = DealMatch(
        options = listOf("first", "second").map { name ->
            DealOption(
                priceCents = checkNotNull(getLong("$name.priceCents")).toInt(),
                terms = checkNotNull(getString("$name.terms")),
            )
        },
        result = checkNotNull(getLong("result")).toInt(),
        buyerVoted = checkNotNull(getBoolean("buyerVoted")),
        sellerVoted = checkNotNull(getBoolean("sellerVoted")),
        buyerConfirmed = checkNotNull(getBoolean("buyerConfirmed")),
        sellerConfirmed = checkNotNull(getBoolean("sellerConfirmed")),
    )
}
