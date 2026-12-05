package br.com.capixalma.core.domain.speech

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.input.InputAction
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Síntese de voz local (Android TTS na Sprint 001). A falha de voz nunca
 * bloqueia a comunicação textual.
 */
public interface SpeechEngine {
    public val events: Flow<SpeechEvent>

    public suspend fun availability(languageTag: String): SpeechAvailability

    /** Enfileira a fala. Só aceita texto confirmado pelo usuário. */
    public fun speak(utterance: ConfirmedUtterance)

    public fun stop()
}

/**
 * Texto que o usuário mandou falar. O construtor é interno ao domínio: a única
 * forma de obtê-lo é [SpeechRequestIssuer.confirm], que exige [InputAction.Speak].
 * Sugestões, predição neural e visão não conseguem produzir fala sozinhas.
 */
public class ConfirmedUtterance internal constructor(
    public val id: String,
    public val text: String,
    public val languageTag: String,
) {
    override fun equals(other: Any?): Boolean =
        other is ConfirmedUtterance && id == other.id && text == other.text && languageTag == other.languageTag

    override fun hashCode(): Int = 31 * (31 * id.hashCode() + text.hashCode()) + languageTag.hashCode()

    override fun toString(): String = "ConfirmedUtterance(id=$id, length=${text.length}, languageTag=$languageTag)"
}

/**
 * Emite [ConfirmedUtterance] com identificador único por pedido, inclusive quando
 * o mesmo texto é falado várias vezes. O prefixo de sessão evita colisão com
 * eventos atrasados de uma instância anterior do processo.
 */
public class SpeechRequestIssuer(
    private val sessionId: String = UUID.randomUUID().toString().substring(0, 8),
) {
    private val counter = AtomicLong()

    /** Retorna null se não houver texto para falar. */
    public fun confirm(
        text: String,
        @Suppress("UNUSED_PARAMETER") trigger: InputAction.Speak,
        languageTag: String,
    ): ConfirmedUtterance? {
        if (text.isBlank()) return null
        return ConfirmedUtterance(id = "$sessionId-${counter.incrementAndGet()}", text = text, languageTag = languageTag)
    }

    public fun confirm(draft: Draft, trigger: InputAction.Speak, languageTag: String): ConfirmedUtterance? =
        confirm(draft.text, trigger, languageTag)
}

public sealed interface SpeechAvailability {
    public data object Available : SpeechAvailability

    public data object Initializing : SpeechAvailability

    public data object EngineMissing : SpeechAvailability

    /** Há motor, mas nenhuma voz offline instalada para o idioma. */
    public data object NoOfflineVoiceForLanguage : SpeechAvailability

    /** O motor não inicializou (falha do serviço de TTS do sistema). */
    public data object InitializationFailed : SpeechAvailability
}

public sealed interface SpeechEvent {
    public val utteranceId: String

    public data class Queued(override val utteranceId: String) : SpeechEvent

    public data class Started(override val utteranceId: String) : SpeechEvent

    public data class Completed(override val utteranceId: String) : SpeechEvent

    public data class Cancelled(override val utteranceId: String) : SpeechEvent

    public data class Failed(override val utteranceId: String, val reason: String) : SpeechEvent
}
