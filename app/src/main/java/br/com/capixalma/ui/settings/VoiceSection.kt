package br.com.capixalma.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.capixalma.R
import br.com.capixalma.core.domain.settings.Synthesizer
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.engine.piper.InstallResult
import br.com.capixalma.engine.piper.PiperStatus
import br.com.capixalma.engine.piper.Precision
import br.com.capixalma.engine.piper.VoiceCatalog
import br.com.capixalma.engine.speech.SpeechStatus
import br.com.capixalma.speech.InstallState
import br.com.capixalma.speech.Route
import br.com.capixalma.speech.VoiceItem
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis
import br.com.capixalma.ui.theme.MinTarget
import kotlin.math.roundToInt

data class VoiceUiState(
    val androidStatus: SpeechStatus,
    val piperStatus: PiperStatus,
    val lastRoute: Route,
    val voices: List<VoiceItem>,
    val install: InstallState,
)

interface VoiceActions {
    fun update(transform: (UserSettings) -> UserSettings)
    fun install(uri: android.net.Uri)
    fun remove(item: VoiceItem)
    fun dismissInstallResult()
}

/** Seção "Voz" dos ajustes: sintetizador, vozes Piper e parâmetros reais de cada motor. */
@Composable
fun VoiceSection(settings: UserSettings, state: VoiceUiState, actions: VoiceActions) {
    var confirmRemove by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(actions::install) }
    val piperChosen = settings.synthesizer == Synthesizer.PIPER

    Choice(
        label = stringResource(R.string.voice_synthesizer),
        options = listOf(
            Synthesizer.ANDROID to stringResource(R.string.voice_synthesizer_android),
            Synthesizer.PIPER to stringResource(R.string.voice_synthesizer_piper),
        ),
        selected = settings.synthesizer,
        onSelect = { choice -> actions.update { it.copy(synthesizer = choice) } },
    )
    Text(
        text = describeVoice(settings, state),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )

    if (piperChosen) {
        Stepper(
            label = stringResource(R.string.voice_piper_intonation),
            value = "${(settings.piperIntonationVariation * 100).roundToInt()}%",
            onDecrease = { actions.update { it.copy(piperIntonationVariation = stepVariation(it.piperIntonationVariation, -0.1f)) } },
            onIncrease = { actions.update { it.copy(piperIntonationVariation = stepVariation(it.piperIntonationVariation, 0.1f)) } },
        )
        Stepper(
            label = stringResource(R.string.voice_piper_rhythm),
            value = "${(settings.piperRhythmVariation * 100).roundToInt()}%",
            onDecrease = { actions.update { it.copy(piperRhythmVariation = stepVariation(it.piperRhythmVariation, -0.1f)) } },
            onIncrease = { actions.update { it.copy(piperRhythmVariation = stepVariation(it.piperRhythmVariation, 0.1f)) } },
        )
        Text(stringResource(R.string.voice_piper_expressiveness_note), style = MaterialTheme.typography.bodyLarge)
        BigButton(
            stringResource(R.string.voice_piper_defaults),
            {
                actions.update {
                    it.copy(
                        piperIntonationVariation = UserSettings().piperIntonationVariation,
                        piperRhythmVariation = UserSettings().piperRhythmVariation,
                    )
                }
            },
            Modifier.fillMaxWidth(),
        )
    }

    Text(stringResource(R.string.voice_piper_voices), style = MaterialTheme.typography.titleLarge)
    state.voices.forEach { item -> VoiceRow(item, selected = settings.piperVoiceId == item.spec.id, actions, onRemove = { confirmRemove = item.spec.id }) }
    BigButton(
        label = stringResource(if (state.install is InstallState.Working) R.string.voice_installing else R.string.voice_install_package),
        onClick = { picker.launch(arrayOf("application/zip", "application/octet-stream")) },
        enabled = state.install !is InstallState.Working,
        emphasis = Emphasis.SECONDARY,
        modifier = Modifier.fillMaxWidth(),
    )
    (state.install as? InstallState.Done)?.let { done ->
        Text(
            text = describeInstall(done.result),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Text(stringResource(R.string.voice_piper_package_note), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.voice_piper_licenses), style = MaterialTheme.typography.bodyMedium)

    confirmRemove?.let { id ->
        val item = state.voices.firstOrNull { it.spec.id == id }
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(stringResource(R.string.voice_remove_title)) },
            text = { Text(item?.let { voiceLabel(it) }.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        item?.let(actions::remove)
                        confirmRemove = null
                    },
                    modifier = Modifier.heightIn(min = MinTarget),
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }, modifier = Modifier.heightIn(min = MinTarget)) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun VoiceRow(item: VoiceItem, selected: Boolean, actions: VoiceActions, onRemove: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(voiceLabel(item), style = MaterialTheme.typography.titleMedium)
        Text(item.spec.attribution, style = MaterialTheme.typography.bodyMedium)
        if (item.installed) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BigButton(
                    label = if (selected) "✓ ${stringResource(R.string.voice_in_use)}" else stringResource(R.string.voice_use),
                    onClick = { actions.update { it.copy(synthesizer = Synthesizer.PIPER, piperVoiceId = item.spec.id) } },
                    emphasis = if (selected) Emphasis.PRIMARY else Emphasis.NEUTRAL,
                    modifier = Modifier.weight(1f),
                )
                BigButton(stringResource(R.string.delete), onRemove, Modifier.weight(1f), emphasis = Emphasis.DANGER)
            }
        } else {
            Text(stringResource(R.string.voice_not_installed), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun voiceLabel(item: VoiceItem): String {
    val spec = item.spec
    val precision = if (spec.precision == Precision.INT8) stringResource(R.string.voice_precision_int8) else stringResource(R.string.voice_precision_fp32)
    return stringResource(R.string.voice_label, spec.displayName, precision, (spec.installedBytes / 1_000_000).toInt(), spec.license)
}

@Composable
private fun describeVoice(settings: UserSettings, state: VoiceUiState): String {
    if (settings.synthesizer == Synthesizer.ANDROID) return describeAndroid(state.androidStatus)
    val name = settings.piperVoiceId?.let { id -> VoiceCatalog.find(id)?.displayName } ?: ""
    val piper = when (val status = state.piperStatus) {
        PiperStatus.NoVoice -> stringResource(R.string.voice_piper_none)
        is PiperStatus.Loading -> stringResource(R.string.voice_piper_loading, name)
        is PiperStatus.Ready -> stringResource(R.string.voice_piper_ready, name)
        is PiperStatus.Failed -> stringResource(R.string.voice_piper_failed, status.reason)
        is PiperStatus.Released -> stringResource(R.string.voice_piper_released)
    }
    val route = stringResource(if (state.lastRoute == Route.PIPER) R.string.voice_last_route_piper else R.string.voice_last_route_android)
    return "$piper $route"
}

@Composable
private fun describeInstall(result: InstallResult): String = when (result) {
    is InstallResult.Installed -> stringResource(R.string.voice_install_ok, result.voice.displayName)
    is InstallResult.Rejected -> stringResource(
        when (result.reason) {
            InstallResult.Reason.NOT_A_PACKAGE -> R.string.voice_install_not_package
            InstallResult.Reason.UNKNOWN_VOICE -> R.string.voice_install_unknown
            InstallResult.Reason.CHECKSUM_MISMATCH, InstallResult.Reason.MISSING_FILE, InstallResult.Reason.UNEXPECTED_FILE,
            InstallResult.Reason.UNSAFE_PATH,
            -> R.string.voice_install_tampered
            InstallResult.Reason.TOO_LARGE -> R.string.voice_install_too_large
            InstallResult.Reason.STORAGE_ERROR -> R.string.voice_install_storage
        },
    )
}

private fun stepVariation(value: Float, delta: Float): Float =
    ((value + delta) * 10).roundToInt().div(10f).coerceIn(UserSettings.PIPER_VARIATION_RANGE)

