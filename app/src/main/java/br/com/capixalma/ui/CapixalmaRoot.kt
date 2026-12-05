package br.com.capixalma.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.capixalma.AppContainer
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.communication.Screen
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.settings.Synthesizer
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.engine.piper.PiperStatus
import br.com.capixalma.engine.piper.VoiceCatalog
import br.com.capixalma.engine.speech.SpeechStatus
import br.com.capixalma.speech.VoiceItem
import br.com.capixalma.ui.large.LargeMessageScreen
import br.com.capixalma.ui.phrases.PhraseManagerScreen
import br.com.capixalma.ui.settings.SettingsScreen
import br.com.capixalma.ui.settings.VoiceActions
import br.com.capixalma.ui.settings.VoiceUiState
import br.com.capixalma.ui.theme.CapixalmaTheme

/** Navegação simples por estado (sem biblioteca extra). O rascunho vive no ViewModel. */
@Composable
fun CapixalmaRoot(viewModel: CommunicationViewModel, container: AppContainer) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val androidStatus by container.androidSpeech.status.collectAsStateWithLifecycle()
    val piperStatus by container.piper.status.collectAsStateWithLifecycle()
    val lastRoute by container.speech.lastRoute.collectAsStateWithLifecycle()
    val voices by container.voices.voices.collectAsStateWithLifecycle()
    val install by container.voices.install.collectAsStateWithLifecycle()

    LaunchedEffect(state.settings.speechRate, state.settings.speechPitch) {
        container.androidSpeech.rate = state.settings.speechRate
        container.androidSpeech.pitch = state.settings.speechPitch
    }

    // Com Piper escolhido e pronto, a tela principal reflete o Piper; senão, a contingência.
    val effectiveStatus = when {
        state.settings.synthesizer == Synthesizer.PIPER && piperStatus is PiperStatus.Ready -> {
            val name = (piperStatus as PiperStatus.Ready).voiceId.let { VoiceCatalog.find(it)?.displayName ?: it }
            SpeechStatus.Ready("piper", "Piper", name)
        }
        else -> androidStatus
    }
    val actions = remember(viewModel, container) {
        object : VoiceActions {
            override fun update(transform: (UserSettings) -> UserSettings) = viewModel.updateSettings(transform)
            override fun install(uri: Uri) = container.voices.installFrom(uri)
            override fun remove(item: VoiceItem) = container.voices.remove(item.spec)
            override fun dismissInstallResult() = container.voices.dismissResult()
        }
    }

    CapixalmaTheme(settings = state.settings) {
        BackHandler(enabled = state.screen != Screen.MAIN) { viewModel.navigate(Screen.MAIN) }
        val back = { viewModel.navigate(Screen.MAIN) }
        when (state.screen) {
            Screen.MAIN -> MainScreen(state, effectiveStatus, viewModel)
            Screen.LARGE_MESSAGE -> LargeMessageScreen(
                text = state.editor?.text.orEmpty(),
                onBack = back,
                onSpeak = { viewModel.speakDraft(InputAction.Speak) },
            )
            Screen.PHRASES -> PhraseManagerScreen(state, viewModel, onBack = back)
            Screen.SETTINGS -> SettingsScreen(
                state = state,
                speechStatus = androidStatus,
                speech = container.androidSpeech,
                voice = VoiceUiState(androidStatus, piperStatus, lastRoute, voices, install),
                voiceActions = actions,
                viewModel = viewModel,
                onBack = back,
            )
        }
        if (state.attentionActive) {
            BackHandler { viewModel.stopAttention() }
            AttentionOverlay(muted = state.attentionMuted, onStop = viewModel::stopAttention)
        }
    }
}
