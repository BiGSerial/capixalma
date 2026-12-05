package br.com.capixalma.core.domain.prediction

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.EditResult
import br.com.capixalma.core.domain.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SuggestionAcceptanceTest {
    private fun suggestion(range: TextRange, text: String, revision: Long) =
        Suggestion("s1", range, text, SuggestionSource.LEXICON, score = 1.0, revision = revision)

    @Test
    fun `aceita sugestão da revisão atual`() {
        val draft = Draft("bom d", revision = 5)

        val result = draft.accept(suggestion(TextRange(4, 5), "dia", revision = 5))

        assertEquals(EditResult.Applied(Draft("bom dia", revision = 6)), result)
    }

    @Test
    fun `descarta sugestão obsoleta`() {
        val draft = Draft("bom di", revision = 6)

        val result = draft.accept(suggestion(TextRange(4, 5), "dia", revision = 5))

        assertEquals(EditResult.Rejected(EditResult.Reason.STALE_REVISION), result)
    }

    @Test
    fun `valida pedido de predição`() {
        assertFailsWith<IllegalArgumentException> { PredictionRequest("pt-BR", "oi", 0, cursor = 3, limit = 5) }
        assertFailsWith<IllegalArgumentException> { PredictionRequest("pt-BR", "oi", 0, cursor = 2, limit = 0) }
        assertFailsWith<IllegalArgumentException> { PredictionRequest(" ", "oi", 0, cursor = 2, limit = 5) }
    }
}
