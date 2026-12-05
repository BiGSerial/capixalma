package br.com.capixalma.core.domain.phrases

import kotlinx.coroutines.flow.Flow

public data class PhraseCategory(
    val id: Long,
    val name: String,
    val position: Int,
)

public data class Phrase(
    val id: Long,
    val categoryId: Long,
    val text: String,
    val position: Int,
    val favorite: Boolean,
)

/** Frases rápidas locais. Nenhuma frase é registrada como histórico de uso. */
public interface PhraseRepository {
    public val categories: Flow<List<PhraseCategory>>
    public val phrases: Flow<List<Phrase>>

    public suspend fun addPhrase(categoryId: Long, text: String): Long

    public suspend fun updatePhraseText(id: Long, text: String)

    public suspend fun setFavorite(id: Long, favorite: Boolean)

    public suspend fun deletePhrase(id: Long)

    public suspend fun addCategory(name: String): Long

    public suspend fun renameCategory(id: Long, name: String)

    /** Remove a categoria e as frases dela. A UI deve confirmar antes. */
    public suspend fun deleteCategory(id: Long)
}

public object PhraseRules {
    public const val MAX_PHRASE_LENGTH: Int = 500
    public const val MAX_CATEGORY_LENGTH: Int = 40

    /** Normaliza o texto de frase/categoria; retorna null se inválido. */
    public fun normalize(text: String, maxLength: Int): String? =
        text.trim().replace(Regex("\\s+"), " ").takeIf { it.isNotEmpty() && it.length <= maxLength }
}
