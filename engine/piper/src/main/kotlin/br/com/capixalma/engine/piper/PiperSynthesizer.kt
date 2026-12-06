package br.com.capixalma.engine.piper

import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig

/**
 * Parâmetros reais do modelo VITS/Piper. Não há controle de emoção nem SSML:
 * [noiseScale] varia a entonação (variabilidade do áudio) e [noiseScaleW] a
 * duração dos fonemas (ritmo). Ambos são fixados ao carregar o modelo.
 */
data class PiperParams(
    val noiseScale: Float = DEFAULT_NOISE_SCALE,
    val noiseScaleW: Float = DEFAULT_NOISE_SCALE_W,
    val numThreads: Int = DEFAULT_THREADS,
) {
    companion object {
        /** Valores do arquivo .onnx.json das vozes (inference.noise_scale / noise_w). */
        const val DEFAULT_NOISE_SCALE = 0.667f
        const val DEFAULT_NOISE_SCALE_W = 0.8f
        const val DEFAULT_THREADS = 2
        val NOISE_RANGE = 0.0f..1.0f
    }
}

/** Sintetizador carregado. [generate] chama [onChunk] com áudio PCM float; retornar false interrompe. */
interface PiperSynthesizer {
    val sampleRate: Int

    fun generate(text: String, speed: Float, onChunk: (FloatArray) -> Boolean)

    fun release()
}

/** Cria o sintetizador real (sherpa-onnx). Lança erro se o runtime nativo não existir na ABI. */
fun createPiperSynthesizer(voice: InstalledVoice, params: PiperParams): PiperSynthesizer = SherpaPiperSynthesizer(voice, params)

internal class SherpaPiperSynthesizer(voice: InstalledVoice, params: PiperParams) : PiperSynthesizer {
    private val tts = OfflineTts(
        config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = voice.model.absolutePath,
                    tokens = voice.tokens.absolutePath,
                    dataDir = voice.espeakDataDir.absolutePath,
                    noiseScale = params.noiseScale,
                    noiseScaleW = params.noiseScaleW,
                    lengthScale = 1.0f,
                ),
                numThreads = params.numThreads,
                debug = false,
                provider = "cpu",
            ),
            maxNumSentences = 1,
        ),
    )

    override val sampleRate: Int = tts.sampleRate()

    override fun generate(text: String, speed: Float, onChunk: (FloatArray) -> Boolean) {
        tts.generateWithCallback(text = text, sid = 0, speed = speed, callback = ChunkCallback(onChunk))
    }

    override fun release() = tts.release()
}

/**
 * O JNI do sherpa-onnx chama `invoke([F)Ljava/lang/Integer;` por nome. Lambdas compiladas
 * por invokedynamic só expõem `invoke(Object)`, e o processo aborta. Esta classe explícita
 * gera o método com a assinatura exata (e é mantida pelo R8 em consumer-rules.pro).
 */
internal class ChunkCallback(private val onChunk: (FloatArray) -> Boolean) : (FloatArray) -> Int {
    override fun invoke(samples: FloatArray): Int = if (onChunk(samples)) 1 else 0
}
