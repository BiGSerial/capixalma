package br.com.capixalma.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "category")
internal data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
)

@Entity(
    tableName = "phrase",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("category_id")],
)
internal data class PhraseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    val text: String,
    val position: Int,
    val favorite: Boolean,
)

/** Rascunho único (id fixo). Não guarda histórico: cada gravação substitui a anterior. */
@Entity(tableName = "draft")
internal data class DraftEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val text: String,
    val revision: Long,
    @ColumnInfo(name = "selection_anchor") val selectionAnchor: Int,
    @ColumnInfo(name = "selection_focus") val selectionFocus: Int,
) {
    companion object {
        const val SINGLETON_ID: Int = 1
    }
}
