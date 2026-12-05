package br.com.capixalma

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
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

/** Fluxos principais da tela de comunicação, com fakes e checagens de acessibilidade (ATF). */
@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val speech = FakeSpeechEngine()
    private val phrases = FakePhraseRepository()
    private lateinit var viewModel: CommunicationViewModel

    @Before
    fun setUp() {
        viewModel = CommunicationViewModel(
            drafts = FakeDraftRepository(),
            phraseRepository = phrases,
            settingsRepository = FakeSettingsRepository(),
            speech = speech,
            issuer = SpeechRequestIssuer("teste"),
            attention = FakeAttention(),
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        compose.enableAccessibilityChecks()
        compose.setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            CapixalmaTheme(settings = state.settings) {
                MainScreen(state, SpeechStatus.Ready("fake", "Motor de teste", "voz"), viewModel)
            }
        }
    }

    private fun tapKey(label: String) = compose.onNode(hasContentDescription(label, ignoreCase = false)).performClick()

    @Test
    fun digitarNoTecladoEFalarMantemTexto() {
        tapKey("O")
        tapKey("i")
        compose.onNodeWithContentDescription("Texto: Oi").assertIsDisplayed()

        compose.onNodeWithText("Falar").performClick()
        compose.waitForIdle()

        assertEquals("Oi", speech.spoken.single().text)
        compose.onNodeWithContentDescription("Texto: Oi").assertIsDisplayed()
    }

    @Test
    fun simFalaSemAlterarRascunho() {
        compose.onNodeWithContentDescription("Falar sim").performClick()
        compose.waitForIdle()

        assertEquals("Sim", speech.spoken.single().text)
        compose.onNodeWithContentDescription("Área de texto vazia").assertIsDisplayed()
    }

    @Test
    fun fraseInsereNoTexto() {
        compose.onNodeWithContentDescription("Oi, tudo bem?. Toque para inserir no texto").performClick()

        compose.onNodeWithContentDescription("Texto: Oi, tudo bem?").assertIsDisplayed()
        assertTrue(speech.spoken.isEmpty())
    }

    @Test
    fun apagarTudoPedeConfirmacaoEDesfazRecupera() {
        tapKey("A")
        compose.onNodeWithText("Apagar tudo").performClick()
        compose.onNodeWithText("Apagar todo o texto?").assertIsDisplayed()
        compose.onNode(hasText("Apagar") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithContentDescription("Área de texto vazia").assertIsDisplayed()

        compose.onNodeWithText("Desfazer").performClick()
        compose.onNodeWithContentDescription("Texto: A").assertIsDisplayed()
    }

    @Test
    fun acentosENumeros() {
        tapKey("Mostrar acentos")
        tapKey("Á")
        tapKey("Mostrar números e pontuação")
        tapKey("1")
        tapKey("ponto de interrogação")

        compose.onNodeWithContentDescription("Texto: Á1?").assertIsDisplayed()
    }
}
