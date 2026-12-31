package com.raul.lockin.a11y.overlay

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Transient focus plus media mute: some apps keep playing after losing focus. */
interface OverlayAudio {
    fun hold()
    fun release()
}

@Singleton
class AndroidOverlayAudio @Inject constructor(@param:ApplicationContext private val context: Context) : OverlayAudio {

    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private var focusRequest: AudioFocusRequest? = null
    private var previousVolume: Int? = null
    private var mutedWithAdjust = false
    private var held = false

    override fun hold() {
        if (held) return
        val manager = audioManager ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { }
            .build()
        val result = manager.requestAudioFocus(request)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED || result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
            focusRequest = request
            held = true
            muteMedia(manager)
        }
    }

    override fun release() {
        if (!held) return
        val manager = audioManager ?: return
        restoreMedia(manager)
        focusRequest?.let(manager::abandonAudioFocusRequest)
        focusRequest = null
        held = false
    }

    private fun muteMedia(manager: AudioManager) {
        val volume = try {
            manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        } catch (expected: SecurityException) {
            reportFailure("OverlayAudio", expected)
            return
        }
        previousVolume = volume
        if (volume == 0) return
        try {
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
        } catch (expected: SecurityException) {
            try {
                manager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                mutedWithAdjust = true
            } catch (expected: SecurityException) {
                reportFailure("OverlayAudio", expected)
                previousVolume = null
            }
        }
    }

    private fun restoreMedia(manager: AudioManager) {
        val volume = previousVolume ?: return
        try {
            if (mutedWithAdjust) {
                manager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
        } catch (expected: SecurityException) {
            reportFailure("OverlayAudio", expected)
            // If the policy changed under us, leaving the stream as-is is safer.
        } finally {
            previousVolume = null
            mutedWithAdjust = false
        }
    }
}
