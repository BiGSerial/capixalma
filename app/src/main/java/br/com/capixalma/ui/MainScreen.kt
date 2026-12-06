package br.com.capixalma.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import br.com.capixalma.core.domain.settings.InputMode
import br.com.capixalma.engine.speech.SpeechStatus
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis
import br.com.capixalma.ui.composer.Composer
import br.com.capixalma.ui.keyboard.CapixalmaKeyboard
import br.com.capixalma.ui.keyboard.KEY_GAP
import br.com.capixalma.ui.phrases.PhrasePanel
import br.com.capixalma.ui.prediction.PunctuationRow
import br.com.capixalma.ui.prediction.AiActivityLine
import br.com.capixalma.ui.prediction.SuggestionGrid
import br.com.capixalma.ui.prediction.SuggestionStrip
import br.com.capixalma.ui.theme.LocalTargetSize
import br.com.capixalma.ui.theme.MinTarget

private const val KEYBOARD_ROWS = 4
private const val STRIP_SIZE = 4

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
            val predictive = state.settings.inputMode == InputMode.PREDICTIVE
            val count = state.settings.suggestionCount
            val gridRows = (count.slots + count.columns - 1) / count.columns
            // Alvos nunca abaixo de 48dp; reduz até o tamanho preferido caber sem cortar.
            // No modo teclado a fatia é menor: o texto precisa de 2 a 3 linhas visíveis acima dele.
            val boardShare = when {
                predictive -> if (landscape) 0.5f else 0.36f
                else -> if (landscape) 0.38f else 0.3f
            }
            val rows = if (predictive) gridRows + 2 else KEYBOARD_ROWS
            val cellHeight = ((maxHeight * boardShare - KEY_GAP * (rows - 1)) / rows).coerceIn(MinTarget, target)
            if (landscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    WritingColumn(state, speechStatus, viewModel, cellHeight, Modifier.weight(0.6f).fillMaxHeight())
                    PhraseColumn(state, viewModel, Modifier.weight(0.4f).fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TopActions(viewModel)
                    ComposerBlock(state, speechStatus, viewModel, Modifier.fillMaxWidth().heightIn(min = 120.dp).weight(if (predictive) 0.45f else 0.8f))
                    PhrasePanel(
                        state = state,
                        onYes = { viewModel.speakText(YES, InputAction.Speak) },
                        onNo = { viewModel.speakText(NO, InputAction.Speak) },
                        onSelectCategory = viewModel::selectCategory,
                        onPhrase = viewModel::usePhrase,
                        modifier = Modifier.weight(1f),
                    )
                    InputArea(state, viewModel, cellHeight)
                }
            }
        }
    }

}

@Composable
private fun WritingColumn(
    state: CommunicationUiState,
    speechStatus: SpeechStatus,
    viewModel: CommunicationViewModel,
    cellHeight: Dp,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopActions(viewModel)
        ComposerBlock(state, speechStatus, viewModel, Modifier.fillMaxWidth().weight(1f).heightIn(min = 96.dp))
        InputArea(state, viewModel, cellHeight)
    }
}

/**
 * Modo Sugestões (principal): grade fixa, pontuação e ferramentas. Modo Teclado: ferramentas
 * de edição, faixa de sugestões e teclado. O rascunho é o mesmo nos dois.
 */
@Composable
private fun InputArea(state: CommunicationUiState, viewModel: CommunicationViewModel, cellHeight: Dp) {
    if (state.settings.inputMode == InputMode.PREDICTIVE) {
        val count = state.settings.suggestionCount
        Column(verticalArrangement = Arrangement.spacedBy(KEY_GAP)) {
            SuggestionGrid(
                prediction = state.prediction,
                slotCount = count.slots,
                columns = count.columns,
                cellHeight = cellHeight,
                onSelect = viewModel::selectSlot,
            )
            PunctuationRow(
                recommended = state.prediction.recommendedMark,
                enabled = !state.editor?.text.isNullOrBlank(),
                onMark = viewModel::insertPunctuation,
                height = cellHeight,
            )
            PredictiveTools(state, viewModel, cellHeight)
        }
    } else {
        EditTools(state, viewModel)
        SuggestionStrip(
            suggestions = state.prediction.ranked,
            count = STRIP_SIZE,
            height = MinTarget,
            onSelect = { viewModel.selectSuggestion(it) },
        )
        Keyboard(state, viewModel, cellHeight)
    }
}

@Composable
private fun PredictiveTools(state: CommunicationUiState, viewModel: CommunicationViewModel, height: Dp) {
    val editor = state.editor
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val cell = Modifier.fillMaxHeight()
        BigButton(stringResource(R.string.prediction_delete_word), viewModel::deleteWordBackward, cell.weight(1.2f), enabled = !editor?.text.isNullOrEmpty(), minHeight = height, icon = R.drawable.ic_backspace)
        BigButton(stringResource(R.string.edit_undo), viewModel::undo, cell.weight(1f), enabled = editor?.canUndo == true, minHeight = height, icon = R.drawable.ic_undo)
        BigButton(stringResource(R.string.edit_redo), viewModel::redo, cell.weight(1f), enabled = editor?.canRedo == true, minHeight = height, icon = R.drawable.ic_redo)
        BigButton(
            stringResource(R.string.mode_keyboard),
            { viewModel.setInputMode(InputMode.KEYBOARD) },
            cell.weight(1.2f),
            emphasis = Emphasis.SECONDARY,
            minHeight = height,
            icon = R.drawable.ic_keyboard,
        )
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
        BigButton(stringResource(R.string.action_attention), viewModel::startAttention, Modifier.weight(1.3f), minHeight = MinTarget + 8.dp, icon = R.drawable.ic_bell)
        BigButton(stringResource(R.string.action_large), { viewModel.navigate(Screen.LARGE_MESSAGE) }, Modifier.weight(1f), minHeight = MinTarget + 8.dp, icon = R.drawable.ic_zoom)
        BigButton(stringResource(R.string.action_phrases), { viewModel.navigate(Screen.PHRASES) }, Modifier.weight(1f), minHeight = MinTarget + 8.dp, icon = R.drawable.ic_edit)
        BigButton(stringResource(R.string.action_settings), { viewModel.navigate(Screen.SETTINGS) }, Modifier.weight(1f), minHeight = MinTarget + 8.dp, icon = R.drawable.ic_settings)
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
        Box(modifier = Modifier.weight(1f)) {
            Composer(editor = state.editor, onTapOffset = viewModel::setCursor, modifier = Modifier.fillMaxSize())
            // Contador da IA (só no protótipo): pequeno, no canto, fora do caminho do texto.
            viewModel.aiActivity?.let { AiActivityLine(it, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 6.dp)) }
        }
        SpeechStatusLine(state, speechStatus)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val hasText = !state.editor?.text.isNullOrBlank()
            BigButton(
                label = stringResource(R.string.action_speak),
                onClick = { viewModel.speakDraft(InputAction.Speak) },
                emphasis = Emphasis.PRIMARY,
                enabled = hasText,
                modifier = Modifier.weight(2f),
                icon = R.drawable.ic_speak,
            )
            BigButton(stringResource(R.string.action_stop), viewModel::stopSpeaking, Modifier.weight(1f), enabled = state.speech.speaking, icon = R.drawable.ic_stop)
            BigButton(stringResource(R.string.action_clear), viewModel::clearAll, Modifier.weight(1f), enabled = hasText, icon = R.drawable.ic_delete)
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
        // Botões estreitos só com ícone (o nome continua para o leitor de tela); os de texto ficam largos
        // o bastante para o rótulo caber inteiro.
        BigButton(stringResource(R.string.edit_cursor_left), { viewModel.moveCursor(CursorMove.LEFT) }, cell.weight(0.6f), minHeight = height, icon = R.drawable.ic_prev, iconOnly = true)
        BigButton(stringResource(R.string.edit_cursor_right), { viewModel.moveCursor(CursorMove.RIGHT) }, cell.weight(0.6f), minHeight = height, icon = R.drawable.ic_next, iconOnly = true)
        BigButton(stringResource(R.string.edit_select_word), viewModel::selectWord, cell.weight(1.4f), minHeight = height)
        BigButton(stringResource(R.string.edit_select_all), viewModel::selectAll, cell.weight(1.4f), minHeight = height)
        BigButton(stringResource(R.string.edit_undo), viewModel::undo, cell.weight(0.6f), enabled = editor?.canUndo == true, minHeight = height, icon = R.drawable.ic_undo, iconOnly = true)
        BigButton(stringResource(R.string.edit_redo), viewModel::redo, cell.weight(0.6f), enabled = editor?.canRedo == true, minHeight = height, icon = R.drawable.ic_redo, iconOnly = true)
        BigButton(
            stringResource(R.string.mode_predictive),
            { viewModel.setInputMode(InputMode.PREDICTIVE) },
            cell.weight(1.85f),
            emphasis = Emphasis.SECONDARY,
            minHeight = height,
            icon = R.drawable.ic_grid,
        )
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
