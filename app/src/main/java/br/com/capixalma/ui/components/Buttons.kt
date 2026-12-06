package br.com.capixalma.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.capixalma.ui.theme.LocalTargetSize
import br.com.capixalma.ui.theme.MinTarget

enum class Emphasis { PRIMARY, SECONDARY, DANGER, NEUTRAL }

/**
 * Botão com altura mínima do alvo configurado e rótulo em texto (sem depender
 * só de ícone ou cor). [icon] (drawable vetorial) ajuda a reconhecer a função de relance;
 * o rótulo continua visível e é o que o TalkBack lê.
 */
@Composable
fun BigButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: Emphasis = Emphasis.NEUTRAL,
    enabled: Boolean = true,
    minHeight: Dp = LocalTargetSize.current,
    icon: Int? = null,
    /** Só o ícone, para botões estreitos; o rótulo continua sendo o nome lido pelo leitor de tela. */
    iconOnly: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val padding = PaddingValues(horizontal = if (iconOnly) 4.dp else 12.dp, vertical = 4.dp)
    val heightModifier = modifier.heightIn(min = maxOf(minHeight, MinTarget))
    val content: @Composable RowScope.() -> Unit = if (iconOnly && icon != null) {
        { Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(ICON_SIZE + 4.dp)) }
    } else {
        {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(ICON_SIZE))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        }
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

private val ICON_SIZE = 30.dp
