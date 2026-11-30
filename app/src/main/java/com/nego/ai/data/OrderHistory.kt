package com.nego.ai.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

data class OrderRecord(
    val id: String = "",
    val productName: String = "",
    val paymentId: String = "",
    val captureId: String? = null,
    val savedCents: Int = 0,
    val timestampMs: Long = 0L,
) {
    val paymentLabel: String get() = when {
        !captureId.isNullOrBlank() -> "PayPal capture recorded."
        else -> "Capture status unavailable."
    }
}

/**
 * Purchase history, scoped to this signed-in identity (anonymous or Google)
 * via [NegoAuth] — a guest's history stays with that anonymous identity
 * unless they later sign in with Google, same tradeoff every "continue as
 * guest" app makes.
 */
object OrderHistory {
    private fun collection() = Firebase.firestore.collection("orders")

    suspend fun recordOrder(productName: String, paymentId: String, captureId: String?, savedCents: Int) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        collection().add(
            mapOf(
                "buyerUid" to uid,
                "productName" to productName,
                "paymentId" to paymentId,
                "captureId" to captureId,
                "savedCents" to savedCents,
                "timestampMs" to System.currentTimeMillis(),
            ),
        ).await()
    }

    suspend fun fetchOrders(): List<OrderRecord> {
        val uid = Firebase.auth.currentUser?.uid ?: return emptyList()
        val snapshot = collection()
            .whereEqualTo("buyerUid", uid)
            .orderBy("timestampMs", Query.Direction.DESCENDING)
            .get()
            .await()
        return snapshot.documents.map { doc ->
            OrderRecord(
                id = doc.id,
                productName = doc.getString("productName").orEmpty(),
                paymentId = doc.getString("paymentId").orEmpty(),
                captureId = doc.getString("captureId"),
                savedCents = doc.getLong("savedCents")?.toInt() ?: 0,
                timestampMs = doc.getLong("timestampMs") ?: 0L,
            )
        }.filterNot { it.paymentId.startsWith("CART-PAY-") || it.paymentId.startsWith("SIM-PAY-") }
            .distinctBy { it.paymentId.ifBlank { it.id } }
    }
}
