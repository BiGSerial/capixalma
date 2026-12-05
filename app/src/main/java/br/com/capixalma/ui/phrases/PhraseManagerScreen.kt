package br.com.capixalma.ui.phrases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.capixalma.R
import br.com.capixalma.communication.CommunicationUiState
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.core.domain.phrases.Phrase
import br.com.capixalma.core.domain.phrases.PhraseRules
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis
import br.com.capixalma.ui.theme.MinTarget

/** Diálogos abertos na gestão de frases. */
private sealed interface PhraseDialog {
    data class EditPhrase(val phrase: Phrase?) : PhraseDialog
    data class DeletePhrase(val phrase: Phrase) : PhraseDialog
    data object AddCategory : PhraseDialog
    data object RenameCategory : PhraseDialog
    data object DeleteCategory : PhraseDialog
}

/**
 * Edição de frases, categorias e favoritas (pensada para o cuidador). Exclusões
 * sempre pedem confirmação. O compositor e seu texto não são afetados.
 */
@Composable
fun PhraseManagerScreen(state: CommunicationUiState, viewModel: CommunicationViewModel, onBack: () -> Unit) {
    var dialog by rememberSaveable(stateSaver = DialogSaver) { mutableStateOf<PhraseDialog?>(null) }
    val selectedCategory = state.categories.firstOrNull { it.id == state.selectedCategoryId }
    val draftText = state.editor?.text.orEmpty()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                BigButton(stringResource(R.string.back), onBack, Modifier.weight(1f), emphasis = Emphasis.PRIMARY)
                Text(
                    stringResource(R.string.phrases_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(2f).semantics { heading() },
                )
            }
            CategoryTabs(state.categories, state.selectedCategoryId, viewModel::selectCategory)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(stringResource(R.string.category_add), { dialog = PhraseDialog.AddCategory }, Modifier.weight(1f))
                BigButton(
                    stringResource(R.string.category_rename),
                    { dialog = PhraseDialog.RenameCategory },
                    Modifier.weight(1f),
                    enabled = selectedCategory != null,
                )
                BigButton(
                    stringResource(R.string.category_delete),
                    { dialog = PhraseDialog.DeleteCategory },
                    Modifier.weight(1f),
                    enabled = selectedCategory != null,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(
                    stringResource(R.string.phrase_add),
                    { dialog = PhraseDialog.EditPhrase(null) },
                    Modifier.weight(1f),
                    emphasis = Emphasis.SECONDARY,
                    enabled = selectedCategory != null,
                )
                BigButton(
                    stringResource(R.string.phrase_save_draft),
                    { selectedCategory?.let { viewModel.saveDraftAsPhrase(it.id) } },
                    Modifier.weight(1f),
                    enabled = selectedCategory != null && draftText.isNotBlank(),
                )
            }
            if (selectedCategory == null) {
                Text(stringResource(R.string.phrases_pick_category), style = MaterialTheme.typography.bodyLarge)
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(state.visiblePhrases, key = { it.id }) { phrase ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = MinTarget),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(phrase.text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        BigButton(
                            stringResource(if (phrase.favorite) R.string.phrase_unfavorite else R.string.phrase_favorite),
                            { viewModel.setFavorite(phrase.id, !phrase.favorite) },
                            minHeight = MinTarget,
                        )
                        BigButton(stringResource(R.string.edit), { dialog = PhraseDialog.EditPhrase(phrase) }, minHeight = MinTarget)
                        BigButton(
                            stringResource(R.string.delete),
                            { dialog = PhraseDialog.DeletePhrase(phrase) },
                            emphasis = Emphasis.DANGER,
                            minHeight = MinTarget,
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    when (val current = dialog) {
        null -> Unit
        is PhraseDialog.EditPhrase -> TextInputDialog(
            title = stringResource(if (current.phrase == null) R.string.phrase_add else R.string.phrase_edit_title),
            initial = current.phrase?.text.orEmpty(),
            maxLength = PhraseRules.MAX_PHRASE_LENGTH,
            onDismiss = { dialog = null },
            onConfirm = { text ->
                if (current.phrase == null) {
                    selectedCategory?.let { viewModel.addPhrase(it.id, text) }
                } else {
                    viewModel.updatePhrase(current.phrase.id, text)
                }
                dialog = null
            },
        )
        is PhraseDialog.DeletePhrase -> ConfirmDialog(
            title = stringResource(R.string.phrase_delete_title),
            text = current.phrase.text,
            onDismiss = { dialog = null },
            onConfirm = {
                viewModel.deletePhrase(current.phrase.id)
                dialog = null
            },
        )
        PhraseDialog.AddCategory -> TextInputDialog(
            title = stringResource(R.string.category_add),
            initial = "",
            maxLength = PhraseRules.MAX_CATEGORY_LENGTH,
            onDismiss = { dialog = null },
            onConfirm = {
                viewModel.addCategory(it)
                dialog = null
            },
        )
        PhraseDialog.RenameCategory -> TextInputDialog(
            title = stringResource(R.string.category_rename),
            initial = selectedCategory?.name.orEmpty(),
            maxLength = PhraseRules.MAX_CATEGORY_LENGTH,
            onDismiss = { dialog = null },
            onConfirm = { name ->
                selectedCategory?.let { viewModel.renameCategory(it.id, name) }
                dialog = null
            },
        )
        PhraseDialog.DeleteCategory -> ConfirmDialog(
            title = stringResource(R.string.category_delete_title),
            text = stringResource(
                R.string.category_delete_text,
                selectedCategory?.name.orEmpty(),
                state.visiblePhrases.size,
            ),
            onDismiss = { dialog = null },
            onConfirm = {
                selectedCategory?.let { viewModel.deleteCategory(it.id) }
                dialog = null
            },
        )
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    maxLength: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    val valid = PhraseRules.normalize(value, maxLength) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { if (it.length <= maxLength) value = it },
                textStyle = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }, enabled = valid, modifier = Modifier.heightIn(min = MinTarget)) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = MinTarget)) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = MinTarget)) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = MinTarget)) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Diálogos não sobrevivem à recriação com dados de frase: fecham, sem perda (nada foi salvo ainda). */
private val DialogSaver = androidx.compose.runtime.saveable.Saver<PhraseDialog?, String>(
    save = { dialog ->
        when (dialog) {
            PhraseDialog.AddCategory -> "add_category"
            PhraseDialog.RenameCategory -> "rename_category"
            PhraseDialog.DeleteCategory -> "delete_category"
            else -> ""
        }
    },
    restore = { value ->
        when (value) {
            "add_category" -> PhraseDialog.AddCategory
            "rename_category" -> PhraseDialog.RenameCategory
            "delete_category" -> PhraseDialog.DeleteCategory
            else -> null
        }
    },
)
