package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object SoundEffects {

    suspend fun playPaymentSuccessChime() {
        withContext(Dispatchers.IO) {
            var track: AudioTrack? = null
            try {
                val sampleRate = 22050
                val durationSec = 0.42
                val totalSamples = (sampleRate * durationSec).toInt()
                val buffer = ShortArray(totalSamples)

                val splitSample = (sampleRate * 0.14).toInt()
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    val sampleVal = if (i < splitSample) {
                        val env = exp(-t * 10.0) * (1.0 - exp(-t * 120.0))
                        val f1 = sin(2.0 * PI * 783.99 * t) // G5
                        val f2 = 0.4 * sin(2.0 * PI * 1567.98 * t)
                        (f1 + f2) * env
                    } else {
                        val t2 = (i - splitSample).toDouble() / sampleRate
                        val env = exp(-t2 * 9.0) * (1.0 - exp(-t2 * 120.0))
                        val f1 = sin(2.0 * PI * 1046.50 * t2) // C6
                        val f2 = 0.35 * sin(2.0 * PI * 2093.00 * t2)
                        (f1 + f2) * env
                    }
                    buffer[i] = (sampleVal * 9500.0).toInt().coerceIn(-32767, 32767).toShort()
                }

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(buffer, 0, buffer.size)
                track.play()
                kotlinx.coroutines.delay(460L)
            } catch (_: Exception) {
                // Gracefully ignore audio errors on headless/muted devices
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }
    }
}
