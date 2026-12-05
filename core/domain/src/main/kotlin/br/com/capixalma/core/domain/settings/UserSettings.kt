package br.com.capixalma.core.domain.settings

import kotlinx.coroutines.flow.Flow

public enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
) {
    public companion object {
        public val TEXT_SCALE_RANGE: ClosedFloatingPointRange<Float> = 0.8f..2.0f
        public val SPEECH_RANGE: ClosedFloatingPointRange<Float> = 0.5f..2.0f
    }

    /** Garante valores dentro dos limites, mesmo vindos de armazenamento corrompido. */
    public fun sanitized(): UserSettings = copy(
        textScale = textScale.coerceIn(TEXT_SCALE_RANGE),
        speechRate = speechRate.coerceIn(SPEECH_RANGE),
        speechPitch = speechPitch.coerceIn(SPEECH_RANGE),
    )
}

public interface SettingsRepository {
    public val settings: Flow<UserSettings>

    public suspend fun update(transform: (UserSettings) -> UserSettings)
}
