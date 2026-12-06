package br.com.capixalma.core.domain.settings

import br.com.capixalma.core.domain.prediction.SpeakerGender
import kotlinx.coroutines.flow.Flow

public enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Sintetizador preferido. O Android TTS continua como contingência em qualquer caso. */
public enum class Synthesizer { ANDROID, PIPER }

/** Forma principal de compor. A composição é a mesma nos dois modos. */
public enum class InputMode { PREDICTIVE, KEYBOARD }

/** Quantidade de posições de sugestão (fixa, para que os alvos não mudem de lugar). */
public enum class SuggestionCount(public val slots: Int, public val columns: Int) { FEW(6, 3), STANDARD(9, 3), MANY(12, 4), MAX(16, 4) }

/** Altura dos alvos principais, em dp. O mínimo absoluto continua 48dp. */
public enum class TargetSize(public val dp: Int) { STANDARD(64), LARGE(80), EXTRA_LARGE(96) }

public data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Multiplicador sobre a fonte do sistema. */
    val textScale: Float = 1.0f,
    val targetSize: TargetSize = TargetSize.STANDARD,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    /** Desligado por padrão: tocar em frase só insere no texto. */
    val phraseTapSpeaks: Boolean = false,
    val autoCapitalize: Boolean = true,
    val synthesizer: Synthesizer = Synthesizer.ANDROID,
    /** Voz Piper escolhida (id do catálogo), ou null. */
    val piperVoiceId: String? = null,
    /** Parâmetros reais do modelo VITS (noise_scale e noise_w); não são "emoções". */
    val piperIntonationVariation: Float = 0.667f,
    val piperRhythmVariation: Float = 0.8f,
    /** Construção preditiva é a interface principal; o teclado continua a um toque. */
    val inputMode: InputMode = InputMode.PREDICTIVE,
    val suggestionCount: SuggestionCount = SuggestionCount.MANY,
    val speakerGender: SpeakerGender = SpeakerGender.UNSPECIFIED,
    /** Aprendizado pessoal é opt-in: desligado até o usuário ligar. */
    val learningEnabled: Boolean = false,
    /** Primeira linha da grade só com conectivos da frase ("de", "do", "um", "com"…). */
    val connectorRow: Boolean = true,
) {
    public companion object {
        public val TEXT_SCALE_RANGE: ClosedFloatingPointRange<Float> = 0.8f..2.0f
        public val SPEECH_RANGE: ClosedFloatingPointRange<Float> = 0.5f..2.0f
        public val PIPER_VARIATION_RANGE: ClosedFloatingPointRange<Float> = 0.0f..1.0f
    }

    /** Garante valores dentro dos limites, mesmo vindos de armazenamento corrompido. */
    public fun sanitized(): UserSettings = copy(
        textScale = textScale.coerceIn(TEXT_SCALE_RANGE),
        speechRate = speechRate.coerceIn(SPEECH_RANGE),
        speechPitch = speechPitch.coerceIn(SPEECH_RANGE),
        piperIntonationVariation = piperIntonationVariation.coerceIn(PIPER_VARIATION_RANGE),
        piperRhythmVariation = piperRhythmVariation.coerceIn(PIPER_VARIATION_RANGE),
    )
}

public interface SettingsRepository {
    public val settings: Flow<UserSettings>

    public suspend fun update(transform: (UserSettings) -> UserSettings)
}
