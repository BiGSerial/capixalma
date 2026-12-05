package br.com.capixalma.communication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.capixalma.attention.AttentionSignal
import br.com.capixalma.core.domain.editor.CursorMove
import br.com.capixalma.core.domain.editor.DraftRepository
import br.com.capixalma.core.domain.editor.EditorState
import br.com.capixalma.core.domain.editor.StoredDraft
import br.com.capixalma.core.domain.input.ActivationGuard
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.phrases.Phrase
import br.com.capixalma.core.domain.phrases.PhraseCategory
import br.com.capixalma.core.domain.phrases.PhraseRepository
import br.com.capixalma.core.domain.prediction.LanguageLearner
import br.com.capixalma.core.domain.prediction.PredictionContext
import br.com.capixalma.core.domain.prediction.PredictionEngine
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionSlots
import br.com.capixalma.core.domain.settings.InputMode
import br.com.capixalma.core.domain.settings.SettingsRepository
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.core.domain.speech.SpeechEngine
import br.com.capixalma.core.domain.speech.SpeechEvent
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { MAIN, LARGE_MESSAGE, PHRASES, SETTINGS }

/** Ids estáveis de ações para adaptadores de entrada (switch, olhar) — ADR 0008. */
object Targets {
    const val SPEAK = "action.speak"
    const val STOP = "action.stop"
    const val UNDO = "action.undo"
    const val DELETE_WORD = "action.delete_word"
    const val CLEAR = "action.clear"
    const val MODE_KEYBOARD = "action.mode_keyboard"
    const val MODE_PREDICTIVE = "action.mode_predictive"
}

/** Estado da fala visível na interface. Nunca contém o texto falado. */
data class SpeechUi(
    val currentUtteranceId: String? = null,
    val speaking: Boolean = false,
    /** Última falha da fala atual; o texto do rascunho é sempre preservado. */
    val failed: Boolean = false,
)

/**
 * Sugestões visíveis (ADR 0008). [slots] tem tamanho fixo: posições vazias ficam null para que
 * os alvos nunca mudem de lugar. Pontuação fica numa linha fixa; [recommendedMark] só destaca.
 */
data class PredictionUi(
    val slots: List<Suggestion?> = emptyList(),
    /** Melhores palavras por pontuação (faixa compacta do modo teclado). */
    val ranked: List<Suggestion> = emptyList(),
    val punctuation: Map<String, Suggestion> = emptyMap(),
    val recommendedMark: String? = null,
    /** Revisão do rascunho para a qual as sugestões foram calculadas. */
    val revision: Long = -1,
)

data class CommunicationUiState(
    /** null enquanto o rascunho salvo é carregado. */
    val editor: EditorState? = null,
    val settings: UserSettings = UserSettings(),
    val categories: List<PhraseCategory> = emptyList(),
    val phrases: List<Phrase> = emptyList(),
    /** [FAVORITES] ou o id de uma categoria. */
    val selectedCategoryId: Long = FAVORITES,
    val speech: SpeechUi = SpeechUi(),
    val attentionActive: Boolean = false,
    val attentionMuted: Boolean = false,
    val screen: Screen = Screen.MAIN,
    val prediction: PredictionUi = PredictionUi(),
    /** Sequências aprendidas (exibido nos ajustes); null enquanto não consultado. */
    val learnedCount: Int? = null,
) {
    val visiblePhrases: List<Phrase>
        get() = if (selectedCategoryId == FAVORITES) phrases.filter { it.favorite } else phrases.filter { it.categoryId == selectedCategoryId }

    companion object {
        const val FAVORITES: Long = -1
    }
}

/**
 * Orquestra compositor, frases, fala e chamada de atenção (UDF: ações entram,
 * [state] sai). Fala só acontece por ação explícita do usuário.
 */
@OptIn(FlowPreview::class)
class CommunicationViewModel(
    private val drafts: DraftRepository,
    private val phraseRepository: PhraseRepository,
    private val settingsRepository: SettingsRepository,
    private val speech: SpeechEngine,
    private val issuer: SpeechRequestIssuer,
    private val attention: AttentionSignal,
    /** Escopo do processo: gravações do rascunho sobrevivem ao fim do ViewModel. */
    private val appScope: CoroutineScope,
    private val metrics: (name: String, millis: Long) -> Unit = { _, _ -> },
    private val clock: () -> Long = System::nanoTime,
    private val prediction: PredictionEngine? = null,
    private val learner: LanguageLearner? = null,
    private val predictionDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Muda quando o motor fica pronto (ex.: fim do aquecimento): recalcula a tela atual. */
    private val predictionReady: StateFlow<Boolean> = MutableStateFlow(true),
) : ViewModel() {
    private val _state = MutableStateFlow(CommunicationUiState())
    val state: StateFlow<CommunicationUiState> = _state.asStateFlow()

    private val pendingSave = MutableStateFlow<StoredDraft?>(null)
    private var attentionTimeout: Job? = null
    private val guard = ActivationGuard { clock() / 1_000_000 }

    init {
        val started = clock()
        viewModelScope.launch {
            val restored = drafts.load()?.let { EditorState.restore(it.draft, it.selection) } ?: EditorState.Empty
            _state.update { it.copy(editor = restored) }
            metrics("draft_restore", (clock() - started) / 1_000_000)
        }
        viewModelScope.launch { settingsRepository.settings.collect { s -> _state.update { it.copy(settings = s) } } }
        viewModelScope.launch { phraseRepository.categories.collect { c -> _state.update { it.copy(categories = c) } } }
        viewModelScope.launch {
            phraseRepository.phrases.collect { p ->
                _state.update { current ->
                    // Sem favoritas, abre a primeira categoria para não mostrar lista vazia.
                    val fallback = if (current.selectedCategoryId == CommunicationUiState.FAVORITES && p.none { it.favorite }) {
                        p.firstOrNull()?.categoryId ?: CommunicationUiState.FAVORITES
                    } else {
                        current.selectedCategoryId
                    }
                    current.copy(phrases = p, selectedCategoryId = fallback)
                }
            }
        }
        viewModelScope.launch { speech.events.collect(::onSpeechEvent) }
        appScope.launch {
            pendingSave.filterNotNull().debounce(SAVE_DEBOUNCE_MS).collect { drafts.save(it) }
        }
        if (prediction != null) launchPrediction(prediction)
    }

    // ---- Predição -----------------------------------------------------------

    private data class PredictionKey(
        val text: String,
        val cursor: Int,
        val revision: Long,
        val slots: Int,
        val context: PredictionContext,
        val ready: Boolean,
    )

    /**
     * Recalcula sugestões a cada edição confirmada (ou mudança de preferências), fora da thread
     * principal. Um pedido novo cancela o anterior; resultados de revisões antigas são descartados.
     */
    private fun launchPrediction(engine: PredictionEngine) {
        viewModelScope.launch {
            combine(_state, predictionReady) { s, ready ->
                val editor = s.editor ?: return@combine null
                // Com seleção ativa, não há sugestões: evita substituir texto selecionado por engano.
                if (!editor.selection.isCollapsed) return@combine null
                PredictionKey(
                    text = editor.text,
                    cursor = editor.selection.focus,
                    revision = editor.revision,
                    slots = s.settings.suggestionCount.slots,
                    context = PredictionContext(
                        speakerGender = s.settings.speakerGender,
                        capitalizeSentenceStart = s.settings.autoCapitalize,
                        usePersonal = s.settings.learningEnabled,
                    ),
                    ready = ready,
                )
            }.distinctUntilChanged().collectLatest { key ->
                if (key == null) {
                    _state.update { it.copy(prediction = it.prediction.copy(slots = List(it.settings.suggestionCount.slots) { null }, ranked = emptyList(), revision = -1)) }
                    return@collectLatest
                }
                val started = clock()
                val result = try {
                    withContext(predictionDispatcher) {
                        engine.suggest(PredictionRequest(LANGUAGE, key.text, key.revision, key.cursor, key.slots, key.context))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Falha do motor: sugestões vazias; teclado, frases e Sim/Não seguem funcionando.
                    emptyList()
                }
                metrics("prediction_latency", (clock() - started) / 1_000_000)
                _state.update { current ->
                    if (current.editor?.revision != key.revision) return@update current
                    current.copy(prediction = layout(current.prediction, result, key.slots, key.revision))
                }
            }
        }
    }

    private fun layout(previous: PredictionUi, result: List<Suggestion>, slotCount: Int, revision: Long): PredictionUi {
        val (marks, words) = result.partition { it.kind.isPunctuation }
        val top = marks.maxByOrNull { it.score }
        return PredictionUi(
            slots = SuggestionSlots.assign(previous.slots.map { it?.id }, words, slotCount),
            ranked = words,
            punctuation = marks.associateBy { it.text },
            recommendedMark = top?.takeIf { it.score >= RECOMMEND_MARK_SCORE }?.text,
            revision = revision,
        )
    }

    /**
     * Aplica a sugestão escolhida. Nunca fala: a fala continua exigindo "Falar".
     * Sugestão calculada para outra revisão é ignorada (o texto já mudou).
     */
    fun selectSuggestion(suggestion: Suggestion, targetId: String = "suggestion.${suggestion.id}") {
        if (!guard.accept(targetId)) return
        edit { editor ->
            val range = suggestion.replacementRange
            editor.applySuggestion(range.start, range.endExclusive, suggestion.text, suggestion.kind.isPunctuation, suggestion.revision) ?: editor
        }
    }

    fun selectSlot(index: Int) {
        val suggestion = _state.value.prediction.slots.getOrNull(index) ?: return
        selectSuggestion(suggestion, SuggestionSlots.targetId(index))
    }

    /** Pontuação da linha fixa: usa a sugestão calculada se houver; senão, insere no cursor. */
    fun insertPunctuation(mark: String) {
        if (!guard.accept("$PUNCTUATION_TARGET$mark")) return
        edit { editor ->
            val cursor = editor.selection.end
            editor.applySuggestion(cursor, cursor, mark, punctuation = true, expectedRevision = editor.revision) ?: editor
        }
    }

    fun deleteWordBackward() = edit { it.deleteWordBackward() }

    /** Alterna sugestões/teclado. O texto em composição é o mesmo nos dois modos. */
    fun setInputMode(mode: InputMode) = updateSettings { it.copy(inputMode = mode) }

    fun refreshLearnedCount() {
        val learner = learner ?: return
        viewModelScope.launch { _state.update { it.copy(learnedCount = learner.size()) } }
    }

    /** Apaga todo o aprendizado pessoal (memória e banco). */
    fun forgetLearning() {
        val learner = learner ?: return
        appScope.launch {
            learner.forget()
            _state.update { it.copy(learnedCount = 0) }
        }
    }

    // ---- Adaptadores de entrada (toque, switch, olhar) -----------------------

    /**
     * Porta de entrada para adaptadores ([br.com.capixalma.core.domain.input.InputAdapter]).
     * Alvos com id estável: posições de sugestão (`prediction.slot.N`), pontuação
     * (`punctuation.?`) e ações (`action.*`). Navegação/confirmação ficam com a UI de foco.
     */
    fun onInput(action: InputAction) {
        when (action) {
            is InputAction.Select -> select(action.targetId)
            is InputAction.Insert -> type(action.text)
            InputAction.Delete -> deleteBackward()
            InputAction.Speak -> speakDraft(InputAction.Speak)
            InputAction.Stop -> stopSpeaking()
            InputAction.Confirm, InputAction.Cancel, is InputAction.Navigate -> Unit
        }
    }

    private fun select(targetId: String) {
        SuggestionSlots.indexOf(targetId)?.let { return selectSlot(it) }
        if (targetId.startsWith(PUNCTUATION_TARGET)) return insertPunctuation(targetId.removePrefix(PUNCTUATION_TARGET))
        when (targetId) {
            Targets.SPEAK -> speakDraft(InputAction.Speak)
            Targets.STOP -> stopSpeaking()
            Targets.UNDO -> undo()
            Targets.DELETE_WORD -> deleteWordBackward()
            Targets.CLEAR -> clearAll()
            Targets.MODE_KEYBOARD -> setInputMode(InputMode.KEYBOARD)
            Targets.MODE_PREDICTIVE -> setInputMode(InputMode.PREDICTIVE)
        }
    }

    // ---- Compositor -------------------------------------------------------

    /** Insere exatamente o texto recebido; maiúsculas são decididas pelo teclado. */
    fun type(text: String) = edit { it.insert(text) }

    fun deleteBackward() = edit { it.deleteBackward() }

    fun deleteForward() = edit { it.deleteForward() }

    fun moveCursor(move: CursorMove, extend: Boolean = false) = edit { it.moveCursor(move, extend) }

    fun setCursor(offset: Int) = edit { it.setCursor(offset) }

    fun selectWord() = edit { it.selectWord() }

    fun selectAll() = edit { it.selectAll() }

    fun undo() = edit { it.undo() }

    fun redo() = edit { it.redo() }

    /**
     * Apaga sem diálogo (decisão do mantenedor), com proteção contra acionamento acidental:
     * ignorado logo após outra escolha (escorregão de dedo/olhar). Desfazer recupera o texto.
     */
    fun clearAll() {
        if (!guard.accept(Targets.CLEAR, protected = true)) return
        edit { it.clear() }
    }

    private fun edit(transform: (EditorState) -> EditorState) {
        var changed: EditorState? = null
        _state.update { current ->
            val editor = current.editor ?: return@update current
            val next = transform(editor)
            if (next == editor) current else current.copy(editor = next).also { changed = next }
        }
        changed?.let { pendingSave.value = StoredDraft(it.draft, it.selection) }
    }

    /** Grava o rascunho imediatamente (chamado quando o app sai do primeiro plano). */
    fun flush() {
        val editor = _state.value.editor ?: return
        appScope.launch { drafts.save(StoredDraft(editor.draft, editor.selection)) }
    }

    // ---- Fala -------------------------------------------------------------

    /** Fala o rascunho atual. O texto permanece no compositor. */
    fun speakDraft(trigger: InputAction.Speak) {
        val editor = _state.value.editor ?: return
        speak(editor.text, trigger)
        // Aprendizado opt-in: só o que o usuário falou explicitamente, nunca o que foi apenas sugerido.
        val learner = learner
        if (learner != null && _state.value.settings.learningEnabled && editor.text.isNotBlank()) {
            appScope.launch { learner.learn(editor.text) }
        }
    }

    /** Sim, Não ou frase pronta: fala sem alterar o rascunho. */
    fun speakText(text: String, trigger: InputAction.Speak) = speak(text, trigger)

    private fun speak(text: String, trigger: InputAction.Speak) {
        val utterance = issuer.confirm(text, trigger, LANGUAGE) ?: return
        _state.update { it.copy(speech = SpeechUi(currentUtteranceId = utterance.id, speaking = true)) }
        speech.speak(utterance)
    }

    fun stopSpeaking() {
        speech.stop()
        _state.update { it.copy(speech = it.speech.copy(speaking = false)) }
    }

    private fun onSpeechEvent(event: SpeechEvent) {
        _state.update { current ->
            // Eventos de pedidos anteriores não alteram o estado da fala atual.
            if (event.utteranceId != current.speech.currentUtteranceId) return@update current
            val speechUi = when (event) {
                is SpeechEvent.Queued, is SpeechEvent.Started -> current.speech.copy(speaking = true, failed = false)
                is SpeechEvent.Completed, is SpeechEvent.Cancelled -> current.speech.copy(speaking = false)
                is SpeechEvent.Failed -> current.speech.copy(speaking = false, failed = true)
            }
            current.copy(speech = speechUi)
        }
    }

    // ---- Frases -----------------------------------------------------------

    fun selectCategory(id: Long) = _state.update { it.copy(selectedCategoryId = id) }

    fun usePhrase(phrase: Phrase) {
        if (_state.value.settings.phraseTapSpeaks) {
            speakText(phrase.text, InputAction.Speak)
        } else {
            edit { it.insertPhrase(phrase.text) }
        }
    }

    fun saveDraftAsPhrase(categoryId: Long) {
        val text = _state.value.editor?.text?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch { phraseRepository.addPhrase(categoryId, text) }
    }

    fun addPhrase(categoryId: Long, text: String) = launchSafely { phraseRepository.addPhrase(categoryId, text) }

    fun updatePhrase(id: Long, text: String) = launchSafely { phraseRepository.updatePhraseText(id, text) }

    fun setFavorite(id: Long, favorite: Boolean) = launchSafely { phraseRepository.setFavorite(id, favorite) }

    fun deletePhrase(id: Long) = launchSafely { phraseRepository.deletePhrase(id) }

    fun addCategory(name: String) = launchSafely { phraseRepository.addCategory(name) }

    fun renameCategory(id: Long, name: String) = launchSafely { phraseRepository.renameCategory(id, name) }

    fun deleteCategory(id: Long) {
        _state.update { if (it.selectedCategoryId == id) it.copy(selectedCategoryId = CommunicationUiState.FAVORITES) else it }
        launchSafely { phraseRepository.deleteCategory(id) }
    }

    /** Entradas inválidas (vazias ou longas demais) são ignoradas, sem derrubar o app. */
    private fun launchSafely(block: suspend () -> Unit) {
        viewModelScope.launch { runCatching { block() }.onFailure { if (it !is IllegalArgumentException) throw it } }
    }

    // ---- Chamada de atenção ---------------------------------------------

    fun startAttention() {
        if (_state.value.attentionActive) return
        attention.start()
        _state.update { it.copy(attentionActive = true, attentionMuted = attention.isMuted()) }
        attentionTimeout = viewModelScope.launch {
            delay(ATTENTION_MAX_MS)
            stopAttention()
        }
    }

    fun stopAttention() {
        attentionTimeout?.cancel()
        attention.stop()
        _state.update { it.copy(attentionActive = false) }
    }

    fun testAttention() {
        if (_state.value.attentionActive) return
        attention.start()
        _state.update { it.copy(attentionMuted = attention.isMuted()) }
        viewModelScope.launch {
            delay(ATTENTION_TEST_MS)
            if (!_state.value.attentionActive) attention.stop()
        }
    }

    // ---- Navegação e preferências -------------------------------------------

    fun navigate(screen: Screen) = _state.update { it.copy(screen = screen) }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    override fun onCleared() {
        attention.stop()
        flush()
    }

    companion object {
        const val LANGUAGE = "pt-BR"
        const val SAVE_DEBOUNCE_MS = 300L
        const val ATTENTION_MAX_MS = 120_000L
        const val ATTENTION_TEST_MS = 1_500L
        const val RECOMMEND_MARK_SCORE = 0.6
        const val PUNCTUATION_TARGET = "punctuation."
    }
}
