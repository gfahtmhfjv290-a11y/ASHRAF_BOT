package com.example.audio

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AlarmPlaybackController {
    private val _isRinging = MutableStateFlow(false)
    val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null

    fun startAlarmRing(context: Context, songUriStr: String?) {
        val appCtx = context.applicationContext
        stopAudioOnly()
        val uriToPlay = songUriStr?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val started = if (uriToPlay != null) {
            runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(appCtx, uriToPlay)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                true
            }.getOrDefault(false)
        } else false

        if (!started) {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            if (alarmUri != null) {
                runCatching {
                    val rt = RingtoneManager.getRingtone(appCtx, alarmUri)
                    fallbackRingtone = rt
                    rt?.play()
                }
            }
        }
        _isRinging.value = true
    }

    fun stopAlarmRing(context: Context) {
        stopAudioOnly()
        _isRinging.value = false
        NotificationHelper.cancelAlarmNotification(context.applicationContext)
    }

    private fun stopAudioOnly() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching {
            fallbackRingtone?.stop()
        }
        fallbackRingtone = null
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            AlarmManagerHelper.ACTION_STOP_ALARM -> {
                AlarmPlaybackController.stopAlarmRing(context)
            }
            AlarmManagerHelper.ACTION_ALARM_TRIGGER -> {
                val songUri = intent.getStringExtra(AlarmManagerHelper.EXTRA_SONG_URI)
                    ?: AlarmManagerHelper.getSavedSongUri(context)
                val songTitle = intent.getStringExtra(AlarmManagerHelper.EXTRA_SONG_TITLE)
                    ?: AlarmManagerHelper.getSavedSongTitle(context)
                AlarmManagerHelper.clearScheduledTriggerOnly(context)
                AlarmPlaybackController.startAlarmRing(context, songUri)
                NotificationHelper.showAlarmNotification(
                    context = context,
                    songTitle = songTitle.ifBlank { "نغمة منبه ديوان الأصدقاء" }
                )
            }
        }
    }
}

object AlarmManagerHelper {
    const val ACTION_ALARM_TRIGGER = "com.ashraf.chat.ACTION_ALARM_TRIGGER"
    const val ACTION_STOP_ALARM = "com.ashraf.chat.ACTION_STOP_ALARM"
    const val EXTRA_SONG_URI = "extra_song_uri"
    const val EXTRA_SONG_TITLE = "extra_song_title"
    const val HOURS_24_MS = 24L * 60L * 60L * 1000L

    private const val PREFS_NAME = "viola_alarm_prefs"
    private const val KEY_TRIGGER_MS = "alarm_trigger_ms"
    private const val KEY_SONG_URI = "alarm_song_uri"
    private const val KEY_SONG_TITLE = "alarm_song_title"
    private const val ALARM_REQUEST_CODE = 24001

    fun scheduleAlarm(
        context: Context,
        delayMillis: Long = HOURS_24_MS,
        songUri: String? = getSavedSongUri(context),
        songTitle: String? = getSavedSongTitle(context)
    ): Long {
        val appCtx = context.applicationContext
        val triggerAtMs = System.currentTimeMillis() + delayMillis
        val finalUri = songUri.orEmpty()
        val finalTitle = songTitle?.takeIf { it.isNotBlank() } ?: "النغمة الافتراضية"

        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_TRIGGER_MS, triggerAtMs)
            .putString(KEY_SONG_URI, finalUri)
            .putString(KEY_SONG_TITLE, finalTitle)
            .apply()

        val pi = triggerPendingIntent(appCtx, finalUri, finalTitle)
        val manager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        manager?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        return triggerAtMs
    }

    fun cancelScheduledAlarm(context: Context) {
        val appCtx = context.applicationContext
        val manager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        manager?.cancel(triggerPendingIntent(appCtx, getSavedSongUri(appCtx), getSavedSongTitle(appCtx)))
        clearScheduledTriggerOnly(appCtx)
        AlarmPlaybackController.stopAlarmRing(appCtx)
    }

    fun clearScheduledTriggerOnly(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_TRIGGER_MS, 0L)
            .apply()
    }

    fun saveSongSelection(context: Context, uri: Uri): String {
        val appCtx = context.applicationContext
        val title = resolveAudioTitle(appCtx, uri)
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SONG_URI, uri.toString())
            .putString(KEY_SONG_TITLE, title)
            .apply()
        return title
    }

    fun getScheduledTriggerMs(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_TRIGGER_MS, 0L)

    fun getSavedSongUri(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SONG_URI, "") ?: ""

    fun getSavedSongTitle(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SONG_TITLE, "النغمة الافتراضية") ?: "النغمة الافتراضية"

    private fun triggerPendingIntent(context: Context, songUri: String, songTitle: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
            putExtra(EXTRA_SONG_URI, songUri)
            putExtra(EXTRA_SONG_TITLE, songTitle)
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun resolveAudioTitle(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "ملف صوتي مخصص" } ?: "ملف صوتي مخصص"
    }
}
