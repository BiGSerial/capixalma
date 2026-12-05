package br.com.capixalma.speech

import br.com.capixalma.core.domain.speech.ConfirmedUtterance
import br.com.capixalma.core.domain.speech.SpeechAvailability
import br.com.capixalma.core.domain.speech.SpeechEngine
import br.com.capixalma.core.domain.speech.SpeechEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Qual motor atendeu (ou atenderá) os pedidos. Visível na interface. */
enum class Route { ANDROID, PIPER }

/**
 * Escolhe o motor por pedido, preservando o contrato [SpeechEngine]:
 * - Piper quando preferido e pronto; caso contrário, Android TTS (contingência explícita).
 * - Se o Piper falhar **antes** de começar a falar, o mesmo pedido (mesmo id) é refeito no
 *   Android TTS. Depois que o áudio começou, a falha é repassada: nunca falamos em dobro.
 * - [stop] interrompe os dois motores.
 * Só ações explícitas chegam aqui: o router recebe [ConfirmedUtterance] e não cria pedidos.
 */
class SpeechRouter(
    private val android: SpeechEngine,
    private val piper: SpeechEngine,
    private val piperReady: () -> Boolean,
    /** Pedido para recarregar o Piper (ex.: modelo liberado por pressão de memória). */
    private val onPiperNotReady: () -> Unit,
    scope: CoroutineScope,
) : SpeechEngine {
    private val _events = MutableSharedFlow<SpeechEvent>(extraBufferCapacity = 64)
    override val events: Flow<SpeechEvent> = _events.asSharedFlow()

    private val _lastRoute = MutableStateFlow(Route.ANDROID)
    val lastRoute: StateFlow<Route> = _lastRoute.asStateFlow()

    @Volatile var preferPiper: Boolean = false

    private val lock = Any()
    private val routed = HashMap<String, Route>()
    private val piperPending = HashMap<String, ConfirmedUtterance>()
    private val piperStarted = HashSet<String>()

    init {
        scope.launch { android.events.collect { _events.emit(it) } }
        scope.launch { piper.events.collect(::onPiperEvent) }
    }

    override suspend fun availability(languageTag: String): SpeechAvailability =
        if (preferPiper && piperReady()) SpeechAvailability.Available else android.availability(languageTag)

    override fun speak(utterance: ConfirmedUtterance) {
        val usePiper = preferPiper && piperReady()
        if (preferPiper && !usePiper) onPiperNotReady()
        synchronized(lock) {
            if (routed.size > MAX_TRACKED) routed.clear()
            routed[utterance.id] = if (usePiper) Route.PIPER else Route.ANDROID
            if (usePiper) piperPending[utterance.id] = utterance
        }
        _lastRoute.value = if (usePiper) Route.PIPER else Route.ANDROID
        if (usePiper) {
            android.stop()
            piper.speak(utterance)
        } else {
            piper.stop()
            android.speak(utterance)
        }
    }

    override fun stop() {
        piper.stop()
        android.stop()
    }

    private suspend fun onPiperEvent(event: SpeechEvent) {
        val fallback: ConfirmedUtterance? = synchronized(lock) {
            when (event) {
                is SpeechEvent.Started -> {
                    piperStarted += event.utteranceId
                    null
                }
                is SpeechEvent.Failed -> {
                    val pending = piperPending.remove(event.utteranceId)
                    val started = piperStarted.remove(event.utteranceId)
                    if (pending != null && !started) pending.also { routed[it.id] = Route.ANDROID } else null
                }
                is SpeechEvent.Completed, is SpeechEvent.Cancelled -> {
                    piperPending.remove(event.utteranceId)
                    piperStarted.remove(event.utteranceId)
                    null
                }
                is SpeechEvent.Queued -> null
            }
        }
        if (fallback != null) {
            // Falha antes do primeiro áudio: o usuário ainda não ouviu nada; usa a contingência.
            _lastRoute.value = Route.ANDROID
            onPiperNotReady()
            android.speak(fallback)
        } else {
            _events.emit(event)
        }
    }

    private companion object {
        const val MAX_TRACKED = 256
    }
}
