package br.com.capixalma

import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.core.domain.prediction.SuggestionSlots
import br.com.capixalma.core.domain.settings.InputMode
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import br.com.capixalma.engine.prediction.CompositePredictionEngine
import br.com.capixalma.engine.prediction.RulePredictionEngine
import br.com.capixalma.engine.speech.SpeechStatus
import br.com.capixalma.ui.MainScreen
import br.com.capixalma.ui.theme.CapixalmaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Modo Sugestões com o motor real: compõe frases sem teclado e sem fala acidental. */
@RunWith(AndroidJUnit4::class)
class PredictiveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val speech = FakeSpeechEngine()
    private val settings = FakeSettingsRepository()
    private lateinit var viewModel: CommunicationViewModel

    @Before
    fun setUp() {
        val rules = RulePredictionEngine().also { it.warmUp() }
        viewModel = CommunicationViewModel(
            drafts = FakeDraftRepository(),
            phraseRepository = FakePhraseRepository(),
            settingsRepository = settings,
            speech = speech,
            issuer = SpeechRequestIssuer("teste"),
            attention = FakeAttention(),
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            prediction = CompositePredictionEngine(rules),
        )
        compose.enableAccessibilityChecks()
        compose.setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            CapixalmaTheme(settings = state.settings) {
                MainScreen(state, SpeechStatus.Ready("fake", "Motor de teste", "voz"), viewModel)
            }
        }
    }

    /** Escolhe a sugestão pelo texto, esperando o cálculo assíncrono. Pausa > janela anti-repetição. */
    private fun choose(text: String) {
        val matcher = hasText(text) and SLOT
        compose.waitUntil(3_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(matcher).performClick()
        compose.waitForIdle()
        Thread.sleep(300)
    }

    private fun mark(mark: String) {
        compose.onNodeWithTag("punctuation.$mark").performClick()
        compose.waitForIdle()
        Thread.sleep(300)
    }

    private fun text() = viewModel.state.value.editor!!.text

    @Test
    fun constroiExemplosDaEspecificacaoSemTecladoESemFalar() {
        listOf("Eu", "gostaria de", "beber", "um", "copo de água").forEach(::choose)
        mark(".")
        assertEquals("Eu gostaria de beber um copo de água. ", text())

        compose.onNodeWithText("Apagar tudo").performClick()
        compose.waitForIdle()
        listOf("Estou", "com", "dor", "na", "cabeça").forEach(::choose)
        mark(".")
        assertEquals("Estou com dor na cabeça. ", text())

        assertTrue(speech.spoken.isEmpty(), "nenhuma sugestão pode disparar fala")
        compose.onNodeWithText("Falar").performClick()
        compose.waitForIdle()
        assertEquals("Estou com dor na cabeça.", speech.spoken.single().text.trim())
    }

    @Test
    fun alternarTecladoPreservaComposicao() {
        choose("Você")
        compose.onNodeWithText("Teclado").performClick()
        compose.waitForIdle()
        assertEquals(InputMode.KEYBOARD, viewModel.state.value.settings.inputMode)
        compose.onNodeWithContentDescription("Texto: Você", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Espaço").assertIsDisplayed()
        compose.onNodeWithText("Sugestões").performClick()
        compose.waitForIdle()
        assertEquals("Você ", text())
        choose("pode")
        compose.onNodeWithText("Desfazer").performClick()
        compose.waitForIdle()
        assertEquals("Você ", text())
    }

    @Test
    fun alvosTemTamanhoMinimoEPosicaoFixa() {
        compose.waitUntil(3_000) { viewModel.state.value.prediction.revision >= 0 }
        compose.waitForIdle()
        val before = (0 until 12).map { bounds(compose.onNode(hasTestTag(SuggestionSlots.targetId(it)) or hasTestTag("${SuggestionSlots.targetId(it)}.empty"))) }
        before.forEach { assertTrue(it.height >= 48f * density() - 1 && it.width >= 48f * density() - 1, "alvo pequeno: $it") }
        choose("Eu")
        val after = (0 until 12).map { bounds(compose.onNode(hasTestTag(SuggestionSlots.targetId(it)) or hasTestTag("${SuggestionSlots.targetId(it)}.empty"))) }
        assertEquals(before, after, "posições dos alvos mudaram")
    }

    private fun density() = compose.density.density

    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot

    private companion object {
        val SLOT = androidx.compose.ui.test.SemanticsMatcher("slot de sugestão") { node ->
            node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }?.startsWith(SuggestionSlots.TARGET_PREFIX) == true
        }
    }
}
