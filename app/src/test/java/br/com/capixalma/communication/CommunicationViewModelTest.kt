package br.com.capixalma.communication

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.editor.StoredDraft
import br.com.capixalma.core.domain.editor.TextSelection
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.core.domain.speech.SpeechEvent
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CommunicationViewModelTest {
    private val drafts = FakeDraftRepository()
    private val phrases = FakePhraseRepository()
    private val settings = FakeSettingsRepository()
    private val speech = FakeSpeechEngine()
    private val attention = FakeAttention()

    private fun TestScope.viewModel(): CommunicationViewModel {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        return CommunicationViewModel(drafts, phrases, settings, speech, SpeechRequestIssuer("t"), attention, appScope = backgroundScope)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `restaura rascunho salvo com seleção`() = runTest {
        drafts.stored = StoredDraft(Draft("Quero água", revision = 12), TextSelection.cursor(5))

        val editor = viewModel().state.value.editor!!

        assertEquals("Quero água", editor.text)
        assertEquals(12, editor.revision)
        assertEquals(5, editor.selection.focus)
    }

    @Test
    fun `grava o rascunho com debounce somente com a revisão mais recente`() = runTest {
        val vm = viewModel()
        vm.type("O")
        vm.type("i")
        advanceTimeBy(CommunicationViewModel.SAVE_DEBOUNCE_MS / 2)
        assertTrue(drafts.saves.isEmpty())

        advanceTimeBy(CommunicationViewModel.SAVE_DEBOUNCE_MS)

        assertEquals(listOf("Oi"), drafts.saves.map { it.draft.text })
        assertEquals(2, drafts.stored?.draft?.revision)
    }

    @Test
    fun `flush grava imediatamente`() = runTest {
        val vm = viewModel()
        vm.type("a")
        vm.flush()
        runCurrent()

        assertEquals("a", drafts.stored?.draft?.text)
    }

    @Test
    fun `falar mantém o texto e repetição gera ids distintos`() = runTest {
        val vm = viewModel()
        vm.type("sim")

        vm.speakDraft(InputAction.Speak)
        vm.speakDraft(InputAction.Speak)

        assertEquals(listOf("sim", "sim"), speech.spoken.map { it.text })
        assertNotEquals(speech.spoken[0].id, speech.spoken[1].id)
        assertEquals("sim", vm.state.value.editor?.text)
    }

    @Test
    fun `rascunho vazio não fala`() = runTest {
        val vm = viewModel()

        vm.speakDraft(InputAction.Speak)

        assertTrue(speech.spoken.isEmpty())
    }

    @Test
    fun `sim e não falam sem alterar o rascunho`() = runTest {
        val vm = viewModel()
        vm.type("x")

        vm.speakText("Sim", InputAction.Speak)

        assertEquals("Sim", speech.spoken.single().text)
        assertEquals("x", vm.state.value.editor?.text)
    }

    @Test
    fun `falha de voz preserva o texto e marca falha`() = runTest {
        val vm = viewModel()
        vm.type("oi")
        vm.speakDraft(InputAction.Speak)
        val id = speech.spoken.single().id

        speech.events.emit(SpeechEvent.Failed(id, "unavailable"))

        assertTrue(vm.state.value.speech.failed)
        assertFalse(vm.state.value.speech.speaking)
        assertEquals("oi", vm.state.value.editor?.text)
    }

    @Test
    fun `eventos de fala antiga não alteram o estado atual`() = runTest {
        val vm = viewModel()
        vm.speakText("um", InputAction.Speak)
        val old = speech.spoken.single().id
        vm.speakText("dois", InputAction.Speak)

        speech.events.emit(SpeechEvent.Completed(old))

        assertTrue(vm.state.value.speech.speaking)
    }

    @Test
    fun `frase é inserida no cursor por padrão sem falar`() = runTest {
        val vm = viewModel()
        vm.type("A")
        vm.type(",")

        vm.usePhrase(phrases.phrases.value.first())

        assertEquals("A, Oi, tudo bem?", vm.state.value.editor?.text)
        assertTrue(speech.spoken.isEmpty())
    }

    @Test
    fun `frase fala ao tocar somente quando o usuário ativou`() = runTest {
        settings.settings.value = UserSettings(phraseTapSpeaks = true)
        val vm = viewModel()

        vm.usePhrase(phrases.phrases.value.first())

        assertEquals("Oi, tudo bem?", speech.spoken.single().text)
        assertEquals("", vm.state.value.editor?.text)
    }

    @Test
    fun `apagar tudo exige confirmação e pode ser desfeito`() = runTest {
        val vm = viewModel()
        vm.type("x")

        vm.requestClear()
        assertTrue(vm.state.value.confirmClear)
        assertEquals("x", vm.state.value.editor?.text)

        vm.confirmClear(true)
        assertEquals("", vm.state.value.editor?.text)
        vm.undo()
        assertEquals("x", vm.state.value.editor?.text)
    }

    @Test
    fun `sem favoritas abre a primeira categoria`() = runTest {
        val vm = viewModel()

        assertEquals(1, vm.state.value.selectedCategoryId)
        assertEquals(1, vm.state.value.visiblePhrases.size)
    }

    @Test
    fun `chamada de atenção para sozinha após o tempo máximo`() = runTest {
        val vm = viewModel()
        vm.startAttention()
        assertTrue(attention.playing)
        assertTrue(vm.state.value.attentionActive)

        advanceTimeBy(CommunicationViewModel.ATTENTION_MAX_MS + 1)

        assertFalse(attention.playing)
        assertFalse(vm.state.value.attentionActive)
    }

    @Test
    fun `entrada inválida de frase é ignorada sem derrubar o app`() = runTest {
        val vm = viewModel()

        vm.addCategory("   ")

        assertEquals(1, phrases.categories.value.size)
    }

    @Test
    fun `salvar texto atual como frase`() = runTest {
        val vm = viewModel()
        vm.type("Quero sair")

        vm.saveDraftAsPhrase(1)

        assertTrue(phrases.phrases.value.any { it.text == "Quero sair" && it.categoryId == 1L })
    }
}
