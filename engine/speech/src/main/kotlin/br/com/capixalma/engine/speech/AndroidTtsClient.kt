package br.com.capixalma.engine.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

internal class AndroidTtsClient(context: Context) : TtsClient {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var requestedEngine: String? = null

    override fun initialize(enginePackage: String?, callbacks: TtsCallbacks) {
        requestedEngine = enginePackage
        val instance = TextToSpeech(appContext, { status -> callbacks.onInit(status == TextToSpeech.SUCCESS) }, enginePackage)
        instance.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        instance.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) = callbacks.onStart(utteranceId)

                override fun onDone(utteranceId: String) = callbacks.onDone(utteranceId)

                override fun onStop(utteranceId: String, interrupted: Boolean) = callbacks.onStop(utteranceId, interrupted)

                override fun onError(utteranceId: String, errorCode: Int) = callbacks.onError(utteranceId, errorCode)

                @Deprecated("Substituído por onError(String, Int)")
                override fun onError(utteranceId: String) = callbacks.onError(utteranceId, TextToSpeech.ERROR)
            },
        )
        tts = instance
    }

    override fun currentEngine(): String? = requestedEngine ?: tts?.defaultEngine

    override fun engines(): List<TtsEngineInfo> =
        runCatching { tts?.engines.orEmpty().map { TtsEngineInfo(it.name, it.label) } }.getOrDefault(emptyList())

    override fun voices(): List<TtsVoice> = runCatching {
        tts?.voices.orEmpty().map { it.toTtsVoice() }
    }.getOrDefault(emptyList())

    @Suppress("DEPRECATION") // getFeatures(Locale) é a única forma de consultar motores que não listam vozes.
    override fun supportsEmbeddedLanguage(languageTag: String): Boolean {
        val engine = tts ?: return false
        val locale = Locale.forLanguageTag(languageTag)
        val available = engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE
        val features = runCatching { engine.getFeatures(locale) }.getOrNull().orEmpty()
        return available && TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS in features
    }

    override fun selectVoice(name: String): Boolean {
        val engine = tts ?: return false
        val voice = runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull() ?: return false
        return engine.setVoice(voice) == TextToSpeech.SUCCESS
    }

    override fun selectLanguage(languageTag: String): Boolean =
        (tts?.setLanguage(Locale.forLanguageTag(languageTag)) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE

    override fun speak(text: String, utteranceId: String, rate: Float, pitch: Float): Boolean {
        val engine = tts ?: return false
        engine.setSpeechRate(rate)
        engine.setPitch(pitch)
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle.EMPTY, utteranceId) == TextToSpeech.SUCCESS
    }

    override fun stop() {
        tts?.stop()
    }

    override fun shutdown() {
        tts?.shutdown()
        tts = null
    }

    private fun Voice.toTtsVoice() = TtsVoice(
        name = name,
        language = locale.language,
        country = locale.country,
        requiresNetwork = isNetworkConnectionRequired,
        installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty(),
        quality = quality,
        latency = latency,
    )
}

/** Cria o motor de fala do aparelho. Chame [TtsSpeechEngine.start] para iniciar. */
public fun createAndroidSpeechEngine(
    context: Context,
    metrics: (name: String, millis: Long) -> Unit = { _, _ -> },
): TtsSpeechEngine = TtsSpeechEngine(clientFactory = { AndroidTtsClient(context) }, metrics = metrics)
