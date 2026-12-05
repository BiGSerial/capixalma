package br.com.capixalma.engine.piper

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
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicReference

sealed interface PiperStatus {
    data object NoVoice : PiperStatus

    data class Loading(val voiceId: String) : PiperStatus

    data class Ready(val voiceId: String, val loadMillis: Long) : PiperStatus

    data class Failed(val voiceId: String, val reason: String) : PiperStatus

    /** Modelo liberado (pressão de memória); recarrega no próximo [PiperSpeechEngine.load]. */
    data class Released(val voiceId: String) : PiperStatus
}

/**
 * [SpeechEngine] com Piper (VITS) via sherpa-onnx, 100% local.
 *
 * - Um único thread executa carga e síntese, em ordem.
 * - A síntese entrega áudio por trechos; o primeiro trecho reproduzido emite [SpeechEvent.Started].
 * - [stop] e uma nova fala cancelam a atual: a geração é interrompida no próximo trecho e o
 *   áudio pendente é descartado. Pedidos cancelados terminam com [SpeechEvent.Cancelled].
 * - Nunca registra o texto; [metrics] recebe só nomes e milissegundos.
 */
class PiperSpeechEngine(
    private val store: VoiceStore,
    private val worker: Executor,
    private val sink: AudioSink,
    private val synthesizerFactory: (InstalledVoice, PiperParams) -> PiperSynthesizer = ::SherpaPiperSynthesizer,
    private val clock: () -> Long = System::nanoTime,
    private val metrics: (name: String, millis: Long) -> Unit = { _, _ -> },
) : SpeechEngine {
    private val _status = MutableStateFlow<PiperStatus>(PiperStatus.NoVoice)
    private val _events = MutableSharedFlow<SpeechEvent>(extraBufferCapacity = 64)
    private val current = AtomicReference<Job?>(null)

    // Acessados somente no thread do worker.
    private var synthesizer: PiperSynthesizer? = null
    private var loadedKey: Pair<String, PiperParams>? = null

    @Volatile var speed: Float = 1.0f

    val status: StateFlow<PiperStatus> = _status.asStateFlow()
    override val events: Flow<SpeechEvent> = _events.asSharedFlow()

    private class Job(val id: String) {
        @Volatile var cancelled = false
    }

    /** Carrega (ou troca) a voz em segundo plano. Sem voz instalada, fica [PiperStatus.NoVoice]. */
    fun load(voiceId: String?, params: PiperParams) {
        if (voiceId == null) {
            worker.execute { releaseOnWorker() }
            _status.value = PiperStatus.NoVoice
            return
        }
        _status.value = PiperStatus.Loading(voiceId)
        worker.execute {
            val key = voiceId to params
            if (loadedKey == key && synthesizer != null) {
                _status.value = (_status.value as? PiperStatus.Ready) ?: PiperStatus.Ready(voiceId, 0)
                return@execute
            }
            releaseOnWorker()
            val spec = VoiceCatalog.find(voiceId)
            val voice = spec?.let(store::installed)
            if (voice == null) {
                _status.value = PiperStatus.Failed(voiceId, REASON_NOT_INSTALLED)
                return@execute
            }
            val started = clock()
            try {
                synthesizer = synthesizerFactory(voice, params)
                loadedKey = key
                val millis = (clock() - started) / 1_000_000
                metrics("piper_load", millis)
                _status.value = PiperStatus.Ready(voiceId, millis)
            } catch (e: Throwable) {
                // UnsatisfiedLinkError (ABI sem runtime), modelo inválido ou falta de memória.
                synthesizer = null
                loadedKey = null
                _status.value = PiperStatus.Failed(voiceId, e.javaClass.simpleName)
            }
        }
    }

    /** Libera o modelo da memória (ex.: onTrimMemory). A próxima [load] recarrega. */
    fun release() {
        current.getAndSet(null)?.cancelled = true
        val voiceId = (status.value as? PiperStatus.Ready)?.voiceId
        worker.execute {
            sink.stop()
            releaseOnWorker()
            if (voiceId != null) _status.value = PiperStatus.Released(voiceId)
        }
    }

    override suspend fun availability(languageTag: String): SpeechAvailability {
        val settled = _status.first { it !is PiperStatus.Loading }
        return when (settled) {
            is PiperStatus.Ready -> if (languageTag.equals(LANGUAGE, ignoreCase = true)) SpeechAvailability.Available else SpeechAvailability.NoOfflineVoiceForLanguage
            PiperStatus.NoVoice, is PiperStatus.Released -> SpeechAvailability.NoOfflineVoiceForLanguage
            is PiperStatus.Failed -> SpeechAvailability.InitializationFailed
            is PiperStatus.Loading -> SpeechAvailability.Initializing
        }
    }

    val isReady: Boolean get() = _status.value is PiperStatus.Ready

    override fun speak(utterance: ConfirmedUtterance) {
        val job = Job(utterance.id)
        current.getAndSet(job)?.let { previous ->
            previous.cancelled = true
        }
        _events.tryEmit(SpeechEvent.Queued(job.id))
        val queuedAt = clock()
        val requestedSpeed = speed
        worker.execute { runJob(job, utterance.text, requestedSpeed, queuedAt) }
    }

    override fun stop() {
        current.getAndSet(null)?.cancelled = true
        // Interrompe o áudio já, sem esperar o worker.
        sink.stop()
    }

    private fun runJob(job: Job, text: String, speed: Float, queuedAt: Long) {
        if (job.cancelled) {
            _events.tryEmit(SpeechEvent.Cancelled(job.id))
            return
        }
        val synth = synthesizer
        if (synth == null) {
            current.compareAndSet(job, null)
            _events.tryEmit(SpeechEvent.Failed(job.id, REASON_NOT_READY))
            return
        }
        var started = false
        try {
            sink.open(synth.sampleRate)
            synth.generate(text, speed) { chunk ->
                if (job.cancelled) return@generate false
                if (!started) {
                    started = true
                    metrics("piper_first_audio", (clock() - queuedAt) / 1_000_000)
                    _events.tryEmit(SpeechEvent.Started(job.id))
                }
                sink.write(chunk)
                !job.cancelled
            }
            if (!job.cancelled) sink.drain { job.cancelled }
            if (job.cancelled) {
                sink.stop()
                _events.tryEmit(SpeechEvent.Cancelled(job.id))
            } else {
                metrics("piper_total", (clock() - queuedAt) / 1_000_000)
                _events.tryEmit(SpeechEvent.Completed(job.id))
            }
        } catch (e: Throwable) {
            sink.stop()
            _events.tryEmit(SpeechEvent.Failed(job.id, "piper_${e.javaClass.simpleName}"))
        } finally {
            current.compareAndSet(job, null)
        }
    }

    private fun releaseOnWorker() {
        synthesizer?.release()
        synthesizer = null
        loadedKey = null
    }

    companion object {
        const val LANGUAGE = "pt-BR"
        const val REASON_NOT_READY = "piper_not_ready"
        const val REASON_NOT_INSTALLED = "not_installed"
    }
}
