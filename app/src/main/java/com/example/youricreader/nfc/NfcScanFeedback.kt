package com.example.youricreader.nfc

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.Closeable
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Main-thread audio feedback for completed scans; respects silent mode and notification volume. */
internal class NfcScanFeedback @Inject constructor(
    @ApplicationContext context: Context,
) : Closeable {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var toneGenerator: ToneGenerator? = null

    fun playSuccess() {
        play(tone = ToneGenerator.TONE_PROP_BEEP, duration = 35.milliseconds)
    }

    fun playFailure() {
        play(tone = ToneGenerator.TONE_PROP_NACK, duration = 150.milliseconds)
    }

    private fun play(tone: Int, duration: Duration) {
        if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        try {
            val generator = toneGenerator
                ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60).also { toneGenerator = it }
            generator.startTone(tone, duration.inWholeMilliseconds.toInt())
        } catch (_: RuntimeException) {
            // Audio availability must not change a successfully read card balance.
            close()
        }
    }

    override fun close() {
        toneGenerator?.release()
        toneGenerator = null
    }
}
