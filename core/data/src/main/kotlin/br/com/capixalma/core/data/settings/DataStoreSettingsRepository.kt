package br.com.capixalma.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import br.com.capixalma.core.domain.settings.SettingsRepository
import br.com.capixalma.core.domain.settings.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Preferências não sensíveis. Nenhum texto do usuário é guardado aqui. */
public class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {
    override val settings: Flow<UserSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toSettings()).sanitized()
            prefs[THEME] = next.themeMode.name
            prefs[TEXT_SCALE] = next.textScale
            prefs[TARGET_SIZE] = next.targetSize.name
            prefs[SPEECH_RATE] = next.speechRate
            prefs[SPEECH_PITCH] = next.speechPitch
            prefs[PHRASE_TAP_SPEAKS] = next.phraseTapSpeaks
            prefs[AUTO_CAPITALIZE] = next.autoCapitalize
            prefs[SYNTHESIZER] = next.synthesizer.name
            val voice = next.piperVoiceId
            if (voice == null) prefs.remove(PIPER_VOICE) else prefs[PIPER_VOICE] = voice
            prefs[PIPER_INTONATION] = next.piperIntonationVariation
            prefs[PIPER_RHYTHM] = next.piperRhythmVariation
            prefs[INPUT_MODE] = next.inputMode.name
            prefs[SUGGESTION_COUNT] = next.suggestionCount.name
            prefs[SPEAKER_GENDER] = next.speakerGender.name
            prefs[LEARNING_ENABLED] = next.learningEnabled
            prefs[CONNECTOR_ROW] = next.connectorRow
        }
    }

    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        return UserSettings(
            themeMode = enumOrDefault(this[THEME], defaults.themeMode),
            textScale = this[TEXT_SCALE] ?: defaults.textScale,
            targetSize = enumOrDefault(this[TARGET_SIZE], defaults.targetSize),
            speechRate = this[SPEECH_RATE] ?: defaults.speechRate,
            speechPitch = this[SPEECH_PITCH] ?: defaults.speechPitch,
            phraseTapSpeaks = this[PHRASE_TAP_SPEAKS] ?: defaults.phraseTapSpeaks,
            autoCapitalize = this[AUTO_CAPITALIZE] ?: defaults.autoCapitalize,
            synthesizer = enumOrDefault(this[SYNTHESIZER], defaults.synthesizer),
            piperVoiceId = this[PIPER_VOICE],
            piperIntonationVariation = this[PIPER_INTONATION] ?: defaults.piperIntonationVariation,
            piperRhythmVariation = this[PIPER_RHYTHM] ?: defaults.piperRhythmVariation,
            inputMode = enumOrDefault(this[INPUT_MODE], defaults.inputMode),
            suggestionCount = enumOrDefault(this[SUGGESTION_COUNT], defaults.suggestionCount),
            speakerGender = enumOrDefault(this[SPEAKER_GENDER], defaults.speakerGender),
            learningEnabled = this[LEARNING_ENABLED] ?: defaults.learningEnabled,
            connectorRow = this[CONNECTOR_ROW] ?: defaults.connectorRow,
        ).sanitized()
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        name?.let { value -> enumValues<E>().firstOrNull { it.name == value } } ?: default

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val TARGET_SIZE = stringPreferencesKey("target_size")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val PHRASE_TAP_SPEAKS = booleanPreferencesKey("phrase_tap_speaks")
        val AUTO_CAPITALIZE = booleanPreferencesKey("auto_capitalize")
        val SYNTHESIZER = stringPreferencesKey("synthesizer")
        val PIPER_VOICE = stringPreferencesKey("piper_voice_id")
        val PIPER_INTONATION = floatPreferencesKey("piper_intonation_variation")
        val PIPER_RHYTHM = floatPreferencesKey("piper_rhythm_variation")
        val INPUT_MODE = stringPreferencesKey("input_mode")
        val SUGGESTION_COUNT = stringPreferencesKey("suggestion_count")
        val SPEAKER_GENDER = stringPreferencesKey("speaker_gender")
        val LEARNING_ENABLED = booleanPreferencesKey("learning_enabled")
        val CONNECTOR_ROW = booleanPreferencesKey("connector_row")
    }
}

