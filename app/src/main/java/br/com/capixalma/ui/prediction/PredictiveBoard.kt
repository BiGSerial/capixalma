package br.com.capixalma.ui.prediction

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.capixalma.R
import br.com.capixalma.communication.PredictionUi
import br.com.capixalma.core.domain.prediction.EngineActivity
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionSlots
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis
import br.com.capixalma.ui.theme.MinTarget
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** Ordem fixa da linha de pontuação. */
val PUNCTUATION_MARKS: List<String> = listOf(".", "?", "!", ",")

/**
 * Grade de sugestões com posições fixas (ADR 0008):
 * - [columns] × linhas; posições vazias mantêm o espaço (os alvos não se movem);
 * - cada alvo tem id estável `prediction.slot.N` (para switch/olhar e testes);
 * - escolher só acrescenta texto; nunca fala.
 */
@Composable
fun SuggestionGrid(
    prediction: PredictionUi,
    slotCount: Int,
    columns: Int,
    cellHeight: Dp,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = (slotCount + columns - 1) / columns
    val gridLabel = stringResource(R.string.prediction_grid)
    Column(
        modifier = modifier.semantics {
            contentDescription = gridLabel
            collectionInfo = CollectionInfo(rowCount = rows, columnCount = columns)
        },
        verticalArrangement = Arrangement.spacedBy(GAP),
    ) {
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                for (column in 0 until columns) {
                    val index = row * columns + column
                    val suggestion = prediction.slots.getOrNull(index)
                    val cell = Modifier.weight(1f).fillMaxHeight().heightIn(min = cellHeight)
                    if (index < slotCount && suggestion != null) {
                        SuggestionButton(suggestion, index, { onSelect(index) }, cell)
                    } else if (index < slotCount && prediction.aiPending && index >= prediction.connectorRow) {
                        // A IA está criando uma sugestão para esta posição.
                        AiThinkingCell(cell.semantics { testTag = "${SuggestionSlots.targetId(index)}.ai" })
                    } else {
                        // Posição vazia: ocupa o mesmo espaço e não recebe foco.
                        Box(cell.semantics { testTag = "${SuggestionSlots.targetId(index)}.empty" })
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionButton(suggestion: Suggestion, index: Int, onClick: () -> Unit, modifier: Modifier) {
    val description = stringResource(R.string.prediction_suggestion_a11y, suggestion.text)
    BigButton(
        label = suggestion.text,
        onClick = onClick,
        modifier = modifier.semantics {
            testTag = SuggestionSlots.targetId(index)
            contentDescription = description
        },
        emphasis = Emphasis.NEUTRAL,
    )
}

/** Linha fixa de pontuação; a mais provável aparece destacada, sem mudar de posição. */
@Composable
fun PunctuationRow(recommended: String?, enabled: Boolean, onMark: (String) -> Unit, modifier: Modifier = Modifier, height: Dp = MinTarget) {
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
        PUNCTUATION_MARKS.forEach { mark ->
            val name = stringResource(markName(mark))
            val description = if (mark == recommended) stringResource(R.string.prediction_mark_recommended, name) else name
            BigButton(
                label = mark,
                onClick = { onMark(mark) },
                modifier = Modifier.weight(1f).fillMaxHeight().semantics {
                    contentDescription = description
                    testTag = "punctuation.$mark"
                },
                emphasis = if (mark == recommended) Emphasis.SECONDARY else Emphasis.NEUTRAL,
                enabled = enabled,
                minHeight = height,
            )
        }
    }
}

private fun markName(mark: String): Int = when (mark) {
    "." -> R.string.mark_period
    "?" -> R.string.mark_question
    "!" -> R.string.mark_exclamation
    else -> R.string.mark_comma
}

/** Faixa compacta de sugestões sobre o teclado (modo teclado). */
@Composable
fun SuggestionStrip(suggestions: List<Suggestion>, count: Int, height: Dp, onSelect: (Suggestion) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
        for (i in 0 until count) {
            val suggestion = suggestions.getOrNull(i)
            val cell = Modifier.weight(1f).fillMaxHeight().heightIn(min = height)
            if (suggestion != null) {
                val description = stringResource(R.string.prediction_suggestion_a11y, suggestion.text)
                BigButton(
                    label = suggestion.text,
                    onClick = { onSelect(suggestion) },
                    modifier = cell.semantics {
                        contentDescription = description
                        testTag = "strip.$i"
                    },
                    minHeight = height,
                )
            } else {
                Box(cell)
            }
        }
    }
}

private val GAP = 6.dp

/** Robô animado (balança e pulsa) numa posição que a IA ainda está preenchendo. */
@Composable
private fun AiThinkingCell(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "ai")
    val lift by transition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(tween(450, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "lift",
    )
    val glow by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "glow",
    )
    val label = stringResource(R.string.ai_creating)
    Box(
        modifier = modifier
            .border(2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_robot),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = glow),
            modifier = Modifier.size(36.dp).graphicsLayer { translationY = lift * density },
        )
    }
}

/**
 * Contador discreto do protótipo de IA (tokens do contexto e gerados, tempo). Tamanho fixo:
 * não acompanha o ajuste "Tamanho do texto", que é para a interface de uso da pessoa.
 * Não é região viva: o leitor de tela não anuncia cada atualização.
 */
@Composable
fun AiActivityLine(activity: StateFlow<EngineActivity>, modifier: Modifier = Modifier) {
    val a by activity.collectAsState()
    val seconds = String.format(Locale.ROOT, "%.1f", a.millis / 1000.0).replace('.', ',')
    val text = when {
        !a.started -> stringResource(R.string.ai_idle)
        a.running && a.contextDone < a.contextTokens -> stringResource(R.string.ai_reading, a.contextDone, a.contextTokens, seconds)
        a.running -> stringResource(R.string.ai_thinking, a.totalTokens, a.contextDone, a.generatedTokens, seconds)
        a.interrupted -> stringResource(R.string.ai_interrupted, a.totalTokens, seconds)
        else -> stringResource(R.string.ai_done, a.totalTokens, a.contextDone, a.generatedTokens, seconds)
    }
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1f)) {
        Text(
            text = text,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1,
            modifier = modifier.semantics { testTag = "ai.activity" },
        )
    }
}
