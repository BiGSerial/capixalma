package br.com.capixalma.ui.keyboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.capixalma.R

enum class Layer { LETTERS, ACCENTS, SYMBOLS }

enum class Shift { OFF, ONCE, LOCKED }

/** Tecla especial ou caractere. Os layouts são fixos: nada se reorganiza sozinho. */
sealed interface KeySpec {
    val weight: Float

    data class Char(val value: String, override val weight: Float = 1f) : KeySpec

    data class Special(val action: SpecialKey, override val weight: Float = 1.5f) : KeySpec
}

enum class SpecialKey { SHIFT, BACKSPACE, SPACE, TO_LETTERS, TO_ACCENTS, TO_SYMBOLS }

private fun chars(vararg values: String) = values.map { KeySpec.Char(it) }

internal val LETTER_ROWS: List<List<KeySpec>> = listOf(
    chars("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
    chars("a", "s", "d", "f", "g", "h", "j", "k", "l", "ç"),
    listOf(KeySpec.Special(SpecialKey.SHIFT)) + chars("z", "x", "c", "v", "b", "n", "m") + KeySpec.Special(SpecialKey.BACKSPACE),
)

internal val ACCENT_ROWS: List<List<KeySpec>> = listOf(
    chars("á", "â", "ã", "à", "é", "ê", "í"),
    chars("ó", "ô", "õ", "ú", "ü", "ç"),
    listOf(KeySpec.Special(SpecialKey.SHIFT)) + chars("ñ", "ª", "º") + KeySpec.Special(SpecialKey.BACKSPACE),
)

internal val SYMBOL_ROWS: List<List<KeySpec>> = listOf(
    chars("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
    chars("-", "/", ":", ";", "(", ")", "R$", "@", "\"", "'"),
    chars("!", "%", "+", "=", "*", "#", "&") + KeySpec.Special(SpecialKey.BACKSPACE),
)

private fun bottomRow(layer: Layer): List<KeySpec> = listOf(
    KeySpec.Special(if (layer == Layer.SYMBOLS) SpecialKey.TO_LETTERS else SpecialKey.TO_SYMBOLS),
    KeySpec.Special(if (layer == Layer.ACCENTS) SpecialKey.TO_LETTERS else SpecialKey.TO_ACCENTS),
    KeySpec.Char(","),
    KeySpec.Special(SpecialKey.SPACE, weight = 4f),
    KeySpec.Char("."),
    KeySpec.Char("?"),
)

/**
 * Teclado próprio pt-BR. [autoCapitalize] indica início de frase: as letras
 * aparecem maiúsculas sem o usuário apertar Shift.
 */
@Composable
fun CapixalmaKeyboard(
    keyHeight: Dp,
    autoCapitalize: Boolean,
    onText: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var layer by rememberSaveable { mutableStateOf(Layer.LETTERS) }
    var shift by rememberSaveable { mutableStateOf(Shift.OFF) }
    val upper = shift != Shift.OFF || (autoCapitalize && layer != Layer.SYMBOLS)
    val rows = when (layer) {
        Layer.LETTERS -> LETTER_ROWS
        Layer.ACCENTS -> ACCENT_ROWS
        Layer.SYMBOLS -> SYMBOL_ROWS
    } + listOf(bottomRow(layer))

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KEY_GAP)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(keyHeight),
                horizontalArrangement = Arrangement.spacedBy(KEY_GAP),
            ) {
                row.forEach { key ->
                    val keyModifier = Modifier.weight(key.weight).fillMaxSize()
                    when (key) {
                        is KeySpec.Char -> {
                            val value = if (upper) key.value.uppercase() else key.value
                            Key(
                                label = value,
                                description = describeChar(value),
                                modifier = keyModifier,
                                onClick = {
                                    onText(value)
                                    if (shift == Shift.ONCE) shift = Shift.OFF
                                },
                            )
                        }
                        is KeySpec.Special -> {
                            val (label, description) = specialLabels(key.action, shift)
                            Key(
                                label = label,
                                description = description,
                                modifier = keyModifier,
                                highlighted = key.action == SpecialKey.SHIFT && shift != Shift.OFF,
                                onClick = {
                                    when (key.action) {
                                        SpecialKey.SHIFT -> shift = when (shift) {
                                            Shift.OFF -> Shift.ONCE
                                            Shift.ONCE -> Shift.LOCKED
                                            Shift.LOCKED -> Shift.OFF
                                        }
                                        SpecialKey.BACKSPACE -> onBackspace()
                                        SpecialKey.SPACE -> onText(" ")
                                        SpecialKey.TO_LETTERS -> layer = Layer.LETTERS
                                        SpecialKey.TO_ACCENTS -> layer = Layer.ACCENTS
                                        SpecialKey.TO_SYMBOLS -> layer = Layer.SYMBOLS
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun specialLabels(action: SpecialKey, shift: Shift): Pair<String, String> = when (action) {
    SpecialKey.SHIFT -> stringResource(R.string.key_shift) to stringResource(
        when (shift) {
            Shift.OFF -> R.string.key_shift_off_a11y
            Shift.ONCE -> R.string.key_shift_once_a11y
            Shift.LOCKED -> R.string.key_shift_locked_a11y
        },
    )
    SpecialKey.BACKSPACE -> stringResource(R.string.key_backspace) to stringResource(R.string.key_backspace_a11y)
    SpecialKey.SPACE -> stringResource(R.string.key_space) to stringResource(R.string.key_space)
    SpecialKey.TO_LETTERS -> stringResource(R.string.key_letters) to stringResource(R.string.key_letters_a11y)
    SpecialKey.TO_ACCENTS -> stringResource(R.string.key_accents) to stringResource(R.string.key_accents_a11y)
    SpecialKey.TO_SYMBOLS -> stringResource(R.string.key_symbols) to stringResource(R.string.key_symbols_a11y)
}

@Composable
private fun describeChar(value: String): String = when (value) {
    "," -> stringResource(R.string.key_comma_a11y)
    "." -> stringResource(R.string.key_period_a11y)
    "?" -> stringResource(R.string.key_question_a11y)
    "!" -> stringResource(R.string.key_exclamation_a11y)
    else -> value
}

@Composable
private fun Key(
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.semantics {
            contentDescription = description
            role = Role.Button
        },
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) colors.primary else colors.surfaceVariant,
        contentColor = if (highlighted) colors.onPrimary else colors.onSurfaceVariant,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(2.dp)) {
            Text(text = label, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/** Espaço entre teclas: reduz toques acidentais na tecla vizinha. */
val KEY_GAP: Dp = 6.dp
