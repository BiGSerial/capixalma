package br.com.capixalma.attention

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Toca um padrão de dois tons sintetizado em memória (sem arquivo de áudio, sem
 * licença de terceiros), em loop até [stop]. Usa o canal de alarme, que costuma
 * soar mesmo com o modo silencioso, para que o cuidador ouça a chamada.
 */
class ToneAttentionSignal(context: Context) : AttentionSignal {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var track: AudioTrack? = null

    @Synchronized
    override fun start() {
        if (track != null) return
        val samples = buildPattern()
        val newTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        newTrack.write(samples, 0, samples.size)
        newTrack.setLoopPoints(0, samples.size, -1)
        newTrack.play()
        track = newTrack
    }

    @Synchronized
    override fun stop() {
        track?.run {
            runCatching { stop() }
            release()
        }
        track = null
    }

    override fun isMuted(): Boolean = audioManager.getStreamVolume(AudioManager.STREAM_ALARM) == 0

    private fun buildPattern(): ShortArray {
        val segments = listOf(880.0 to 0.22, 0.0 to 0.08, 660.0 to 0.32, 0.0 to 0.6)
        val out = ArrayList<Short>()
        for ((frequency, seconds) in segments) {
            val count = (SAMPLE_RATE * seconds).toInt()
            val fade = (SAMPLE_RATE * 0.01).toInt()
            for (i in 0 until count) {
                val envelope = min(1.0, min(i, count - 1 - i).toDouble() / fade)
                val value = if (frequency == 0.0) 0.0 else sin(2 * PI * frequency * i / SAMPLE_RATE) * envelope
                out += (value * AMPLITUDE).toInt().toShort()
            }
        }
        return out.toShortArray()
    }

    private companion object {
        const val SAMPLE_RATE = 22_050
        const val AMPLITUDE = 0.8 * Short.MAX_VALUE
    }
}
