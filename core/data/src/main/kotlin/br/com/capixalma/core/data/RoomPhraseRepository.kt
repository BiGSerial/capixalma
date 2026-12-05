package br.com.capixalma.core.data

import br.com.capixalma.core.data.db.CategoryEntity
import br.com.capixalma.core.data.db.PhraseDao
import br.com.capixalma.core.data.db.PhraseEntity
import br.com.capixalma.core.domain.phrases.Phrase
import br.com.capixalma.core.domain.phrases.PhraseCategory
import br.com.capixalma.core.domain.phrases.PhraseRepository
import br.com.capixalma.core.domain.phrases.PhraseRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomPhraseRepository(private val dao: PhraseDao) : PhraseRepository {
    override val categories: Flow<List<PhraseCategory>> =
        dao.observeCategories().map { list -> list.map { PhraseCategory(it.id, it.name, it.position) } }

    override val phrases: Flow<List<Phrase>> =
        dao.observePhrases().map { list -> list.map { Phrase(it.id, it.categoryId, it.text, it.position, it.favorite) } }

    override suspend fun addPhrase(categoryId: Long, text: String): Long {
        val normalized = requireNotNull(PhraseRules.normalize(text, PhraseRules.MAX_PHRASE_LENGTH)) { "invalid phrase" }
        return dao.insertPhrase(
            PhraseEntity(categoryId = categoryId, text = normalized, position = dao.nextPhrasePosition(categoryId), favorite = false),
        )
    }

    override suspend fun updatePhraseText(id: Long, text: String) {
        dao.updatePhraseText(id, requireNotNull(PhraseRules.normalize(text, PhraseRules.MAX_PHRASE_LENGTH)) { "invalid phrase" })
    }

    override suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    override suspend fun deletePhrase(id: Long) = dao.deletePhrase(id)

    override suspend fun addCategory(name: String): Long {
        val normalized = requireNotNull(PhraseRules.normalize(name, PhraseRules.MAX_CATEGORY_LENGTH)) { "invalid category" }
        return dao.insertCategory(CategoryEntity(name = normalized, position = dao.nextCategoryPosition()))
    }

    override suspend fun renameCategory(id: Long, name: String) {
        dao.renameCategory(id, requireNotNull(PhraseRules.normalize(name, PhraseRules.MAX_CATEGORY_LENGTH)) { "invalid category" })
    }

    override suspend fun deleteCategory(id: Long) = dao.deleteCategory(id)
}
