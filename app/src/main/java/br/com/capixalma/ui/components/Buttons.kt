package br.com.capixalma.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.capixalma.ui.theme.LocalTargetSize
import br.com.capixalma.ui.theme.MinTarget

enum class Emphasis { PRIMARY, SECONDARY, DANGER, NEUTRAL }

/**
 * Botão com altura mínima do alvo configurado e rótulo em texto (sem depender
 * só de ícone ou cor). [description] substitui o rótulo para o TalkBack, se necessário.
 */
@Composable
fun BigButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: Emphasis = Emphasis.NEUTRAL,
    enabled: Boolean = true,
    minHeight: Dp = LocalTargetSize.current,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    val heightModifier = modifier.heightIn(min = maxOf(minHeight, MinTarget))
    val content: @Composable RowScope.() -> Unit = {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    when (emphasis) {
        Emphasis.NEUTRAL -> OutlinedButton(
            onClick = onClick,
            modifier = heightModifier,
            enabled = enabled,
            shape = shape,
            contentPadding = padding,
            border = BorderStroke(2.dp, if (enabled) colors.outline else colors.outline.copy(alpha = 0.4f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
            content = content,
        )
        else -> {
            val (container, onContainer) = when (emphasis) {
                Emphasis.PRIMARY -> colors.primary to colors.onPrimary
                Emphasis.SECONDARY -> colors.secondary to colors.onSecondary
                Emphasis.DANGER -> colors.tertiary to colors.onTertiary
                Emphasis.NEUTRAL -> Color.Unspecified to Color.Unspecified
            }
            Button(
                onClick = onClick,
                modifier = heightModifier,
                enabled = enabled,
                shape = shape,
                contentPadding = padding,
                colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = onContainer),
                content = content,
            )
        }
    }
}
