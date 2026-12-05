package br.com.capixalma.communication

import br.com.capixalma.attention.AttentionSignal
import br.com.capixalma.core.domain.editor.DraftRepository
import br.com.capixalma.core.domain.editor.StoredDraft
import br.com.capixalma.core.domain.phrases.Phrase
import br.com.capixalma.core.domain.phrases.PhraseCategory
import br.com.capixalma.core.domain.phrases.PhraseRepository
import br.com.capixalma.core.domain.settings.SettingsRepository
import br.com.capixalma.core.domain.settings.UserSettings
import br.com.capixalma.core.domain.speech.ConfirmedUtterance
import br.com.capixalma.core.domain.speech.SpeechAvailability
import br.com.capixalma.core.domain.speech.SpeechEngine
import br.com.capixalma.core.domain.speech.SpeechEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeDraftRepository(var stored: StoredDraft? = null) : DraftRepository {
    val saves = mutableListOf<StoredDraft>()

    override suspend fun load(): StoredDraft? = stored

    override suspend fun save(stored: StoredDraft) {
        saves += stored
        val current = this.stored
        if (current == null || stored.draft.revision >= current.draft.revision) this.stored = stored
    }
}

class FakePhraseRepository(
    categories: List<PhraseCategory> = listOf(PhraseCategory(1, "Conversa", 0)),
    phrases: List<Phrase> = listOf(Phrase(10, 1, "Oi, tudo bem?", 0, favorite = false)),
) : PhraseRepository {
    override val categories = MutableStateFlow(categories)
    override val phrases = MutableStateFlow(phrases)
    private var nextId = 100L

    override suspend fun addPhrase(categoryId: Long, text: String): Long {
        val id = nextId++
        phrases.update { it + Phrase(id, categoryId, text, it.size, false) }
        return id
    }

    override suspend fun updatePhraseText(id: Long, text: String) = phrases.update { list -> list.map { if (it.id == id) it.copy(text = text) else it } }

    override suspend fun setFavorite(id: Long, favorite: Boolean) =
        phrases.update { list -> list.map { if (it.id == id) it.copy(favorite = favorite) else it } }

    override suspend fun deletePhrase(id: Long) = phrases.update { list -> list.filterNot { it.id == id } }

    override suspend fun addCategory(name: String): Long {
        require(name.isNotBlank())
        val id = nextId++
        categories.update { it + PhraseCategory(id, name, it.size) }
        return id
    }

    override suspend fun renameCategory(id: Long, name: String) =
        categories.update { list -> list.map { if (it.id == id) it.copy(name = name) else it } }

    override suspend fun deleteCategory(id: Long) {
        categories.update { list -> list.filterNot { it.id == id } }
        phrases.update { list -> list.filterNot { it.categoryId == id } }
    }
}

class FakeSettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    override val settings = MutableStateFlow(initial)

    override suspend fun update(transform: (UserSettings) -> UserSettings) = settings.update { transform(it).sanitized() }
}

class FakeSpeechEngine : SpeechEngine {
    val spoken = mutableListOf<ConfirmedUtterance>()
    var stops = 0
    override val events = MutableSharedFlow<SpeechEvent>(extraBufferCapacity = 16)

    override suspend fun availability(languageTag: String) = SpeechAvailability.Available

    override fun speak(utterance: ConfirmedUtterance) {
        spoken += utterance
        events.tryEmit(SpeechEvent.Queued(utterance.id))
    }

    override fun stop() {
        stops++
    }
}

class FakeAttention(private val muted: Boolean = false) : AttentionSignal {
    var playing = false
    var starts = 0

    override fun start() {
        playing = true
        starts++
    }

    override fun stop() {
        playing = false
    }

    override fun isMuted() = muted
}
