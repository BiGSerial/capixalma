package br.com.capixalma.core.domain.prediction

import br.com.capixalma.core.domain.TextRange

/**
 * Motor de predição (lexical na Sprint 002; neural opcional na Sprint 005).
 * Implementações devem ser canceláveis: o chamador cancela pedidos obsoletos.
 */
public interface PredictionEngine {
    public suspend fun suggest(request: PredictionRequest): List<Suggestion>
}

/**
 * Snapshot do rascunho no momento do pedido. Só contém texto que o usuário
 * autorizou como contexto; nenhum histórico é enviado implicitamente.
 */
public data class PredictionRequest(
    /** Etiqueta BCP 47, por exemplo "pt-BR". */
    val languageTag: String,
    val text: String,
    val revision: Long,
    /** Posição do cursor em [text]; o prefixo em edição termina aqui. */
    val cursor: Int,
    val limit: Int,
) {
    init {
        require(languageTag.isNotBlank()) { "languageTag must not be blank" }
        require(cursor in 0..text.length) { "cursor out of bounds" }
        require(limit > 0) { "limit must be positive" }
    }
}

public data class Suggestion(
    val id: String,
    /** Trecho do rascunho que a sugestão substitui. */
    val replacementRange: TextRange,
    val text: String,
    val source: SuggestionSource,
    val score: Double,
    /** Revisão do rascunho para a qual a sugestão foi calculada. */
    val revision: Long,
)

public enum class SuggestionSource { LEXICON, PHRASE, PERSONAL, NEURAL }
