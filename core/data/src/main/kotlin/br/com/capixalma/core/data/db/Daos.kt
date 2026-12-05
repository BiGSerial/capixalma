package br.com.capixalma.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface PhraseDao {
    @Query("SELECT * FROM category ORDER BY position, id")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM phrase ORDER BY category_id, position, id")
    fun observePhrases(): Flow<List<PhraseEntity>>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM phrase WHERE category_id = :categoryId")
    suspend fun nextPhrasePosition(categoryId: Long): Int

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM category")
    suspend fun nextCategoryPosition(): Int

    @Insert
    suspend fun insertPhrase(phrase: PhraseEntity): Long

    @Insert
    suspend fun insertCategory(category: CategoryEntity): Long

    @Query("UPDATE phrase SET text = :text WHERE id = :id")
    suspend fun updatePhraseText(id: Long, text: String)

    @Query("UPDATE phrase SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM phrase WHERE id = :id")
    suspend fun deletePhrase(id: Long)

    @Query("UPDATE category SET name = :name WHERE id = :id")
    suspend fun renameCategory(id: Long, name: String)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun deleteCategory(id: Long)
}

@Dao
internal interface DraftDao {
    @Query("SELECT * FROM draft WHERE id = 1")
    suspend fun load(): DraftEntity?

    /**
     * Upsert condicional: uma revisão antiga nunca sobrescreve uma mais nova,
     * mesmo que gravações cheguem fora de ordem.
     */
    @Query(
        """
        INSERT INTO draft (id, text, revision, selection_anchor, selection_focus)
        VALUES (1, :text, :revision, :anchor, :focus)
        ON CONFLICT(id) DO UPDATE SET
            text = excluded.text,
            revision = excluded.revision,
            selection_anchor = excluded.selection_anchor,
            selection_focus = excluded.selection_focus
        WHERE excluded.revision > draft.revision
            OR (excluded.revision = draft.revision AND excluded.text = draft.text)
        """,
    )
    suspend fun saveIfNewer(text: String, revision: Long, anchor: Int, focus: Int)
}
