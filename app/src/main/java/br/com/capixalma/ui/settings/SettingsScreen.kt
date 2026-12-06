package br.com.capixalma.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.capixalma.BuildConfig
import br.com.capixalma.R
import br.com.capixalma.communication.CommunicationUiState
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.prediction.SpeakerGender
import br.com.capixalma.core.domain.settings.InputMode
import br.com.capixalma.core.domain.settings.SuggestionCount
import br.com.capixalma.core.domain.settings.Synthesizer
import br.com.capixalma.core.domain.settings.TargetSize
import br.com.capixalma.core.domain.settings.ThemeMode
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.core.domain.speech.SpeechAvailability
import br.com.capixalma.engine.speech.SpeechStatus
import br.com.capixalma.engine.speech.TtsSpeechEngine
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis
import br.com.capixalma.ui.theme.MinTarget
import kotlin.math.roundToInt

/**
 * Ajustes. Todas as mudanças são reversíveis e não apagam texto nem frases.
 * Passos de ajuste com botões grandes (sem sliders, que exigem arrastar).
 */
@Composable
fun SettingsScreen(
    state: CommunicationUiState,
    speechStatus: SpeechStatus,
    speech: TtsSpeechEngine,
    voice: VoiceUiState,
    voiceActions: VoiceActions,
    viewModel: CommunicationViewModel,
    onBack: () -> Unit,
) {
    val settings = state.settings
    val context = LocalContext.current
    fun open(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // O sistema não oferece essa tela; o diagnóstico textual continua visível.
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                BigButton(stringResource(R.string.back), onBack, Modifier.weight(1f), emphasis = Emphasis.PRIMARY)
                Text(
                    stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(2f).semantics { heading() },
                )
            }

            Section(stringResource(R.string.settings_appearance))
            Choice(
                label = stringResource(R.string.settings_theme),
                options = listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                    ThemeMode.LIGHT to stringResource(R.string.theme_light),
                    ThemeMode.DARK to stringResource(R.string.theme_dark),
                ),
                selected = settings.themeMode,
                onSelect = { mode -> viewModel.updateSettings { it.copy(themeMode = mode) } },
            )
            Stepper(
                label = stringResource(R.string.settings_text_size),
                value = "${(settings.textScale * 100).roundToInt()}%",
                onDecrease = { viewModel.updateSettings { it.copy(textScale = step(it.textScale, -0.1f, UserSettings.TEXT_SCALE_RANGE)) } },
                onIncrease = { viewModel.updateSettings { it.copy(textScale = step(it.textScale, 0.1f, UserSettings.TEXT_SCALE_RANGE)) } },
            )
            Choice(
                label = stringResource(R.string.settings_target_size),
                options = listOf(
                    TargetSize.STANDARD to stringResource(R.string.target_standard),
                    TargetSize.LARGE to stringResource(R.string.target_large),
                    TargetSize.EXTRA_LARGE to stringResource(R.string.target_extra_large),
                ),
                selected = settings.targetSize,
                onSelect = { size -> viewModel.updateSettings { it.copy(targetSize = size) } },
            )

            Section(stringResource(R.string.settings_writing))
            Toggle(
                label = stringResource(R.string.settings_auto_capitalize),
                checked = settings.autoCapitalize,
                onChange = { value -> viewModel.updateSettings { it.copy(autoCapitalize = value) } },
            )
            Toggle(
                label = stringResource(R.string.settings_phrase_tap_speaks),
                checked = settings.phraseTapSpeaks,
                onChange = { value -> viewModel.updateSettings { it.copy(phraseTapSpeaks = value) } },
            )

            Section(stringResource(R.string.settings_prediction))
            PredictionSettings(state, viewModel)

            Section(stringResource(R.string.settings_voice))
            VoiceSection(settings, voice, voiceActions)
            Stepper(
                label = stringResource(R.string.settings_speech_rate),
                value = "${(settings.speechRate * 100).roundToInt()}%",
                onDecrease = { viewModel.updateSettings { it.copy(speechRate = step(it.speechRate, -0.1f, UserSettings.SPEECH_RANGE)) } },
                onIncrease = { viewModel.updateSettings { it.copy(speechRate = step(it.speechRate, 0.1f, UserSettings.SPEECH_RANGE)) } },
            )
            if (settings.synthesizer == Synthesizer.ANDROID) {
                // Tom só existe no Android TTS; o Piper não oferece esse controle.
                Stepper(
                    label = stringResource(R.string.settings_speech_pitch),
                    value = "${(settings.speechPitch * 100).roundToInt()}%",
                    onDecrease = { viewModel.updateSettings { it.copy(speechPitch = step(it.speechPitch, -0.1f, UserSettings.SPEECH_RANGE)) } },
                    onIncrease = { viewModel.updateSettings { it.copy(speechPitch = step(it.speechPitch, 0.1f, UserSettings.SPEECH_RANGE)) } },
                )
            }
            val sample = stringResource(R.string.settings_voice_sample)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(
                    stringResource(R.string.settings_voice_test),
                    { viewModel.speakText(sample, InputAction.Speak) },
                    Modifier.weight(1f),
                )
                BigButton(stringResource(R.string.settings_voice_retry), speech::start, Modifier.weight(1f))
            }
            Text(stringResource(R.string.settings_android_tts_status, describeAndroid(speechStatus)), style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(
                    stringResource(R.string.settings_voice_system),
                    { open(Intent(ACTION_TTS_SETTINGS)) },
                    Modifier.weight(1f),
                )
                BigButton(
                    stringResource(R.string.settings_voice_install),
                    { open(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) },
                    Modifier.weight(1f),
                )
            }
            Text(stringResource(R.string.settings_voice_offline_note), style = MaterialTheme.typography.bodyLarge)

            Section(stringResource(R.string.settings_attention))
            BigButton(stringResource(R.string.settings_attention_test), viewModel::testAttention, Modifier.fillMaxWidth())
            if (state.attentionMuted) {
                Text(stringResource(R.string.attention_muted), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.attention_disclaimer), style = MaterialTheme.typography.bodyLarge)

            Section(stringResource(R.string.settings_about))
            Text(
                stringResource(R.string.settings_about_text, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

private const val ACTION_TTS_SETTINGS = "com.android.settings.TTS_SETTINGS"

private fun step(value: Float, delta: Float, range: ClosedFloatingPointRange<Float>): Float =
    ((value + delta) * 10).roundToInt().div(10f).coerceIn(range)

@Composable
internal fun describeAndroid(status: SpeechStatus): String = when (status) {
    SpeechStatus.Initializing -> stringResource(R.string.speech_initializing)
    is SpeechStatus.Ready -> stringResource(
        R.string.speech_ready,
        status.engineLabel,
        status.voiceName ?: stringResource(R.string.speech_voice_language_default),
    )
    is SpeechStatus.Unavailable -> when (status.reason) {
        SpeechAvailability.NoOfflineVoiceForLanguage -> stringResource(R.string.speech_no_offline_voice)
        SpeechAvailability.InitializationFailed -> stringResource(R.string.speech_init_failed)
        else -> stringResource(R.string.speech_no_engine)
    }
}

@Composable
private fun Section(title: String) {
    HorizontalDivider()
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
}

@Composable
internal fun Stepper(label: String, value: String, onDecrease: () -> Unit, onIncrease: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        val decrease = stringResource(R.string.decrease, label)
        val increase = stringResource(R.string.increase, label)
        BigButton(
            stringResource(R.string.decrease_short),
            onDecrease,
            Modifier.widthIn(min = 120.dp).semantics { contentDescription = decrease },
        )
        Text(value, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 72.dp))
        BigButton(
            stringResource(R.string.increase_short),
            onIncrease,
            Modifier.widthIn(min = 120.dp).semantics { contentDescription = increase },
        )
    }
}

@Composable
internal fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, name) ->
                BigButton(
                    label = if (value == selected) "✓ $name" else name,
                    onClick = { onSelect(value) },
                    emphasis = if (value == selected) Emphasis.PRIMARY else Emphasis.NEUTRAL,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTarget + 8.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Sugestões: modo principal, quantidade, gênero de quem fala e aprendizado (opt-in, apagável). */
@Composable
private fun PredictionSettings(state: CommunicationUiState, viewModel: CommunicationViewModel) {
    val settings = state.settings
    var confirmForget by remember { mutableStateOf(false) }
    LaunchedEffect(settings.learningEnabled) { viewModel.refreshLearnedCount() }
    Choice(
        label = stringResource(R.string.settings_input_mode),
        options = listOf(
            InputMode.PREDICTIVE to stringResource(R.string.mode_predictive),
            InputMode.KEYBOARD to stringResource(R.string.mode_keyboard),
        ),
        selected = settings.inputMode,
        onSelect = viewModel::setInputMode,
    )
    Choice(
        label = stringResource(R.string.settings_suggestion_count),
        options = SuggestionCount.entries.map { it to it.slots.toString() },
        selected = settings.suggestionCount,
        onSelect = { count -> viewModel.updateSettings { it.copy(suggestionCount = count) } },
    )
    Choice(
        label = stringResource(R.string.settings_speaker_gender),
        options = listOf(
            SpeakerGender.UNSPECIFIED to stringResource(R.string.speaker_unspecified),
            SpeakerGender.FEMININE to stringResource(R.string.speaker_feminine),
            SpeakerGender.MASCULINE to stringResource(R.string.speaker_masculine),
        ),
        selected = settings.speakerGender,
        onSelect = { gender -> viewModel.updateSettings { it.copy(speakerGender = gender) } },
    )
    Toggle(
        label = stringResource(R.string.settings_connector_row),
        checked = settings.connectorRow,
        onChange = { value -> viewModel.updateSettings { it.copy(connectorRow = value) } },
    )
    Toggle(
        label = stringResource(R.string.settings_learning),
        checked = settings.learningEnabled,
        onChange = { value -> viewModel.updateSettings { it.copy(learningEnabled = value) } },
    )
    Text(stringResource(R.string.settings_learning_info), style = MaterialTheme.typography.bodyMedium)
    val count = state.learnedCount
    if (count != null) Text(stringResource(R.string.settings_learning_count, count), style = MaterialTheme.typography.bodyMedium)
    BigButton(
        stringResource(R.string.settings_learning_forget),
        { confirmForget = true },
        Modifier.fillMaxWidth(),
        emphasis = Emphasis.DANGER,
        enabled = count == null || count > 0,
    )
    if (confirmForget) {
        // Exclusão irreversível do histórico: aqui a confirmação é mantida.
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text(stringResource(R.string.learning_forget_title)) },
            text = { Text(stringResource(R.string.learning_forget_text)) },
            confirmButton = {
                TextButton(onClick = { confirmForget = false; viewModel.forgetLearning() }, modifier = Modifier.heightIn(min = MinTarget)) {
                    Text(stringResource(R.string.learning_forget_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }, modifier = Modifier.heightIn(min = MinTarget)) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
