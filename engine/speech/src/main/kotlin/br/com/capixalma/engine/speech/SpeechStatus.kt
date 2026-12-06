package br.com.capixalma.engine.speech

import br.com.capixalma.core.domain.speech.SpeechAvailability

/** Estado observável do motor, para diagnóstico na interface. */
public sealed interface SpeechStatus {
    public data object Initializing : SpeechStatus

    public data class Ready(
        val enginePackage: String,
        val engineLabel: String,
        /** null quando o motor não lista vozes e usamos a síntese embarcada do idioma. */
        val voiceName: String?,
    ) : SpeechStatus

    public data class Unavailable(val reason: SpeechAvailability, val enginesTried: List<String>) : SpeechStatus
}
