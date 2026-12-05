package br.com.capixalma.communication

import br.com.capixalma.core.domain.TextRange
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.prediction.LanguageLearner
import br.com.capixalma.core.domain.prediction.PredictionEngine
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionKind
import br.com.capixalma.core.domain.prediction.SuggestionSlots
import br.com.capixalma.core.domain.prediction.SuggestionSource
import br.com.capixalma.core.domain.settings.InputMode
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Motor previsível: sugere a próxima palavra de uma frase fixa + pontuação. */
private class ScriptEngine(private val words: List<String>) : PredictionEngine {
    var fail = false
    val requests = mutableListOf<PredictionRequest>()

    override suspend fun suggest(request: PredictionRequest): List<Suggestion> {
        requests += request
        if (fail) error("falha simulada")
        val count = request.text.trim().split(" ").count { it.isNotEmpty() }
        val range = TextRange(request.cursor, request.cursor)
        val next = words.drop(count).take(request.limit).map {
            Suggestion("w:$it", range, it, SuggestionSource.RULES, 1.0, request.revision)
        }
        val marks = listOf(".", "?").map { Suggestion("p:$it", range, it, SuggestionSource.RULES, if (it == "?") 0.9 else 0.1, request.revision, SuggestionKind.PUNCTUATION) }
        return next + marks
    }
}

private class FakeLearner : LanguageLearner {
    val learned = mutableListOf<String>()
    var forgotten = 0
    override suspend fun learn(text: String) { learned += text }
    override suspend fun forget() { forgotten++; learned.clear() }
    override suspend fun size(): Int = learned.size
}

@OptIn(ExperimentalCoroutinesApi::class)
class PredictionViewModelTest {
    private val speech = FakeSpeechEngine()
    private val settings = FakeSettingsRepository()
    private val engine = ScriptEngine(listOf("Você", "pode", "me ajudar"))
    private val learner = FakeLearner()
    private var now = 0L

    private fun TestScope.viewModel(): CommunicationViewModel {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        return CommunicationViewModel(
            FakeDraftRepository(), FakePhraseRepository(), settings, speech, SpeechRequestIssuer("t"), FakeAttention(),
            appScope = backgroundScope,
            clock = { now },
            prediction = engine,
            learner = learner,
            predictionDispatcher = dispatcher,
        )
    }

    private fun CommunicationViewModel.choose(text: String) {
        val index = state.value.prediction.slots.indexOfFirst { it?.text == text }
        assertTrue(index >= 0, "'$text' ausente: ${state.value.prediction.slots.map { it?.text }}")
        selectSlot(index)
    }

    /** Avança o relógio além da janela anti-repetição entre escolhas. */
    private fun later() { now += 1_000_000_000L }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `monta frase só com sugestões, sem falar nada`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals("Você", vm.state.value.prediction.slots[0]?.text)
        val initial = vm.state.value.prediction.slots.map { it?.text }
        vm.choose("Você"); later(); advanceUntilIdle()
        // "pode" e "me ajudar" já estavam visíveis e não mudaram de posição.
        val after = vm.state.value.prediction.slots.map { it?.text }
        assertEquals(initial.indexOf("pode"), after.indexOf("pode"))
        assertEquals(initial.indexOf("me ajudar"), after.indexOf("me ajudar"))
        vm.choose("pode"); later(); advanceUntilIdle()
        vm.choose("me ajudar"); later(); advanceUntilIdle()
        assertEquals("?", vm.state.value.prediction.recommendedMark)
        vm.insertPunctuation("?"); advanceUntilIdle()
        assertEquals("Você pode me ajudar? ", vm.state.value.editor!!.text)
        assertTrue(speech.spoken.isEmpty(), "escolher sugestão nunca fala")
    }

    @Test
    fun `grade tem tamanho fixo e posições vazias`() = runTest {
        settings.settings.value = UserSettings(suggestionCount = br.com.capixalma.core.domain.settings.SuggestionCount.FEW)
        val vm = viewModel()
        advanceUntilIdle()
        val slots = vm.state.value.prediction.slots
        assertEquals(6, slots.size)
        assertEquals(3, slots.count { it != null })
    }

    @Test
    fun `adaptador seleciona por id estável e repetição rápida é ignorada`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onInput(InputAction.Select(SuggestionSlots.targetId(0)))
        advanceUntilIdle()
        vm.onInput(InputAction.Select(SuggestionSlots.targetId(0))) // mesmo alvo, sem intervalo
        advanceUntilIdle()
        assertEquals("Você ", vm.state.value.editor!!.text)
    }

    @Test
    fun `trocar de modo preserva a composição e desfazer volta a escolha`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectSlot(0); later(); advanceUntilIdle()
        vm.setInputMode(InputMode.KEYBOARD); advanceUntilIdle()
        assertEquals(InputMode.KEYBOARD, vm.state.value.settings.inputMode)
        vm.type("x"); advanceUntilIdle()
        vm.setInputMode(InputMode.PREDICTIVE); advanceUntilIdle()
        assertEquals("Você x", vm.state.value.editor!!.text)
        vm.undo(); vm.undo()
        assertEquals("", vm.state.value.editor!!.text)
    }

    @Test
    fun `apagar tudo logo após uma escolha é ignorado`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectSlot(0); advanceUntilIdle()
        vm.clearAll()
        assertEquals("Você ", vm.state.value.editor!!.text)
        later()
        vm.clearAll()
        assertEquals("", vm.state.value.editor!!.text)
    }

    @Test
    fun `falha do motor não bloqueia a escrita`() = runTest {
        engine.fail = true
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.state.value.prediction.slots.all { it == null })
        vm.type("Oi")
        vm.speakDraft(InputAction.Speak)
        assertEquals(1, speech.spoken.size)
    }

    @Test
    fun `aprende só o que foi falado e só se ligado`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.type("Oi")
        vm.speakDraft(InputAction.Speak); advanceUntilIdle(); runCurrent()
        assertTrue(learner.learned.isEmpty(), "desligado por padrão")
        assertTrue(engine.requests.all { !it.context.usePersonal })

        settings.settings.value = settings.settings.value.copy(learningEnabled = true)
        advanceUntilIdle()
        vm.choose("pode"); later(); advanceUntilIdle()
        assertTrue(learner.learned.isEmpty(), "sugestão escolhida não ensina")
        vm.speakDraft(InputAction.Speak); advanceUntilIdle(); runCurrent()
        assertEquals(1, learner.learned.size)
        assertTrue(engine.requests.last().context.usePersonal)

        vm.forgetLearning(); advanceUntilIdle(); runCurrent()
        assertEquals(1, learner.forgotten)
        assertEquals(0, vm.state.value.learnedCount)
    }

    @Test
    fun `seleção ativa suspende sugestões`() = runTest {
        val vm = viewModel()
        vm.type("Oi tudo")
        vm.selectAll()
        advanceUntilIdle()
        assertTrue(vm.state.value.prediction.slots.all { it == null })
    }

    @Test
    fun `motor pronto depois do início recalcula as sugestões`() = runTest {
        val ready = kotlinx.coroutines.flow.MutableStateFlow(false)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val vm = CommunicationViewModel(
            FakeDraftRepository(), FakePhraseRepository(), settings, speech, SpeechRequestIssuer("t"), FakeAttention(),
            appScope = backgroundScope, clock = { now }, prediction = engine, predictionDispatcher = dispatcher, predictionReady = ready,
        )
        advanceUntilIdle()
        val before = engine.requests.size
        ready.value = true
        advanceUntilIdle()
        assertEquals(before + 1, engine.requests.size)
        assertEquals("Você", vm.state.value.prediction.slots[0]?.text)
    }
}
