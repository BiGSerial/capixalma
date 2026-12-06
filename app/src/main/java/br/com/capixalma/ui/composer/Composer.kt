package br.com.capixalma.ui.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import br.com.capixalma.R
import br.com.capixalma.core.domain.editor.EditorState

/**
 * Exibe o rascunho com cursor e seleção. O texto é controlado pelo domínio
 * (sem teclado do sistema). Tocar no texto posiciona o cursor.
 */
@Composable
fun Composer(
    editor: EditorState?,
    onTapOffset: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val text = editor?.text.orEmpty()
    val selection = editor?.selection
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val scroll = rememberScrollState()
    val cursorWidth = with(LocalDensity.current) { 3.dp.toPx() }
    val placeholder = stringResource(R.string.composer_placeholder)
    val loading = stringResource(R.string.composer_loading)
    val description = when {
        editor == null -> loading
        text.isEmpty() -> stringResource(R.string.composer_empty_a11y)
        else -> stringResource(R.string.composer_text_a11y, text)
    }
    val state = selection?.let {
        if (it.isCollapsed) {
            stringResource(R.string.composer_cursor_a11y, it.focus, text.length)
        } else {
            stringResource(R.string.composer_selection_a11y, it.end - it.start)
        }
    }.orEmpty()

    LaunchedEffect(text.length, selection?.focus) {
        // Mantém o cursor visível quando ele está no fim do texto.
        if (selection != null && selection.focus == text.length) scroll.animateScrollTo(scroll.maxValue)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .border(2.dp, colors.outline, RoundedCornerShape(12.dp))
            .background(colors.surface, RoundedCornerShape(12.dp))
            .semantics(mergeDescendants = true) {
                contentDescription = description
                stateDescription = state
            }
            .verticalScroll(scroll)
            .padding(16.dp),
    ) {
        val display: AnnotatedString = if (text.isEmpty()) {
            AnnotatedString(if (editor == null) loading else placeholder)
        } else {
            buildAnnotatedString {
                append(text)
                if (selection != null && !selection.isCollapsed) {
                    addStyle(SpanStyle(background = colors.primaryContainer, color = colors.onPrimaryContainer), selection.start, selection.end)
                }
            }
        }
        BasicText(
            text = if (text.isEmpty()) buildAnnotatedString { withStyle(SpanStyle(color = colors.onSurfaceVariant)) { append(display) } } else display,
            style = MaterialTheme.typography.headlineMedium.copy(color = colors.onSurface),
            onTextLayout = { layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(text) {
                    detectTapGestures { position ->
                        val result = layout ?: return@detectTapGestures
                        if (text.isNotEmpty()) onTapOffset(result.getOffsetForPosition(position))
                    }
                }
                .drawWithContent {
                    drawContent()
                    val result = layout ?: return@drawWithContent
                    if (selection != null && selection.isCollapsed) {
                        val offset = if (text.isEmpty()) 0 else selection.focus.coerceIn(0, text.length)
                        val rect = result.getCursorRect(offset)
                        drawLine(
                            color = colors.primary,
                            start = Offset(rect.left, rect.top),
                            end = Offset(rect.left, rect.bottom),
                            strokeWidth = cursorWidth,
                        )
                    }
                },
        )
    }
}
