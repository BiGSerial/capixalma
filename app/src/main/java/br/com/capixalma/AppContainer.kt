package br.com.capixalma

import android.content.Context
import android.util.Log
import br.com.capixalma.attention.AttentionSignal
import br.com.capixalma.attention.ToneAttentionSignal
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.core.data.DataContainer
import br.com.capixalma.core.domain.settings.Synthesizer
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import br.com.capixalma.engine.piper.PiperParams
import br.com.capixalma.engine.piper.PiperSpeechEngine
import br.com.capixalma.engine.piper.PiperStatus
import br.com.capixalma.engine.piper.VoicePackageInstaller
import br.com.capixalma.engine.piper.VoiceStore
import br.com.capixalma.engine.piper.createAudioSink
import br.com.capixalma.engine.prediction.CompositePredictionEngine
import br.com.capixalma.engine.prediction.PersonalModel
import br.com.capixalma.engine.prediction.RulePredictionEngine
import br.com.capixalma.engine.speech.TtsSpeechEngine
import br.com.capixalma.engine.speech.createAndroidSpeechEngine
import br.com.capixalma.speech.SpeechRouter
import br.com.capixalma.speech.VoiceLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/** Composition root (DI manual). Uma instância por processo. */
class AppContainer(context: Context) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val data: DataContainer = DataContainer(context)
    val attention: AttentionSignal = ToneAttentionSignal(context)
    private val issuer = SpeechRequestIssuer()

    /** Motor do sistema: contingência sempre disponível. */
    val androidSpeech: TtsSpeechEngine = createAndroidSpeechEngine(context, ::logMetric).also { it.start() }

    private val piperStore = VoiceStore(File(context.noBackupFilesDir, "piper"), context.cacheDir)
    private val piperWorker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "capixalma-piper").apply { isDaemon = true }
    }
    val piper = PiperSpeechEngine(piperStore, piperWorker, createAudioSink(), metrics = ::logMetric)

    @Volatile private var latestSettings = UserSettings()

    /** Aprendizado pessoal (opt-in): ligado/desligado conforme a preferência do usuário. */
    val personal = PersonalModel(data.learning)
    private val rules = RulePredictionEngine(personal)

    private val predictionWarm = MutableStateFlow(false)

    /** Predição offline com contingência estática se o motor falhar ou demorar (ADR 0008). */
    val prediction = CompositePredictionEngine(
        primary = rules,
        onFailure = { reason -> Log.w("CapixalmaPerf", "prediction_fallback=$reason") },
    )

    val speech = SpeechRouter(
        android = androidSpeech,
        piper = piper,
        piperReady = { piper.isReady },
        onPiperNotReady = ::reloadPiperIfNeeded,
        scope = appScope,
    )

    val voices = VoiceLibrary(
        store = piperStore,
        installer = VoicePackageInstaller(piperStore),
        resolver = context.contentResolver,
        scope = appScope,
        onRemoved = { spec ->
            if (latestSettings.piperVoiceId == spec.id) {
                appScope.launch { data.settings.update { it.copy(piperVoiceId = null) } }
            }
        },
    )

    init {
        appScope.launch {
            data.settings.settings.collect { settings ->
                latestSettings = settings
                applySpeechSettings(settings)
                personal.enabled = settings.learningEnabled
            }
        }
        appScope.launch {
            // Carrega léxico/corpus e o histórico pessoal fora da thread principal.
            val started = System.nanoTime()
            runCatching { rules.warmUp() }.onFailure { Log.w("CapixalmaPerf", "prediction_warmup_failed=${it.javaClass.simpleName}") }
            logMetric("prediction_warmup", (System.nanoTime() - started) / 1_000_000)
            runCatching { personal.load() }
            // Sugestões calculadas pela contingência durante a carga são refeitas pelo motor completo.
            predictionWarm.value = true
        }
    }

    private fun applySpeechSettings(settings: UserSettings) {
        val voiceId = settings.piperVoiceId.takeIf { settings.synthesizer == Synthesizer.PIPER }
        speech.preferPiper = voiceId != null
        piper.speed = settings.speechRate
        // Com Android TTS escolhido, o modelo Piper não fica ocupando memória.
        piper.load(voiceId, settings.piperParams())
    }

    private fun reloadPiperIfNeeded() {
        val status = piper.status.value
        if (status is PiperStatus.Released || status is PiperStatus.Failed) applySpeechSettings(latestSettings)
    }

    /** Sob pressão de memória em segundo plano, libera o modelo; recarrega ao voltar a falar. */
    fun onBackgroundMemoryPressure() {
        if (piper.isReady) piper.release()
    }

    fun newCommunicationViewModel(): CommunicationViewModel = CommunicationViewModel(
        drafts = data.drafts,
        phraseRepository = data.phrases,
        settingsRepository = data.settings,
        speech = speech,
        issuer = issuer,
        attention = attention,
        appScope = appScope,
        metrics = ::logMetric,
        prediction = prediction,
        learner = personal,
        predictionReady = predictionWarm.asStateFlow(),
    )

    companion object {
        /** Somente nomes e durações; nunca texto do usuário. */
        fun logMetric(name: String, millis: Long) {
            Log.i("CapixalmaPerf", "$name=${millis}ms")
        }

        private fun UserSettings.piperParams() = PiperParams(
            noiseScale = piperIntonationVariation,
            noiseScaleW = piperRhythmVariation,
        )
    }
}
