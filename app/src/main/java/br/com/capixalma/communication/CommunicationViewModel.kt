package br.com.capixalma.communication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.capixalma.attention.AttentionSignal
import br.com.capixalma.core.domain.editor.CursorMove
import br.com.capixalma.core.domain.editor.DraftRepository
import br.com.capixalma.core.domain.editor.EditorState
import br.com.capixalma.core.domain.editor.StoredDraft
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.phrases.Phrase
import br.com.capixalma.core.domain.phrases.PhraseCategory
import br.com.capixalma.core.domain.phrases.PhraseRepository
import br.com.capixalma.core.domain.settings.SettingsRepository
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.core.domain.speech.SpeechEngine
import br.com.capixalma.core.domain.speech.SpeechEvent
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Screen { MAIN, LARGE_MESSAGE, PHRASES, SETTINGS }

/** Estado da fala visível na interface. Nunca contém o texto falado. */
data class SpeechUi(
    val currentUtteranceId: String? = null,
    val speaking: Boolean = false,
    /** Última falha da fala atual; o texto do rascunho é sempre preservado. */
    val failed: Boolean = false,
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
    val confirmClear: Boolean = false,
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
) : ViewModel() {
    private val _state = MutableStateFlow(CommunicationUiState())
    val state: StateFlow<CommunicationUiState> = _state.asStateFlow()

    private val pendingSave = MutableStateFlow<StoredDraft?>(null)
    private var attentionTimeout: Job? = null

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

    fun requestClear() {
        if (_state.value.editor?.text.isNullOrEmpty()) return
        _state.update { it.copy(confirmClear = true) }
    }

    fun confirmClear(confirmed: Boolean) {
        _state.update { it.copy(confirmClear = false) }
        if (confirmed) edit { it.clear() }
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
    }
}
