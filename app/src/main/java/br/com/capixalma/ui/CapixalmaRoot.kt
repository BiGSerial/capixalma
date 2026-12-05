package br.com.capixalma.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.communication.Screen
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.engine.speech.TtsSpeechEngine
import br.com.capixalma.ui.large.LargeMessageScreen
import br.com.capixalma.ui.phrases.PhraseManagerScreen
import br.com.capixalma.ui.settings.SettingsScreen
import br.com.capixalma.ui.theme.CapixalmaTheme

/** Navegação simples por estado (sem biblioteca extra). O rascunho vive no ViewModel. */
@Composable
fun CapixalmaRoot(viewModel: CommunicationViewModel, speech: TtsSpeechEngine) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val speechStatus by speech.status.collectAsStateWithLifecycle()

    LaunchedEffect(state.settings.speechRate, state.settings.speechPitch) {
        speech.rate = state.settings.speechRate
        speech.pitch = state.settings.speechPitch
    }

    CapixalmaTheme(settings = state.settings) {
        BackHandler(enabled = state.screen != Screen.MAIN) { viewModel.navigate(Screen.MAIN) }
        val back = { viewModel.navigate(Screen.MAIN) }
        when (state.screen) {
            Screen.MAIN -> MainScreen(state, speechStatus, viewModel)
            Screen.LARGE_MESSAGE -> LargeMessageScreen(
                text = state.editor?.text.orEmpty(),
                onBack = back,
                onSpeak = { viewModel.speakDraft(InputAction.Speak) },
            )
            Screen.PHRASES -> PhraseManagerScreen(state, viewModel, onBack = back)
            Screen.SETTINGS -> SettingsScreen(state, speechStatus, speech, viewModel, onBack = back)
        }
        if (state.attentionActive) {
            BackHandler { viewModel.stopAttention() }
            AttentionOverlay(muted = state.attentionMuted, onStop = viewModel::stopAttention)
        }
    }
}
