package com.nego.ai.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await

/**
 * Anonymous Firebase Auth identity for this device — enough to scope
 * Firestore security rules per-user without asking anyone to create an
 * account, which matters for a two-person negotiation demo judges run cold.
 */
object NegoAuth {
    suspend fun ensureSignedIn(): FirebaseUser {
        val existing = Firebase.auth.currentUser
        if (existing != null) return existing
        return Firebase.auth.signInAnonymously().await().user!!
    }
}
