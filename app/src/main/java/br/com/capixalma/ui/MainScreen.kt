package br.com.capixalma.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.capixalma.R
import br.com.capixalma.communication.CommunicationUiState
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.communication.Screen
import br.com.capixalma.core.domain.editor.CursorMove
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.engine.speech.SpeechStatus
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis
import br.com.capixalma.ui.composer.Composer
import br.com.capixalma.ui.keyboard.CapixalmaKeyboard
import br.com.capixalma.ui.keyboard.KEY_GAP
import br.com.capixalma.ui.phrases.PhrasePanel
import br.com.capixalma.ui.theme.LocalTargetSize
import br.com.capixalma.ui.theme.MinTarget

private const val KEYBOARD_ROWS = 4

@Composable
fun MainScreen(
    state: CommunicationUiState,
    speechStatus: SpeechStatus,
    viewModel: CommunicationViewModel,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(12.dp)
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { handleHardwareKey(it, viewModel) },
        ) {
            val target = LocalTargetSize.current
            val landscape = maxWidth > maxHeight
            // Teclas nunca abaixo de 48dp; reduz até o alvo preferido caber sem cortar.
            val keyboardShare = if (landscape) 0.5f else 0.36f
            val keyHeight = ((maxHeight * keyboardShare - KEY_GAP * (KEYBOARD_ROWS - 1)) / KEYBOARD_ROWS)
                .coerceIn(MinTarget, target)
            if (landscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    WritingColumn(state, speechStatus, viewModel, keyHeight, Modifier.weight(0.6f).fillMaxHeight())
                    PhraseColumn(state, viewModel, Modifier.weight(0.4f).fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TopActions(viewModel)
                    ComposerBlock(state, speechStatus, viewModel, Modifier.fillMaxWidth().heightIn(min = 120.dp).weight(0.8f))
                    PhrasePanel(
                        state = state,
                        onYes = { viewModel.speakText(YES, InputAction.Speak) },
                        onNo = { viewModel.speakText(NO, InputAction.Speak) },
                        onSelectCategory = viewModel::selectCategory,
                        onPhrase = viewModel::usePhrase,
                        modifier = Modifier.weight(1f),
                    )
                    EditTools(state, viewModel)
                    Keyboard(state, viewModel, keyHeight)
                }
            }
        }
    }

    if (state.confirmClear) {
        AlertDialog(
            onDismissRequest = { viewModel.confirmClear(false) },
            title = { Text(stringResource(R.string.clear_confirm_title)) },
            text = { Text(stringResource(R.string.clear_confirm_text)) },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmClear(true) }, modifier = Modifier.heightIn(min = MinTarget)) {
                    Text(stringResource(R.string.clear_confirm_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.confirmClear(false) }, modifier = Modifier.heightIn(min = MinTarget)) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun WritingColumn(
    state: CommunicationUiState,
    speechStatus: SpeechStatus,
    viewModel: CommunicationViewModel,
    keyHeight: Dp,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopActions(viewModel)
        ComposerBlock(state, speechStatus, viewModel, Modifier.fillMaxWidth().weight(1f).heightIn(min = 96.dp))
        EditTools(state, viewModel)
        Keyboard(state, viewModel, keyHeight)
    }
}

@Composable
private fun PhraseColumn(state: CommunicationUiState, viewModel: CommunicationViewModel, modifier: Modifier) {
    PhrasePanel(
        state = state,
        onYes = { viewModel.speakText(YES, InputAction.Speak) },
        onNo = { viewModel.speakText(NO, InputAction.Speak) },
        onSelectCategory = viewModel::selectCategory,
        onPhrase = viewModel::usePhrase,
        modifier = modifier,
    )
}

@Composable
private fun TopActions(viewModel: CommunicationViewModel) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton(stringResource(R.string.action_attention), viewModel::startAttention, Modifier.weight(1.3f), minHeight = MinTarget + 8.dp)
        BigButton(stringResource(R.string.action_large), { viewModel.navigate(Screen.LARGE_MESSAGE) }, Modifier.weight(1f), minHeight = MinTarget + 8.dp)
        BigButton(stringResource(R.string.action_phrases), { viewModel.navigate(Screen.PHRASES) }, Modifier.weight(1f), minHeight = MinTarget + 8.dp)
        BigButton(stringResource(R.string.action_settings), { viewModel.navigate(Screen.SETTINGS) }, Modifier.weight(1f), minHeight = MinTarget + 8.dp)
    }
}

@Composable
private fun ComposerBlock(
    state: CommunicationUiState,
    speechStatus: SpeechStatus,
    viewModel: CommunicationViewModel,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Composer(editor = state.editor, onTapOffset = viewModel::setCursor, modifier = Modifier.weight(1f))
        SpeechStatusLine(state, speechStatus)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val hasText = !state.editor?.text.isNullOrBlank()
            BigButton(
                label = stringResource(R.string.action_speak),
                onClick = { viewModel.speakDraft(InputAction.Speak) },
                emphasis = Emphasis.PRIMARY,
                enabled = hasText,
                modifier = Modifier.weight(2f),
            )
            BigButton(stringResource(R.string.action_stop), viewModel::stopSpeaking, Modifier.weight(1f), enabled = state.speech.speaking)
            BigButton(stringResource(R.string.action_clear), viewModel::requestClear, Modifier.weight(1f), enabled = hasText)
        }
    }
}

@Composable
private fun SpeechStatusLine(state: CommunicationUiState, speechStatus: SpeechStatus) {
    val message = when {
        state.speech.speaking -> stringResource(R.string.speech_speaking)
        speechStatus is SpeechStatus.Unavailable -> stringResource(R.string.speech_unavailable_short)
        state.speech.failed -> stringResource(R.string.speech_failed)
        speechStatus is SpeechStatus.Initializing -> stringResource(R.string.speech_initializing)
        else -> null
    } ?: return
    Text(
        text = message,
        style = MaterialTheme.typography.titleMedium,
        color = if (state.speech.speaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun EditTools(state: CommunicationUiState, viewModel: CommunicationViewModel) {
    val editor = state.editor
    val height = MinTarget + 8.dp
    // Altura intrínseca: todos os botões da linha ficam com a altura do maior rótulo.
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val cell = Modifier.fillMaxHeight()
        BigButton(stringResource(R.string.edit_left), { viewModel.moveCursor(CursorMove.LEFT) }, cell.weight(1f), minHeight = height)
        BigButton(stringResource(R.string.edit_right), { viewModel.moveCursor(CursorMove.RIGHT) }, cell.weight(1f), minHeight = height)
        BigButton(stringResource(R.string.edit_select_word), viewModel::selectWord, cell.weight(1.3f), minHeight = height)
        BigButton(stringResource(R.string.edit_select_all), viewModel::selectAll, cell.weight(1.3f), minHeight = height)
        BigButton(stringResource(R.string.edit_undo), viewModel::undo, cell.weight(1.2f), enabled = editor?.canUndo == true, minHeight = height)
        BigButton(stringResource(R.string.edit_redo), viewModel::redo, cell.weight(1.2f), enabled = editor?.canRedo == true, minHeight = height)
    }
}

@Composable
private fun Keyboard(state: CommunicationUiState, viewModel: CommunicationViewModel, keyHeight: Dp) {
    CapixalmaKeyboard(
        keyHeight = keyHeight,
        autoCapitalize = state.settings.autoCapitalize && state.editor?.atSentenceStart == true,
        onText = viewModel::type,
        onBackspace = viewModel::deleteBackward,
    )
}

/** Teclado físico: digitação, edição e atalhos. Enter fala; Esc para a fala. */
private fun handleHardwareKey(event: KeyEvent, viewModel: CommunicationViewModel): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val shift = event.isShiftPressed
    val ctrl = event.isCtrlPressed
    when {
        ctrl && event.key == Key.Z && shift -> viewModel.redo()
        ctrl && event.key == Key.Z -> viewModel.undo()
        ctrl && event.key == Key.Y -> viewModel.redo()
        ctrl && event.key == Key.A -> viewModel.selectAll()
        ctrl && event.key == Key.DirectionLeft -> viewModel.moveCursor(CursorMove.WORD_LEFT, shift)
        ctrl && event.key == Key.DirectionRight -> viewModel.moveCursor(CursorMove.WORD_RIGHT, shift)
        event.key == Key.DirectionLeft -> viewModel.moveCursor(CursorMove.LEFT, shift)
        event.key == Key.DirectionRight -> viewModel.moveCursor(CursorMove.RIGHT, shift)
        event.key == Key.MoveHome -> viewModel.moveCursor(CursorMove.HOME, shift)
        event.key == Key.MoveEnd -> viewModel.moveCursor(CursorMove.END, shift)
        event.key == Key.Backspace -> viewModel.deleteBackward()
        event.key == Key.Delete -> viewModel.deleteForward()
        event.key == Key.Enter || event.key == Key.NumPadEnter -> viewModel.speakDraft(InputAction.Speak)
        event.key == Key.Escape -> viewModel.stopSpeaking()
        else -> {
            val codePoint = event.utf16CodePoint
            if (ctrl || event.isAltPressed && codePoint == 0 || codePoint < ' '.code || Character.isISOControl(codePoint)) return false
            viewModel.type(String(Character.toChars(codePoint)))
        }
    }
    return true
}

/** Textos falados pelos botões de resposta imediata. */
const val YES = "Sim"
const val NO = "Não"
