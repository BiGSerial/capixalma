package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.TextRange
import br.com.capixalma.core.domain.prediction.PredictionEngine
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionSource
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun engine(block: suspend (PredictionRequest) -> List<Suggestion>) = object : PredictionEngine {
    override suspend fun suggest(request: PredictionRequest): List<Suggestion> = block(request)
}

class CompositePredictionEngineTest {
    private val request = PredictionRequest("pt-BR", "", 1, 0, 5)

    private fun fixed(vararg words: String, score: Double = 1.0) = engine { r ->
        words.map { Suggestion("w:$it", TextRange(0, 0), it, SuggestionSource.RULES, score, r.revision) }
    }

    @Test
    fun `falha do motor principal usa a contingência estática`() = runTest {
        val reasons = mutableListOf<String>()
        val composite = CompositePredictionEngine(primary = engine { error("léxico corrompido") }, onFailure = { reasons += it })
        val result = composite.suggest(request)
        assertTrue(result.any { it.text == "Eu" })
        assertTrue(result.all { it.source == SuggestionSource.FALLBACK })
        assertEquals(listOf("primary_error"), reasons)
    }

    @Test
    fun `motor lento estoura o orçamento e cai na contingência`() = runTest {
        val composite = CompositePredictionEngine(primary = engine { awaitCancellation() }, primaryBudgetMillis = 50)
        assertTrue(composite.suggest(request).isNotEmpty())
    }

    @Test
    fun `fonte adicional lenta é ignorada sem atrasar a resposta`() = runTest {
        val composite = CompositePredictionEngine(
            primary = fixed("água"),
            augmenters = listOf(CompositePredictionEngine.Augmenter(engine { awaitCancellation() }, 1.0, budgetMillis = 30)),
        )
        assertEquals(listOf("água"), composite.suggest(request).map { it.text })
    }

    @Test
    fun `fonte adicional é mesclada por id e peso`() = runTest {
        val composite = CompositePredictionEngine(
            primary = fixed("água", "café", score = 1.0),
            augmenters = listOf(CompositePredictionEngine.Augmenter(fixed("suco", "café", score = 3.0), weight = 0.5, budgetMillis = 100)),
        )
        val result = composite.suggest(request).map { it.text }
        assertEquals(listOf("café", "suco", "água"), result)
    }

    @Test
    fun `contingência só pontua fora do início de frase`() = runTest {
        val start = StaticPredictionEngine().suggest(request)
        assertTrue(start.none { it.kind.isPunctuation })
        val mid = StaticPredictionEngine().suggest(PredictionRequest("pt-BR", "Eu ", 2, 3, 5))
        assertEquals(4, mid.count { it.kind.isPunctuation })
    }
}
