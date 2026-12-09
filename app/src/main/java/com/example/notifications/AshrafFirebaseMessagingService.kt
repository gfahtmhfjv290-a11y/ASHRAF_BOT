package com.example.notifications

import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AshrafFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        NotificationHelper.saveTokenLocally(applicationContext, token)
        val uid = Firebase.auth.currentUser?.uid ?: return
        runCatching {
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
                .collection("users")
                .document(uid)
                .update(
                    mapOf(
                        "fcmToken" to token.take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
        }.onFailure { err ->
            Log.w(TAG, "Failed syncing refreshed FCM token", err)
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        val notifType = data["type"] ?: "ANNOUNCEMENT"
        val title = remoteMessage.notification?.title
            ?: data["title"]
            ?: "ASHRAF CHAT"
        val body = remoteMessage.notification?.body
            ?: data["body"]
            ?: "لديك إشعار جديد"

        NotificationHelper.showNotification(
            context = applicationContext,
            notifType = notifType,
            title = title,
            body = body
        )
    }

    private companion object {
        const val TAG = "AshrafFcmService"
    }
}
