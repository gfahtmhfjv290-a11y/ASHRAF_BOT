package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.model.UserAccount
import com.google.firebase.messaging.FirebaseMessaging

object FcmTopicManager {
    private const val TAG = "FcmTopicManager"

    const val TOPIC_MESSAGES = "ashraf_messages"
    const val TOPIC_GIFTS = "ashraf_gifts"
    const val TOPIC_REWARDS = "ashraf_rewards"
    const val TOPIC_SUPPORT = "ashraf_support"
    const val TOPIC_ANNOUNCEMENTS = "ashraf_announcements"

    fun syncPreferencesAndToken(
        context: Context,
        account: UserAccount,
        onTokenReceived: (String) -> Unit
    ) {
        NotificationHelper.ensureChannels(context)
        NotificationHelper.savePreferences(context, account)

        runCatching {
            val messaging = FirebaseMessaging.getInstance()
            messaging.token
                .addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        NotificationHelper.saveTokenLocally(context, token)
                        onTokenReceived(token)
                    }
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "FCM token retrieval skipped/failed", err)
                }

            syncTopic(messaging, TOPIC_MESSAGES, account.notifyMessages)
            syncTopic(messaging, TOPIC_GIFTS, account.notifyGifts)
            syncTopic(messaging, TOPIC_REWARDS, account.notifyRewards)
            syncTopic(messaging, TOPIC_SUPPORT, account.notifySupport)
            syncTopic(messaging, TOPIC_ANNOUNCEMENTS, account.notifyAnnouncements)
        }.onFailure { err ->
            Log.w(TAG, "FirebaseMessaging unavailable", err)
        }
    }

    fun syncRoomTopic(roomId: String, subscribe: Boolean) {
        val cleanId = roomId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        if (cleanId.isBlank()) return
        runCatching {
            val topic = "room_$cleanId"
            val messaging = FirebaseMessaging.getInstance()
            if (subscribe) {
                messaging.subscribeToTopic(topic)
            } else {
                messaging.unsubscribeFromTopic(topic)
            }
        }
    }

    private fun syncTopic(messaging: FirebaseMessaging, topic: String, enabled: Boolean) {
        if (enabled) {
            messaging.subscribeToTopic(topic)
        } else {
            messaging.unsubscribeFromTopic(topic)
        }
    }
}
