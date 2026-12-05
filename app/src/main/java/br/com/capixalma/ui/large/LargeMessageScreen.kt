package br.com.capixalma.ui.large

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.capixalma.R
import br.com.capixalma.ui.components.BigButton
import br.com.capixalma.ui.components.Emphasis

/**
 * Mensagem ampliada para quem está perto: o maior tamanho de fonte que cabe.
 * "Virar" gira 180° para a pessoa do outro lado da mesa. Voltar não altera o texto.
 */
@Composable
fun LargeMessageScreen(
    text: String,
    onBack: () -> Unit,
    onSpeak: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var flipped by rememberSaveable { mutableStateOf(false) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(stringResource(R.string.back), onBack, Modifier.weight(1f), emphasis = Emphasis.PRIMARY)
                BigButton(stringResource(R.string.action_speak), onSpeak, Modifier.weight(1f), enabled = text.isNotBlank())
                BigButton(stringResource(R.string.large_flip), { flipped = !flipped }, Modifier.weight(1f))
            }
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().weight(1f).rotate(if (flipped) 180f else 0f),
                contentAlignment = Alignment.Center,
            ) {
                val display = text.ifBlank { stringResource(R.string.large_empty) }
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val maxW = constraints.maxWidth
                val maxH = constraints.maxHeight
                val size = remember(display, maxW, maxH, density) {
                    // Busca binária do maior tamanho (12–200sp) que cabe na área.
                    var low = 12f
                    var high = 200f
                    repeat(12) {
                        val mid = (low + high) / 2
                        val result = measurer.measure(
                            display,
                            TextStyle(fontSize = mid.sp, fontWeight = FontWeight.SemiBold),
                            constraints = Constraints(maxWidth = maxW),
                            density = density,
                        )
                        if (result.size.height <= maxH && !result.hasVisualOverflow) low = mid else high = mid
                    }
                    low
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = display,
                        style = TextStyle(fontSize = size.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
        }
    }
}
