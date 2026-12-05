package br.com.capixalma.engine.piper

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Saída de áudio em fluxo. Separada para testar o motor sem hardware. */
interface AudioSink {
    fun open(sampleRate: Int)

    /** Bloqueia até o trecho ser aceito pelo buffer. */
    fun write(samples: FloatArray)

    /** Espera o fim da reprodução do que já foi escrito ou até [cancelled] ficar verdadeiro. */
    fun drain(cancelled: () -> Boolean)

    /** Interrompe imediatamente e descarta o que estiver no buffer. */
    fun stop()
}

/** Saída real (AudioTrack em fluxo, PCM float, uso mídia/fala). */
fun createAudioSink(): AudioSink = AudioTrackSink()

internal class AudioTrackSink : AudioSink {
    @Volatile private var track: AudioTrack? = null
    private var written = 0L
    private var rate = 0

    override fun open(sampleRate: Int) {
        if (track == null || rate != sampleRate) {
            track?.release()
            rate = sampleRate
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(sampleRate * 4 / 2) // ~0,5 s
                .build()
                .apply {
                    // Por padrão o fluxo só começa a tocar com o buffer cheio (~0,5 s). Falas
                    // curtas como "Sim" geram menos que isso e ficariam presas em silêncio.
                    setStartThresholdInFrames(sampleRate * START_THRESHOLD_MS / 1000)
                }
        }
        track?.run {
            pause()
            flush()
            play()
        }
        written = 0
    }

    override fun write(samples: FloatArray) {
        val t = track ?: return
        t.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        written += samples.size
    }

    override fun drain(cancelled: () -> Boolean) {
        val t = track ?: return
        var lastHead = -1L
        var stalledMs = 0L
        while (!cancelled() && t.playState == AudioTrack.PLAYSTATE_PLAYING) {
            val head = t.playbackHeadPosition.toLong()
            if (head >= written) break
            // Proteção: se a reprodução não avança, encerra em vez de prender a fala para sempre.
            stalledMs = if (head == lastHead) stalledMs + DRAIN_POLL_MS else 0
            if (stalledMs >= STALL_TIMEOUT_MS) {
                stop()
                break
            }
            lastHead = head
            Thread.sleep(DRAIN_POLL_MS)
        }
    }

    override fun stop() {
        track?.run {
            pause()
            flush()
        }
    }

    fun release() {
        track?.release()
        track = null
    }

    private companion object {
        const val DRAIN_POLL_MS = 20L
        const val STALL_TIMEOUT_MS = 1_000L
        const val START_THRESHOLD_MS = 20
    }
}
