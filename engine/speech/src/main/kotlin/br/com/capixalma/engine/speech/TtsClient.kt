package br.com.capixalma.engine.speech

/** Voz exposta por um motor TTS, sem tipos Android. */
internal data class TtsVoice(
    val name: String,
    /** Código ISO 639 (2 ou 3 letras), como o motor informa. */
    val language: String,
    /** Código ISO 3166 (2 ou 3 letras), como o motor informa. */
    val country: String,
    val requiresNetwork: Boolean,
    val installed: Boolean,
    val quality: Int,
    val latency: Int,
)

internal data class TtsEngineInfo(val packageName: String, val label: String)

internal interface TtsCallbacks {
    fun onInit(success: Boolean)
    fun onStart(utteranceId: String)
    fun onDone(utteranceId: String)
    fun onStop(utteranceId: String, interrupted: Boolean)
    fun onError(utteranceId: String, code: Int)
}

/**
 * Fronteira fina sobre android.speech.tts.TextToSpeech. Toda a lógica de estado
 * fica em [TtsSpeechEngine], testável com um fake.
 */
internal interface TtsClient {
    /** Inicializa de forma assíncrona; null usa o motor padrão do sistema. */
    fun initialize(enginePackage: String?, callbacks: TtsCallbacks)

    /** Pacote do motor efetivamente conectado. */
    fun currentEngine(): String?

    fun engines(): List<TtsEngineInfo>

    fun voices(): List<TtsVoice>

    /** Alternativa para motores que não listam vozes: síntese embarcada para o idioma. */
    fun supportsEmbeddedLanguage(languageTag: String): Boolean

    fun selectVoice(name: String): Boolean

    fun selectLanguage(languageTag: String): Boolean

    fun speak(text: String, utteranceId: String, rate: Float, pitch: Float): Boolean

    fun stop()

    fun shutdown()
}
