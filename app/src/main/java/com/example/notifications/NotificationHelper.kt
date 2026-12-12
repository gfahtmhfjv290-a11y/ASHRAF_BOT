package com.example.notifications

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
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.AlarmManagerHelper
import com.example.audio.AlarmReceiver
import com.example.model.UserAccount

object NotificationHelper {
    const val CHANNEL_MESSAGES = "ashraf_messages"
    const val CHANNEL_GIFTS = "ashraf_gifts"
    const val CHANNEL_REWARDS = "ashraf_rewards"
    const val CHANNEL_SUPPORT = "ashraf_support"
    const val CHANNEL_ANNOUNCEMENTS = "ashraf_announcements"
    const val CHANNEL_ALARM = "viola_alarm_channel"

    const val ALARM_NOTIFICATION_ID = 77240

    private const val PREFS_NAME = "ashraf_notif_prefs"
    private const val KEY_MESSAGES = "notify_messages"
    private const val KEY_GIFTS = "notify_gifts"
    private const val KEY_REWARDS = "notify_rewards"
    private const val KEY_SUPPORT = "notify_support"
    private const val KEY_ANNOUNCEMENTS = "notify_announcements"
    private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
    private const val KEY_FCM_TOKEN = "fcm_token"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        // Default vibration OFF across notification channels to respect user's silent vibration setting
        val channels = listOf(
            NotificationChannel(
                CHANNEL_MESSAGES,
                "رسائل الغرف الفورية",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "إشعارات الرسائل الجديدة داخل غرف ديوان الأصدقاء"
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_GIFTS,
                "الهدايا الفاخرة",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "إشعارات تلقي الهدايا في الغرف"
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_REWARDS,
                "المكافآت اليومية",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "إشعارات استلام مكافأة النقاط والجواهر اليومية"
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_SUPPORT,
                "الدعم الفني",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "ردود فريق الدعم والإدارة"
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_ANNOUNCEMENTS,
                "الإعلانات الرسمية",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "إعلانات تطبيق ديوان الأصدقاء الرسمية"
                enableVibration(false)
            },
            NotificationChannel(
                CHANNEL_ALARM,
                "منبه الـ 24 ساعة",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تنبيه انتهاء مؤقت 24 ساعة مع خيار إيقاف الأغنية"
                enableVibration(false)
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun savePreferences(context: Context, account: UserAccount) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MESSAGES, account.notifyMessages)
            .putBoolean(KEY_GIFTS, account.notifyGifts)
            .putBoolean(KEY_REWARDS, account.notifyRewards)
            .putBoolean(KEY_SUPPORT, account.notifySupport)
            .putBoolean(KEY_ANNOUNCEMENTS, account.notifyAnnouncements)
            .putBoolean(KEY_VIBRATION_ENABLED, account.vibrationEnabled)
            .apply()
    }

    fun saveTokenLocally(context: Context, token: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FCM_TOKEN, token)
            .apply()
    }

    fun isCategoryEnabled(context: Context, notifType: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return when (notifType.uppercase()) {
            "MESSAGE" -> prefs.getBoolean(KEY_MESSAGES, true)
            "GIFT" -> prefs.getBoolean(KEY_GIFTS, true)
            "REWARD" -> prefs.getBoolean(KEY_REWARDS, true)
            "SUPPORT" -> prefs.getBoolean(KEY_SUPPORT, true)
            "ANNOUNCEMENT" -> prefs.getBoolean(KEY_ANNOUNCEMENTS, true)
            else -> true
        }
    }

    fun channelForType(notifType: String): String = when (notifType.uppercase()) {
        "MESSAGE" -> CHANNEL_MESSAGES
        "GIFT" -> CHANNEL_GIFTS
        "REWARD" -> CHANNEL_REWARDS
        "SUPPORT" -> CHANNEL_SUPPORT
        "ALARM" -> CHANNEL_ALARM
        else -> CHANNEL_ANNOUNCEMENTS
    }

    fun showNotification(
        context: Context,
        notifType: String,
        title: String,
        body: String,
        notificationId: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
        vibrate: Boolean = false
    ) {
        if (!isCategoryEnabled(context, notifType)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notif_type", notifType)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = channelForType(notifType)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_ashraf_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(0xFF0284C7.toInt())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)

        if (!vibrate) {
            builder.setSilent(true)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun showAlarmNotification(
        context: Context,
        songTitle: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notif_type", "ALARM")
        }
        val openPending = PendingIntent.getActivity(
            context,
            ALARM_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmManagerHelper.ACTION_STOP_ALARM
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            ALARM_NOTIFICATION_ID + 1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_ashraf_logo)
            .setContentTitle("⏰ انتهى مؤقت الـ 24 ساعة — ديوان الأصدقاء")
            .setContentText("تعمل الآن: $songTitle")
            .setColor(0xFF0284C7.toInt())
            .setOngoing(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "إيقاف الأغنية", stopPending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(ALARM_NOTIFICATION_ID, notification)
        }
    }

    fun cancelAlarmNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(ALARM_NOTIFICATION_ID)
        }
    }
}
