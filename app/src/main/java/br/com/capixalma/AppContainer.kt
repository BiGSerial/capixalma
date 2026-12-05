package br.com.capixalma

import android.content.Context
import android.util.Log
import br.com.capixalma.attention.AttentionSignal
import br.com.capixalma.attention.ToneAttentionSignal
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.core.data.DataContainer
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import br.com.capixalma.engine.speech.TtsSpeechEngine
import br.com.capixalma.engine.speech.createAndroidSpeechEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Composition root (DI manual). Uma instância por processo. */
class AppContainer(context: Context) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val data: DataContainer = DataContainer(context)
    val speech: TtsSpeechEngine = createAndroidSpeechEngine(context, ::logMetric).also { it.start() }
    val attention: AttentionSignal = ToneAttentionSignal(context)
    private val issuer = SpeechRequestIssuer()

    fun newCommunicationViewModel(): CommunicationViewModel = CommunicationViewModel(
        drafts = data.drafts,
        phraseRepository = data.phrases,
        settingsRepository = data.settings,
        speech = speech,
        issuer = issuer,
        attention = attention,
        appScope = appScope,
        metrics = ::logMetric,
    )

    companion object {
        /** Somente nomes e durações; nunca texto do usuário. */
        fun logMetric(name: String, millis: Long) {
            Log.i("CapixalmaPerf", "$name=${millis}ms")
        }
    }
}
