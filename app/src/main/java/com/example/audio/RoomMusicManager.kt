package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.RoomMusicPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.sin

data class RoomMusicState(
    val title: String = "",
    val isPlaying: Boolean = false,
    val volume: Float = 0.65f,
    val isCustomFile: Boolean = false,
    val activePresetKey: String? = null,
    val localUriString: String = "",
    val errorMessage: String? = null
)

class RoomMusicManager(private val context: Context) {

    private val _state = MutableStateFlow(RoomMusicState())
    val state: StateFlow<RoomMusicState> = _state.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var presetTrack: AudioTrack? = null

    fun resolveAudioDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) {
                                return name.substringBeforeLast('.').ifBlank { name }.take(80)
                            }
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.take(80)
            ?.ifBlank { "مقطع موسيقي مختار" } ?: "مقطع موسيقي مختار"
    }

    fun playPreset(preset: RoomMusicPreset) {
        stopInternal(clearMetadata = false)
        val volume = _state.value.volume
        _state.value = RoomMusicState(
            title = preset.titleAr,
            isPlaying = true,
            volume = volume,
            isCustomFile = false,
            activePresetKey = preset.key,
            localUriString = "",
            errorMessage = null
        )

        runCatching {
            val sampleRate = 22050
            val durationSeconds = 4
            val totalSamples = sampleRate * durationSeconds
            val pcm = ShortArray(totalSamples)
            val f1 = preset.baseFreqHz
            val f2 = f1 * 1.25 // Major third
            val f3 = f1 * 1.5  // Fifth

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                // Smooth envelope so loop boundary has zero click
                val loopPhase = t / durationSeconds
                val pulse = 0.72 + 0.28 * sin(2.0 * PI * loopPhase)
                val wave = (
                    0.50 * sin(2.0 * PI * f1 * t) +
                        0.30 * sin(2.0 * PI * f2 * t) +
                        0.20 * sin(2.0 * PI * f3 * t)
                    ) * pulse
                pcm[i] = (wave * 7500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val bufferBytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.setLoopPoints(0, totalSamples, -1)
            track.setVolume(volume)
            track.play()
            presetTrack = track
        }.onFailure { err ->
            _state.update { it.copy(isPlaying = false, errorMessage = err.message ?: "تعذر تشغيل المقطع") }
        }
    }

    fun playLocalUri(uri: Uri, customTitle: String? = null) {
        stopInternal(clearMetadata = false)
        val displayTitle = customTitle?.takeIf { it.isNotBlank() } ?: resolveAudioDisplayName(uri)
        val volume = _state.value.volume
        _state.value = RoomMusicState(
            title = displayTitle,
            isPlaying = false,
            volume = volume,
            isCustomFile = true,
            activePresetKey = null,
            localUriString = uri.toString(),
            errorMessage = null
        )

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                isLooping = true
                setDataSource(context, uri)
                setOnPreparedListener { player ->
                    player.setVolume(volume, volume)
                    player.start()
                    _state.update { it.copy(isPlaying = true, errorMessage = null) }
                }
                setOnErrorListener { _, _, _ ->
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            errorMessage = "تعذر تشغيل الملف الصوتي المختار، تأكد من صلاحية الملف."
                        )
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "تعذر فتح الملف الصوتي. يرجى اختيار ملف صوتي صالح."
                )
            }
        }
    }

    fun togglePlayPause(): Boolean {
        val current = _state.value
        if (current.title.isBlank()) return false

        if (current.isCustomFile) {
            val mp = mediaPlayer
            if (mp == null) {
                if (current.localUriString.isNotBlank()) {
                    playLocalUri(Uri.parse(current.localUriString), current.title)
                    return true
                }
                return false
            }
            return runCatching {
                if (mp.isPlaying) {
                    mp.pause()
                    _state.update { it.copy(isPlaying = false) }
                    false
                } else {
                    mp.start()
                    _state.update { it.copy(isPlaying = true) }
                    true
                }
            }.getOrDefault(false)
        } else {
            val track = presetTrack
            val preset = RoomMusicPreset.fromKey(current.activePresetKey)
            if (track == null) {
                if (preset != null) {
                    playPreset(preset)
                    return true
                }
                return false
            }
            return runCatching {
                if (current.isPlaying) {
                    track.pause()
                    _state.update { it.copy(isPlaying = false) }
                    false
                } else {
                    track.play()
                    _state.update { it.copy(isPlaying = true) }
                    true
                }
            }.getOrDefault(false)
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        runCatching { mediaPlayer?.setVolume(clamped, clamped) }
        runCatching { presetTrack?.setVolume(clamped) }
    }

    fun stop() {
        stopInternal(clearMetadata = true)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun release() {
        stopInternal(clearMetadata = true)
    }

    private fun stopInternal(clearMetadata: Boolean) {
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        }
        mediaPlayer = null

        runCatching {
            presetTrack?.let {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    it.pause()
                }
                it.flush()
                it.release()
            }
        }
        presetTrack = null

        if (clearMetadata) {
            val vol = _state.value.volume
            _state.value = RoomMusicState(volume = vol)
        }
    }
}
