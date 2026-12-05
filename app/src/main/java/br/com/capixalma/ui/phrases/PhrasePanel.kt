package br.com.capixalma.ui.phrases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
        )
        BigButton(
            label = stringResource(R.string.no),
            onClick = onNo,
            emphasis = Emphasis.DANGER,
            minHeight = LocalTargetSize.current + 16.dp,
            modifier = Modifier.weight(1f).semantics { contentDescription = noA11y },
        )
    }
}

@Composable
fun CategoryTabs(
    categories: List<PhraseCategory>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(CommunicationUiState.FAVORITES to stringResource(R.string.favorites)) + categories.map { it.id to it.name }
    LazyRow(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, key = { it.first }) { (id, name) ->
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

@Composable
fun PhraseGrid(
    phrases: List<Phrase>,
    tapSpeaks: Boolean,
    onPhrase: (Phrase) -> Unit,
    modifier: Modifier = Modifier,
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
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 200.dp),
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(phrases, key = { it.id }) { phrase ->
            BigButton(
                label = phrase.text,
                onClick = { onPhrase(phrase) },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "${phrase.text}. $actionA11y" },
            )
        }
    }
}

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
        )
    }
}
