package br.com.capixalma.core.data

import br.com.capixalma.core.data.db.DraftDao
import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.editor.DraftRepository
import br.com.capixalma.core.domain.editor.StoredDraft
import br.com.capixalma.core.domain.editor.TextSelection
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class RoomDraftRepository(private val dao: DraftDao) : DraftRepository {
    // Serializa gravações deste processo; o SQL ainda rejeita revisões antigas.
    private val mutex = Mutex()

    override suspend fun load(): StoredDraft? = dao.load()?.let {
        StoredDraft(Draft(it.text, it.revision), TextSelection(it.selectionAnchor, it.selectionFocus))
    }

    override suspend fun save(stored: StoredDraft) = mutex.withLock {
        dao.saveIfNewer(stored.draft.text, stored.draft.revision, stored.selection.anchor, stored.selection.focus)
    }
}
