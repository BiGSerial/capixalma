package br.com.capixalma.core.domain.editor

import br.com.capixalma.core.domain.Draft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorStateTest {
    private fun type(state: EditorState, text: String): EditorState =
        text.fold(state) { acc, c -> acc.insert(c.toString()) }

    @Test
    fun `digita no cursor e incrementa a revisão a cada alteração`() {
        val state = type(EditorState.Empty, "oi")

        assertEquals("oi", state.text)
        assertEquals(2, state.revision)
        assertEquals(TextSelection.cursor(2), state.selection)
    }

    @Test
    fun `insere no meio do texto`() {
        val state = type(EditorState.Empty, "ola").setCursor(1).insert("x")

        assertEquals("oxla", state.text)
        assertEquals(TextSelection.cursor(2), state.selection)
    }

    @Test
    fun `substitui a seleção ao digitar`() {
        val state = type(EditorState.Empty, "bom dia").select(4, 7).insert("tarde")

        assertEquals("bom tarde", state.text)
    }

    @Test
    fun `apagar remove emoji composto inteiro`() {
        val family = "👨‍👩‍👧" // família (ZWJ)
        val state = EditorState.Empty.insert("a$family").deleteBackward()

        assertEquals("a", state.text)
    }

    @Test
    fun `apagar remove letra com acento combinante inteira`() {
        val combining = "é" // é decomposto
        val state = EditorState.Empty.insert("caf$combining").deleteBackward()

        assertEquals("caf", state.text)
    }

    @Test
    fun `cursor não para dentro de par substituto`() {
        val state = EditorState.Empty.insert("😀x").setCursor(1)

        assertEquals(0, state.selection.focus)
        assertEquals(2, state.moveCursor(CursorMove.RIGHT).selection.focus)
    }

    @Test
    fun `apagar para frente e com seleção`() {
        val base = type(EditorState.Empty, "abc")

        assertEquals("bc", base.setCursor(0).deleteForward().text)
        assertEquals("a", base.select(1, 3).deleteBackward().text)
        assertSame(base, base.deleteForward())
        val atStart = base.setCursor(0)
        assertSame(atStart, atStart.deleteBackward())
    }

    @Test
    fun `desfazer agrupa digitação por palavra e mantém revisão crescente`() {
        val typed = type(EditorState.Empty, "bom dia")
        val undoOnce = typed.undo()
        val undoTwice = undoOnce.undo()

        assertEquals("bom ", undoOnce.text)
        assertEquals("bom", undoTwice.text)
        assertTrue(undoOnce.revision > typed.revision)
        assertTrue(undoTwice.revision > undoOnce.revision)
        assertEquals("bom ", undoTwice.redo().text)
        assertTrue(undoTwice.canRedo)
    }

    @Test
    fun `nova edição descarta o refazer`() {
        val state = type(EditorState.Empty, "ab").undo().insert("x")

        assertFalse(state.canRedo)
    }

    @Test
    fun `limpar pode ser desfeito`() {
        val state = type(EditorState.Empty, "texto").clear()

        assertEquals("", state.text)
        assertEquals("texto", state.undo().text)
    }

    @Test
    fun `frase pronta é inserida sem sobrescrever e com espaço`() {
        val state = type(EditorState.Empty, "Oi,").insertPhrase("  tudo bem? ")

        assertEquals("Oi, tudo bem?", state.text)
        assertEquals("Olá", EditorState.Empty.insertPhrase("Olá").text)
    }

    @Test
    fun `movimentos por palavra, início e fim`() {
        val state = type(EditorState.Empty, "quero água agora")

        assertEquals(11, state.moveCursor(CursorMove.WORD_LEFT).selection.focus)
        assertEquals(0, state.moveCursor(CursorMove.HOME).selection.focus)
        assertEquals(5, state.moveCursor(CursorMove.HOME).moveCursor(CursorMove.WORD_RIGHT).selection.focus)
        assertEquals(TextSelection(16, 11), state.moveCursor(CursorMove.WORD_LEFT, extendSelection = true).selection)
    }

    @Test
    fun `seta sem shift colapsa a seleção na borda`() {
        val state = type(EditorState.Empty, "abcd").select(1, 3)

        assertEquals(TextSelection.cursor(1), state.moveCursor(CursorMove.LEFT).selection)
        assertEquals(TextSelection.cursor(3), state.moveCursor(CursorMove.RIGHT).selection)
    }

    @Test
    fun `seleciona palavra sob o cursor e tudo`() {
        val state = type(EditorState.Empty, "quero água").setCursor(7)

        assertEquals("água", state.selectWord().selectedText)
        assertEquals("quero água", state.selectAll().selectedText)
    }

    @Test
    fun `mover cursor não altera revisão`() {
        val state = type(EditorState.Empty, "abc")

        assertEquals(state.revision, state.moveCursor(CursorMove.HOME).selectAll().revision)
    }

    @Test
    fun `respeita tamanho máximo`() {
        val full = EditorState.Empty.insert("a".repeat(EditorState.MAX_LENGTH))

        assertSame(full, full.insert("b"))
    }

    @Test
    fun `detecta início de frase`() {
        assertTrue(EditorState.Empty.atSentenceStart)
        assertTrue(type(EditorState.Empty, "Oi. ").atSentenceStart)
        assertFalse(type(EditorState.Empty, "Oi").atSentenceStart)
        assertFalse(type(EditorState.Empty, "Oi.").atSentenceStart)
    }

    @Test
    fun `restaura rascunho salvo com seleção ajustada`() {
        val state = EditorState.restore(Draft("abc", revision = 9), TextSelection(1, 99))

        assertEquals(9, state.revision)
        assertEquals(TextSelection(1, 3), state.selection)
        assertFalse(state.canUndo)
    }
}
