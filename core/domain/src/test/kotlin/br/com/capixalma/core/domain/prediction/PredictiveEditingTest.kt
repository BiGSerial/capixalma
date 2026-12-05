package br.com.capixalma.core.domain.prediction

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.TextRange
import br.com.capixalma.core.domain.editor.EditorState
import br.com.capixalma.core.domain.input.ActivationGuard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PredictiveEditingTest {
    private fun editor(text: String) = EditorState.restore(Draft(text, revision = 3))

    @Test
    fun `palavra entra com espaços e cursor pronto para a próxima`() {
        val next = editor("Eu").applySuggestion(2, 2, "quero", punctuation = false, expectedRevision = 3)!!
        assertEquals("Eu quero ", next.text)
        assertEquals(next.text.length, next.selection.focus)
        val first = editor("").applySuggestion(0, 0, "Eu", punctuation = false, expectedRevision = 3)!!
        assertEquals("Eu ", first.text)
    }

    @Test
    fun `completa o prefixo digitado`() {
        val next = editor("Eu quero ag").applySuggestion(9, 11, "água", punctuation = false, expectedRevision = 3)!!
        assertEquals("Eu quero água ", next.text)
    }

    @Test
    fun `contração substitui a preposição`() {
        val next = editor("Estou com dor em ").applySuggestion(14, 17, "na", punctuation = false, expectedRevision = 3)!!
        assertEquals("Estou com dor na ", next.text)
    }

    @Test
    fun `pontuação gruda na palavra anterior`() {
        val next = editor("Você pode me ajudar ").applySuggestion(20, 20, "?", punctuation = true, expectedRevision = 3)!!
        assertEquals("Você pode me ajudar? ", next.text)
    }

    @Test
    fun `sugestão obsoleta ou fora do texto não altera nada`() {
        assertNull(editor("Eu").applySuggestion(2, 2, "quero", punctuation = false, expectedRevision = 2))
        assertNull(editor("Eu").applySuggestion(1, 9, "quero", punctuation = false, expectedRevision = 3))
        assertNull(editor("Eu").applySuggestion(2, 2, " ", punctuation = false, expectedRevision = 3))
    }

    @Test
    fun `cada sugestão é uma etapa de desfazer e o texto anterior volta`() {
        val a = editor("").applySuggestion(0, 0, "Eu", false, 3)!!
        val b = a.applySuggestion(3, 3, "quero", false, a.revision)!!
        assertEquals("Eu quero ", b.text)
        assertEquals("Eu ", b.undo().text)
        assertEquals("", b.undo().undo().text)
        assertTrue(b.revision > a.revision)
    }

    @Test
    fun `apagar palavra remove a última escolha`() {
        assertEquals("Eu ", editor("Eu quero ").deleteWordBackward().text)
        assertEquals("Eu quero ", editor("Eu quero ?").deleteWordBackward().text)
        assertEquals("", editor("").deleteWordBackward().text)
    }

    private fun s(id: String) = Suggestion(id, TextRange(0, 0), id, SuggestionSource.RULES, 1.0, 1)

    @Test
    fun `posições estáveis mantêm sugestões que continuam valendo`() {
        val first = SuggestionSlots.assign(emptyList(), listOf(s("a"), s("b"), s("c")), 4)
        assertEquals(listOf("a", "b", "c", null), first.map { it?.id })
        val second = SuggestionSlots.assign(first.map { it?.id }, listOf(s("x"), s("c"), s("a")), 4)
        assertEquals(listOf("a", "x", "c", null), second.map { it?.id })
        assertEquals(4, SuggestionSlots.assign(emptyList(), (1..10).map { s("w$it") }, 4).size)
    }

    @Test
    fun `alvos de predição têm ids estáveis para adaptadores`() {
        assertEquals("prediction.slot.3", SuggestionSlots.targetId(3))
        assertEquals(3, SuggestionSlots.indexOf("prediction.slot.3"))
        assertNull(SuggestionSlots.indexOf("speak"))
    }

    @Test
    fun `proteção contra repetição e escorregão para ação destrutiva`() {
        var now = 0L
        val guard = ActivationGuard(repeatWindowMillis = 250, protectedWindowMillis = 700) { now }
        assertTrue(guard.accept("slot.1"))
        now = 100
        assertFalse(guard.accept("slot.1"), "repetição involuntária")
        now = 300
        assertFalse(guard.accept("clear", protected = true), "logo após outra escolha")
        now = 1_200
        assertTrue(guard.accept("clear", protected = true))
        now = 1_300
        assertTrue(guard.accept("slot.2"))
    }

    @Test
    fun `sugestões e pedidos não expõem o texto em logs`() {
        val suggestion = Suggestion("w:segredo", TextRange(0, 0), "segredo", SuggestionSource.RULES, 1.0, 1)
        assertFalse("segredo" in suggestion.toString())
        assertFalse("segredo" in PredictionRequest("pt-BR", "segredo", 1, 7, 3).toString())
        assertFalse("segredo" in SequenceKey("segredo", "x").toString())
    }
}
