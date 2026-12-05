package br.com.capixalma.engine.speech

import br.com.capixalma.core.domain.speech.ConfirmedUtterance
import br.com.capixalma.core.domain.speech.SpeechAvailability
import br.com.capixalma.core.domain.speech.SpeechEngine
import br.com.capixalma.core.domain.speech.SpeechEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.util.Locale

/**
 * Implementação de [SpeechEngine] sobre um [TtsClient].
 *
 * - Usa somente voz pt-BR que **não** requer rede. Vozes de rede enviariam o texto
 *   para fora do aparelho e falhariam sem internet, por isso nunca são escolhidas.
 * - Tenta o motor padrão e, se ele não tiver voz offline, os demais instalados.
 * - Descarta callbacks de instâncias anteriores (geração) e de pedidos já encerrados.
 * - Nunca registra o texto falado; [metrics] recebe só nomes e durações.
 */
public class TtsSpeechEngine internal constructor(
    private val clientFactory: () -> TtsClient,
    private val languageTag: String = DEFAULT_LANGUAGE,
    private val clock: () -> Long = System::nanoTime,
    private val metrics: (name: String, millis: Long) -> Unit = { _, _ -> },
) : SpeechEngine {
    private val lock = Any()
    private val _status = MutableStateFlow<SpeechStatus>(SpeechStatus.Initializing)
    private val _events = MutableSharedFlow<SpeechEvent>(extraBufferCapacity = 64)

    private var client: TtsClient? = null
    private var generation = 0
    private var candidates: ArrayDeque<String?> = ArrayDeque()
    private val tried = mutableListOf<String>()
    private var enginesListed = false
    private var initStartedAt = 0L
    private val pending = LinkedHashMap<String, Long>()

    /** Ajustados a partir das preferências; aplicados no próximo pedido. */
    @Volatile public var rate: Float = 1.0f

    @Volatile public var pitch: Float = 1.0f

    public val status: StateFlow<SpeechStatus> = _status.asStateFlow()
    override val events: Flow<SpeechEvent> = _events.asSharedFlow()

    /** Contagem de callbacks descartados por serem obsoletos (diagnóstico e testes). */
    public var discardedCallbacks: Int = 0
        private set

    /** Inicia (ou reinicia) a descoberta de motor e voz. */
    public fun start(): Unit = synchronized(lock) {
        shutdownLocked()
        tried.clear()
        enginesListed = false
        candidates = ArrayDeque(listOf(null))
        initStartedAt = clock()
        _status.value = SpeechStatus.Initializing
        connectNextLocked()
    }

    override suspend fun availability(languageTag: String): SpeechAvailability {
        val settled = _status.first { it !is SpeechStatus.Initializing }
        return when (settled) {
            is SpeechStatus.Ready -> if (matchesLanguage(languageTag)) SpeechAvailability.Available else SpeechAvailability.NoOfflineVoiceForLanguage
            is SpeechStatus.Unavailable -> settled.reason
            SpeechStatus.Initializing -> SpeechAvailability.Initializing
        }
    }

    override fun speak(utterance: ConfirmedUtterance): Unit = synchronized(lock) {
        val current = client
        if (_status.value !is SpeechStatus.Ready || current == null) {
            _events.tryEmit(SpeechEvent.Failed(utterance.id, REASON_UNAVAILABLE))
            return
        }
        // QUEUE_FLUSH interrompe a fala anterior: encerramos explicitamente os pedidos pendentes.
        cancelPendingLocked()
        pending[utterance.id] = clock()
        _events.tryEmit(SpeechEvent.Queued(utterance.id))
        if (!current.speak(utterance.text, utterance.id, rate, pitch)) {
            pending.remove(utterance.id)
            _events.tryEmit(SpeechEvent.Failed(utterance.id, REASON_REJECTED))
            // O serviço do sistema pode ter caído (ex.: motor encerrado). Reconecta para
            // que o próximo pedido funcione sem o usuário precisar ir aos ajustes.
            metrics("tts_reconnect", 0)
            start()
        }
    }

    override fun stop(): Unit = synchronized(lock) {
        client?.stop()
        cancelPendingLocked()
    }

    public fun shutdown(): Unit = synchronized(lock) {
        shutdownLocked()
        _status.value = SpeechStatus.Unavailable(SpeechAvailability.EngineMissing, tried.toList())
    }

    private fun cancelPendingLocked() {
        pending.keys.forEach { _events.tryEmit(SpeechEvent.Cancelled(it)) }
        pending.clear()
    }

    private fun shutdownLocked() {
        cancelPendingLocked()
        client?.shutdown()
        client = null
        generation++
    }

    private fun connectNextLocked() {
        if (candidates.isEmpty()) {
            val reason = if (tried.isEmpty()) SpeechAvailability.EngineMissing else lastFailure
            _status.value = SpeechStatus.Unavailable(reason, tried.toList())
            metrics("tts_init_unavailable", elapsedMillis(initStartedAt))
            return
        }
        val enginePackage = candidates.removeFirst()
        val newClient = clientFactory()
        val myGeneration = ++generation
        client = newClient
        newClient.initialize(enginePackage, Callbacks(myGeneration))
    }

    private var lastFailure: SpeechAvailability = SpeechAvailability.InitializationFailed

    private fun onInitLocked(success: Boolean) {
        val current = client ?: return
        val engine = current.currentEngine()
        if (engine != null) tried += engine
        if (!enginesListed && success) {
            enginesListed = true
            current.engines().map { it.packageName }.filter { it != engine && it !in candidates }.forEach(candidates::addLast)
        }
        if (!success) {
            lastFailure = SpeechAvailability.InitializationFailed
            current.shutdown()
            client = null
            connectNextLocked()
            return
        }
        val voice = chooseOfflineVoice(current.voices(), languageTag)
        val ready = when {
            voice != null && current.selectVoice(voice.name) -> voice.name
            current.voices().isEmpty() && current.supportsEmbeddedLanguage(languageTag) &&
                current.selectLanguage(languageTag) -> null
            else -> {
                lastFailure = SpeechAvailability.NoOfflineVoiceForLanguage
                current.shutdown()
                client = null
                connectNextLocked()
                return
            }
        }
        val label = current.engines().firstOrNull { it.packageName == engine }?.label ?: engine.orEmpty()
        _status.value = SpeechStatus.Ready(engine.orEmpty(), label, ready)
        metrics("tts_init_ready", elapsedMillis(initStartedAt))
    }

    private fun elapsedMillis(since: Long) = (clock() - since) / 1_000_000

    private fun matchesLanguage(tag: String) = tag.equals(languageTag, ignoreCase = true)

    private inner class Callbacks(private val myGeneration: Int) : TtsCallbacks {
        private fun <T> ifCurrent(utteranceId: String?, block: () -> T) = synchronized(lock) {
            val stale = myGeneration != generation || (utteranceId != null && utteranceId !in pending)
            if (stale) discardedCallbacks++ else block()
        }

        override fun onInit(success: Boolean) {
            ifCurrent(null) { onInitLocked(success) }
        }

        override fun onStart(utteranceId: String) {
            ifCurrent(utteranceId) {
                pending[utteranceId]?.let { metrics("tts_start_latency", elapsedMillis(it)) }
                _events.tryEmit(SpeechEvent.Started(utteranceId))
            }
        }

        override fun onDone(utteranceId: String) {
            ifCurrent(utteranceId) {
                pending.remove(utteranceId)
                _events.tryEmit(SpeechEvent.Completed(utteranceId))
            }
        }

        override fun onStop(utteranceId: String, interrupted: Boolean) {
            ifCurrent(utteranceId) {
                pending.remove(utteranceId)
                _events.tryEmit(SpeechEvent.Cancelled(utteranceId))
            }
        }

        override fun onError(utteranceId: String, code: Int) {
            ifCurrent(utteranceId) {
                pending.remove(utteranceId)
                _events.tryEmit(SpeechEvent.Failed(utteranceId, "engine_error_$code"))
            }
        }
    }

    public companion object {
        public const val DEFAULT_LANGUAGE: String = "pt-BR"
        public const val REASON_UNAVAILABLE: String = "unavailable"
        public const val REASON_REJECTED: String = "speak_rejected"

        /** Melhor voz instalada, sem rede, para o idioma (qualidade alta, latência baixa). */
        internal fun chooseOfflineVoice(voices: List<TtsVoice>, languageTag: String): TtsVoice? {
            val wanted = Locale.forLanguageTag(languageTag)
            val language = iso3Language(wanted.language)
            val country = iso3Country(wanted.country)
            return voices
                .filter { !it.requiresNetwork && it.installed }
                .filter { iso3Language(it.language) == language && iso3Country(it.country) == country }
                .sortedWith(compareByDescending<TtsVoice> { it.quality }.thenBy { it.latency }.thenBy { it.name })
                .firstOrNull()
        }

        private fun iso3Language(code: String): String =
            runCatching { Locale.Builder().setLanguage(code).build().isO3Language }.getOrDefault(code).lowercase()

        private fun iso3Country(code: String): String = when (code.length) {
            3 -> code.uppercase()
            else -> runCatching { Locale.Builder().setRegion(code).build().isO3Country }.getOrDefault(code).uppercase()
        }
    }
}
