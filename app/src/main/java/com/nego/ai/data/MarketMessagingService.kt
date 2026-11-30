package com.nego.ai.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.nego.ai.MainActivity
import com.nego.ai.R
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

internal object MarketPush {
    private fun prefs(context: Context) = context.getSharedPreferences("seller_push", Context.MODE_PRIVATE)

    private fun tokenRef(context: Context, uid: String) =
        Firebase.firestore.collection("marketPushTokens").document(uid).collection("devices")
            .document(installation(context))

    @Synchronized
    private fun installation(context: Context): String {
        val prefs = prefs(context)
        return prefs.getString("installation", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("installation", it).apply()
        }
    }

    suspend fun register(context: Context, uid: String) {
        val token = FirebaseMessaging.getInstance().token.await()
        saveToken(context, uid, token)
        prefs(context).edit().putString("enabled_uid", uid).apply()
    }

    suspend fun saveToken(context: Context, uid: String, token: String) {
        tokenRef(context, uid).set(mapOf("token" to token)).await()
    }

    suspend fun unregister(context: Context, uid: String) {
        prefs(context).edit().remove("enabled_uid").apply()
        tokenRef(context, uid).delete().await()
    }

    fun isEnabledOnDevice(context: Context, uid: String): Boolean =
        prefs(context).getString("enabled_uid", null) == uid
}

class MarketMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val user = Firebase.auth.currentUser?.takeUnless { it.isAnonymous } ?: return
        if (!MarketPush.isEnabledOnDevice(this, user.uid)) return
        runBlocking {
            withTimeoutOrNull(5_000) {
                runCatching {
                    if (Marketplace.settings(user.uid).notifications) MarketPush.saveToken(this@MarketMessagingService, user.uid, token)
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val user = Firebase.auth.currentUser?.takeUnless { it.isAnonymous } ?: return
        if (message.data["sellerUid"] != user.uid || !MarketPush.isEnabledOnDevice(this, user.uid)) return
        val offerId = message.data["offerId"] ?: return
        val text = when (message.data["kind"]) {
            "confirmed" -> "An offer met your Auto rules and was confirmed."
            "review" -> "A buyer offer is ready for you to review."
            else -> return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel("seller_offers", "Seller offers", NotificationManager.IMPORTANCE_DEFAULT))
        val tap = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_SELLER_INBOX, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        NotificationManagerCompat.from(this).notify(offerId, 1, NotificationCompat.Builder(this, "seller_offers")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nego seller offers")
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build())
    }
}
