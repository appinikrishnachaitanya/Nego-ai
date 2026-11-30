package com.nego.ai.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

internal const val MAX_LIVE_DEAL_CENTS = 10_000_000

internal enum class DealRole { BUYER, SELLER }

internal data class SavedDeal(val code: String, val item: String, val role: DealRole?)

internal object SavedDeals {
    private fun preferences(context: Context, uid: String) =
        context.getSharedPreferences("live_deals_$uid", Context.MODE_PRIVATE)

    fun list(context: Context, uid: String): List<SavedDeal> {
        val prefs = preferences(context, uid)
        return prefs.all.mapNotNull { (code, value) ->
            if (code.length != 32 || value !is String) return@mapNotNull null
            val role = DealRole.entries.firstOrNull { it.name == prefs.getString("$code.role", null) }
            SavedDeal(code, value, role)
        }.sortedBy { it.item.lowercase(Locale.ROOT) }
    }

    fun save(context: Context, uid: String, deal: LiveDeal) {
        val role = deal.roleOf(uid) ?: return
        preferences(context, uid).edit().putString(deal.code, deal.item)
            .putString("${deal.code}.role", role.name).apply()
    }

    fun remove(context: Context, uid: String, code: String) {
        preferences(context, uid).edit().remove(code).remove("$code.role").apply()
    }
}

internal data class LiveDeal(
    val code: String,
    val buyerUid: String,
    val sellerUid: String,
    val item: String,
    val offerCents: Int,
    val offeredBy: DealRole,
    val revision: Int,
    val accepted: Boolean,
    val directRequest: Boolean = false,
) {
    fun roleOf(uid: String): DealRole? = when (uid) {
        buyerUid -> DealRole.BUYER
        sellerUid -> DealRole.SELLER
        else -> null
    }

    fun canRespond(role: DealRole): Boolean = sellerUid.isNotEmpty() && !accepted && offeredBy != role
}

internal fun fitsDealLimit(role: DealRole, amountCents: Int, limitCents: Int): Boolean =
    amountCents in 1..MAX_LIVE_DEAL_CENTS && limitCents in 1..MAX_LIVE_DEAL_CENTS &&
        when (role) {
            DealRole.BUYER -> amountCents <= limitCents
            DealRole.SELLER -> amountCents >= limitCents
        }

internal object LiveDeals {
    private val codePattern = Regex("[0-9a-f]{32}")
    private fun room(code: String) = Firebase.firestore.collection("liveDeals").document(code)

    suspend fun create(item: String, offerCents: Int, directRequest: Boolean = false): String {
        require(item.isNotBlank() && item.length <= 80 && offerCents in 1..MAX_LIVE_DEAL_CENTS)
        val uid = NegoAuth.ensureSignedIn().uid
        val code = UUID.randomUUID().toString().replace("-", "")
        val ref = room(code)
        val opening = mapOf(
            "buyerUid" to uid,
            "sellerUid" to "",
            "item" to item,
            "offerCents" to offerCents,
            "offeredBy" to DealRole.BUYER.name,
            "revision" to 0,
            "accepted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "directRequest" to directRequest,
        )
        val batch = Firebase.firestore.batch().set(ref, opening)
        if (directRequest) {
            batch.set(
                Firebase.firestore.collection("sellerRequests").document(code),
                mapOf(
                    "buyerUid" to uid,
                    "item" to item,
                    "openingCents" to offerCents,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "open" to true,
                ),
            )
        }
        batch.commit().await()
        return code
    }

    suspend fun join(input: String): String {
        val code = input.trim().replace("-", "").lowercase(Locale.ROOT)
        require(codePattern.matches(code)) { "Enter the full invite code." }
        val uid = NegoAuth.ensureSignedIn().uid
        val ref = room(code)
        Firebase.firestore.runTransaction { transaction ->
            val deal = transaction.get(ref).toDeal()
            when {
                deal.buyerUid == uid -> error("You created this deal as the buyer. Open it from Buying.")
                deal.sellerUid == uid -> Unit
                deal.sellerUid.isEmpty() -> transaction.update(ref, "sellerUid", uid)
                else -> error("This deal already has a seller.")
            }
        }.await()
        return code
    }

    suspend fun loadSaved(code: String): LiveDeal = room(code).get().await().toDeal()

    fun observeBuyerDeals(uid: String): Flow<List<LiveDeal>> = callbackFlow {
        val registration = Firebase.firestore.collection("liveDeals")
            .whereEqualTo("buyerUid", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                } else if (snapshot != null) {
                    trySend(snapshot.documents.sortedByDescending { it.getTimestamp("createdAt") }
                        .mapNotNull { document -> runCatching { document.toDeal() }.getOrNull() })
                }
            }
        awaitClose { registration.remove() }
    }

    fun observe(code: String): Flow<LiveDeal> = callbackFlow {
        val registration = room(code).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                close(error)
            } else if (snapshot != null && !snapshot.exists() && !snapshot.metadata.isFromCache) {
                close(IllegalStateException("This deal is no longer available."))
            } else if (snapshot != null && snapshot.exists() && !snapshot.metadata.hasPendingWrites()) {
                try {
                    trySend(snapshot.toDeal())
                } catch (error: IllegalStateException) {
                    close(error)
                }
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun respond(expected: LiveDeal, counterCents: Int?) {
        require(counterCents == null || counterCents in 1..MAX_LIVE_DEAL_CENTS)
        val uid = NegoAuth.ensureSignedIn().uid
        val ref = room(expected.code)
        Firebase.firestore.runTransaction { transaction ->
            val latest = transaction.get(ref).toDeal()
            val role = latest.roleOf(uid) ?: error("This deal belongs to another account.")
            check(latest.revision == expected.revision && latest.canRespond(role)) {
                "The offer has changed. Review the latest offer."
            }
            if (counterCents == null) {
                transaction.update(ref, mapOf("accepted" to true, "revision" to latest.revision + 1))
            } else {
                transaction.update(
                    ref,
                    mapOf(
                        "offerCents" to counterCents,
                        "offeredBy" to role.name,
                        "revision" to latest.revision + 1,
                    ),
                )
            }
        }.await()
    }

    private fun DocumentSnapshot.toDeal(): LiveDeal {
        check(exists()) { "This invite is no longer available." }
        return LiveDeal(
            code = id,
            buyerUid = checkNotNull(getString("buyerUid")),
            sellerUid = checkNotNull(getString("sellerUid")),
            item = checkNotNull(getString("item")),
            offerCents = checkNotNull(getLong("offerCents")).toInt(),
            offeredBy = DealRole.valueOf(checkNotNull(getString("offeredBy"))),
            revision = checkNotNull(getLong("revision")).toInt(),
            accepted = checkNotNull(getBoolean("accepted")),
            directRequest = getBoolean("directRequest") == true,
        )
    }
}
