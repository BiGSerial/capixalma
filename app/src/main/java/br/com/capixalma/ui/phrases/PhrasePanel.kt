package br.com.capixalma.ui.phrases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.capixalma.R
import br.com.capixalma.communication.CommunicationUiState
import br.com.capixalma.core.domain.phrases.Phrase
import br.com.capixalma.core.domain.phrases.PhraseCategory
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis
import br.com.capixalma.ui.theme.LocalTargetSize
import br.com.capixalma.ui.theme.MinTarget

/** Respostas imediatas: falam ao tocar (ação explícita) e não mexem no rascunho. */
@Composable
fun YesNoRow(onYes: () -> Unit, onNo: () -> Unit, modifier: Modifier = Modifier) {
    val yesA11y = stringResource(R.string.yes_a11y)
    val noA11y = stringResource(R.string.no_a11y)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BigButton(
            label = stringResource(R.string.yes),
            onClick = onYes,
            emphasis = Emphasis.SECONDARY,
            minHeight = LocalTargetSize.current + 16.dp,
            modifier = Modifier.weight(1f).semantics { contentDescription = yesA11y },
            icon = R.drawable.ic_yes,
        )
        BigButton(
            label = stringResource(R.string.no),
            onClick = onNo,
            emphasis = Emphasis.DANGER,
            minHeight = LocalTargetSize.current + 16.dp,
            modifier = Modifier.weight(1f).semantics { contentDescription = noA11y },
            icon = R.drawable.ic_no,
        )
    }
}

/**
 * Categorias sempre todas à vista, quebrando em linhas: nada de rolar de lado (quem usa caneta
 * capacitiva ou tem pouco movimento nem sempre consegue deslizar).
 */
@Composable
fun CategoryTabs(
    categories: List<PhraseCategory>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(CommunicationUiState.FAVORITES to stringResource(R.string.favorites)) + categories.map { it.id to it.name }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tabs.forEach { (id, name) ->
            FilterChip(
                selected = id == selectedId,
                onClick = { onSelect(id) },
                label = { Text(name, style = MaterialTheme.typography.titleMedium) },
                modifier = Modifier.heightIn(min = MinTarget),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}

/**
 * Frases em páginas do tamanho do espaço disponível, sem rolagem: quando não cabem todas,
 * a última linha vira "◀ Anteriores · 1 de 3 · Mais frases ▶" (botões grandes, que dão a volta
 * do fim para o começo). Trocar de categoria volta à primeira página.
 */
@Composable
fun PhraseGrid(
    phrases: List<Phrase>,
    tapSpeaks: Boolean,
    onPhrase: (Phrase) -> Unit,
    modifier: Modifier = Modifier,
    pageKey: Any? = null,
) {
    if (phrases.isEmpty()) {
        Text(
            text = stringResource(R.string.phrases_empty),
            style = MaterialTheme.typography.bodyLarge,
            modifier = modifier,
        )
        return
    }
    val actionA11y = stringResource(if (tapSpeaks) R.string.phrase_speak_a11y else R.string.phrase_insert_a11y)
    val cellHeight = maxOf(LocalTargetSize.current, MinTarget)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = maxOf(1, (maxWidth / PHRASE_MIN_WIDTH).toInt())
        val rows = maxOf(1, ((maxHeight + GAP) / (cellHeight + GAP)).toInt())
        val paged = phrases.size > rows * columns && rows > 1
        val perPage = if (paged) (rows - 1) * columns else rows * columns
        val pages = (phrases.size + perPage - 1) / perPage
        var page by rememberSaveable(pageKey) { mutableIntStateOf(0) }
        if (page >= pages) page = 0
        val visible = phrases.drop(page * perPage).take(perPage)
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            for (row in 0 until (perPage + columns - 1) / columns) {
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    for (column in 0 until columns) {
                        val phrase = visible.getOrNull(row * columns + column)
                        val cell = Modifier.weight(1f).height(cellHeight)
                        if (phrase != null) {
                            BigButton(
                                label = phrase.text,
                                onClick = { onPhrase(phrase) },
                                minHeight = cellHeight,
                                modifier = cell.semantics { contentDescription = "${phrase.text}. $actionA11y" },
                            )
                        } else {
                            Spacer(cell)
                        }
                    }
                }
            }
            if (paged) {
                Row(horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.CenterVertically) {
                    BigButton(
                        label = stringResource(R.string.phrases_previous),
                        onClick = { page = (page - 1 + pages) % pages },
                        minHeight = cellHeight,
                        icon = R.drawable.ic_prev,
                        modifier = Modifier.weight(1f).height(cellHeight),
                    )
                    Text(
                        text = stringResource(R.string.phrases_page, page + 1, pages),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    BigButton(
                        label = stringResource(R.string.phrases_next),
                        onClick = { page = (page + 1) % pages },
                        minHeight = cellHeight,
                        icon = R.drawable.ic_next,
                        modifier = Modifier.weight(1f).height(cellHeight),
                    )
                }
            }
        }
    }
}

private val PHRASE_MIN_WIDTH = 200.dp
private val GAP = 8.dp

@Composable
fun PhrasePanel(
    state: CommunicationUiState,
    onYes: () -> Unit,
    onNo: () -> Unit,
    onSelectCategory: (Long) -> Unit,
    onPhrase: (Phrase) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        YesNoRow(onYes = onYes, onNo = onNo)
        CategoryTabs(state.categories, state.selectedCategoryId, onSelectCategory)
        PhraseGrid(
            phrases = state.visiblePhrases,
            tapSpeaks = state.settings.phraseTapSpeaks,
            onPhrase = onPhrase,
            modifier = Modifier.weight(1f),
            pageKey = state.selectedCategoryId,
        )
    }
}
