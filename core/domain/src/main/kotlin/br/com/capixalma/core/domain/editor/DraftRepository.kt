package br.com.capixalma.core.domain.editor

import br.com.capixalma.core.domain.Draft

public data class StoredDraft(val draft: Draft, val selection: TextSelection)

/** Persistência do rascunho em andamento (um único rascunho, sem histórico). */
public interface DraftRepository {
    public suspend fun load(): StoredDraft?

    /** Grava somente se [StoredDraft.draft] tiver revisão maior que a salva. */
    public suspend fun save(stored: StoredDraft)
}
