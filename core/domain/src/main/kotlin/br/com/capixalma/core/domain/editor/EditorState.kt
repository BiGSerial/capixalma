package br.com.capixalma.core.domain.editor

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.EditResult
import br.com.capixalma.core.domain.TextRange

/**
 * Seleção com âncora (onde começou) e foco (onde está o cursor). Quando
 * colapsada, `anchor == focus` é a posição do cursor.
 */
public data class TextSelection(val anchor: Int, val focus: Int) {
    val start: Int get() = minOf(anchor, focus)
    val end: Int get() = maxOf(anchor, focus)
    val isCollapsed: Boolean get() = anchor == focus

    public companion object {
        public fun cursor(offset: Int): TextSelection = TextSelection(offset, offset)
    }
}

public enum class CursorMove { LEFT, RIGHT, WORD_LEFT, WORD_RIGHT, HOME, END }

/**
 * Estado imutável do compositor: rascunho, seleção e histórico de desfazer.
 *
 * Toda alteração de texto passa por [Draft.replace], então a revisão só cresce,
 * inclusive ao desfazer. Movimentos de cursor não mudam a revisão.
 * O histórico fica só em memória e não é persistido (sem histórico de conversas).
 */
public class EditorState private constructor(
    public val draft: Draft,
    public val selection: TextSelection,
    private val undoStack: List<Snapshot>,
    private val redoStack: List<Snapshot>,
    private val lastEdit: EditKind,
) {
    public val text: String get() = draft.text
    public val revision: Long get() = draft.revision
    public val canUndo: Boolean get() = undoStack.isNotEmpty()
    public val canRedo: Boolean get() = redoStack.isNotEmpty()
    public val selectedText: String get() = text.substring(selection.start, selection.end)

    /** Verdadeiro no início do texto ou após fim de frase seguido de espaço. */
    public val atSentenceStart: Boolean
        get() {
            if (!selection.isCollapsed) return false
            val before = text.substring(0, selection.start).trimEnd()
            return before.isEmpty() || (before.last() in SENTENCE_END && before.length < selection.start)
        }

    /** Insere [value] no cursor, substituindo a seleção. Ignora se exceder [MAX_LENGTH]. */
    public fun insert(value: String): EditorState {
        if (value.isEmpty()) return this
        val newLength = text.length - (selection.end - selection.start) + value.length
        if (newLength > MAX_LENGTH) return this
        val kind = if (value.length == 1 && !value[0].isWhitespace() && selection.isCollapsed) {
            EditKind.TYPING
        } else {
            EditKind.OTHER
        }
        return replace(selection.start, selection.end, value, kind)
    }

    /**
     * Insere uma frase pronta no cursor, sem sobrescrever o rascunho:
     * acrescenta um espaço antes se o texto anterior não terminar em espaço.
     */
    public fun insertPhrase(phrase: String): EditorState {
        val trimmed = phrase.trim()
        if (trimmed.isEmpty()) return this
        val before = text.substring(0, selection.start)
        val prefix = if (before.isEmpty() || before.last().isWhitespace()) "" else " "
        return insert(prefix + trimmed)
    }

    public fun deleteBackward(): EditorState = when {
        !selection.isCollapsed -> replace(selection.start, selection.end, "", EditKind.DELETE)
        selection.start == 0 -> this
        else -> replace(TextBoundaries.previousGrapheme(text, selection.start), selection.start, "", EditKind.DELETE)
    }

    public fun deleteForward(): EditorState = when {
        !selection.isCollapsed -> replace(selection.start, selection.end, "", EditKind.DELETE)
        selection.end == text.length -> this
        else -> replace(selection.end, TextBoundaries.nextGrapheme(text, selection.end), "", EditKind.DELETE)
    }

    /**
     * Aplica uma sugestão escolhida pelo usuário em `[start, end)` (ADR 0008).
     * Retorna null se [expectedRevision] não for a revisão atual, se o intervalo for inválido
     * ou se o limite de tamanho for excedido: sugestões obsoletas nunca alteram o texto.
     *
     * - Palavra: garante um espaço antes (se colada em outra palavra) e um depois, para que a
     *   próxima sugestão comece uma palavra nova.
     * - Pontuação: remove espaços antes do sinal e coloca um espaço depois.
     * Cada aplicação é uma etapa própria de desfazer.
     */
    public fun applySuggestion(start: Int, end: Int, value: String, punctuation: Boolean, expectedRevision: Long): EditorState? {
        if (expectedRevision != revision || start < 0 || end < start || end > text.length || value.isBlank()) return null
        var from = start
        if (punctuation) {
            while (from > 0 && text[from - 1] == ' ') from--
        }
        val before = text.substring(0, from)
        val after = text.substring(end)
        val lead = if (!punctuation && before.isNotEmpty() && !before.last().isWhitespace() && before.last() !in OPENERS) " " else ""
        val trail = if (after.isEmpty() || !after.first().isWhitespace()) " " else ""
        val inserted = lead + value.trim() + trail
        if (text.length - (end - from) + inserted.length > MAX_LENGTH) return null
        val next = replace(from, end, inserted, EditKind.OTHER)
        if (next === this) return null
        // Cursor depois do espaço seguinte (o já existente ou o inserido).
        val cursor = (from + inserted.length + if (trail.isEmpty()) 1 else 0).coerceAtMost(next.text.length)
        return EditorState(next.draft, TextSelection.cursor(cursor), next.undoStack, next.redoStack, EditKind.OTHER)
    }

    /** Apaga a palavra (ou sinal) antes do cursor, com os espaços que a seguem; seleção é apagada inteira. */
    public fun deleteWordBackward(): EditorState = when {
        !selection.isCollapsed -> replace(selection.start, selection.end, "", EditKind.DELETE)
        selection.start == 0 -> this
        else -> replace(TextBoundaries.previousWord(text, selection.start), selection.start, "", EditKind.OTHER)
    }

    /** Apaga tudo, mas pode ser desfeito. */
    public fun clear(): EditorState = if (text.isEmpty()) this else replace(0, text.length, "", EditKind.OTHER)

    public fun moveCursor(move: CursorMove, extendSelection: Boolean = false): EditorState {
        val focus = selection.focus
        val target = when {
            !extendSelection && !selection.isCollapsed && move == CursorMove.LEFT -> selection.start
            !extendSelection && !selection.isCollapsed && move == CursorMove.RIGHT -> selection.end
            else -> when (move) {
                CursorMove.LEFT -> TextBoundaries.previousGrapheme(text, focus)
                CursorMove.RIGHT -> TextBoundaries.nextGrapheme(text, focus)
                CursorMove.WORD_LEFT -> TextBoundaries.previousWord(text, focus)
                CursorMove.WORD_RIGHT -> TextBoundaries.nextWord(text, focus)
                CursorMove.HOME -> 0
                CursorMove.END -> text.length
            }
        }
        val newSelection = if (extendSelection) TextSelection(selection.anchor, target) else TextSelection.cursor(target)
        return withSelection(newSelection)
    }

    /** Posiciona o cursor (por exemplo, ao tocar no texto). */
    public fun setCursor(offset: Int): EditorState = withSelection(TextSelection.cursor(TextBoundaries.snap(text, offset)))

    public fun select(start: Int, end: Int): EditorState =
        withSelection(TextSelection(TextBoundaries.snap(text, start), TextBoundaries.snap(text, end)))

    public fun selectAll(): EditorState = withSelection(TextSelection(0, text.length))

    /** Seleciona a palavra sob o cursor; sem palavra, mantém o estado. */
    public fun selectWord(): EditorState {
        val word = TextBoundaries.wordAt(text, selection.focus) ?: return this
        return withSelection(TextSelection(word.first, word.last + 1))
    }

    public fun undo(): EditorState {
        val previous = undoStack.lastOrNull() ?: return this
        return restore(previous, undo = undoStack.dropLast(1), redo = redoStack + snapshot())
    }

    public fun redo(): EditorState {
        val next = redoStack.lastOrNull() ?: return this
        return restore(next, undo = undoStack + snapshot(), redo = redoStack.dropLast(1))
    }

    private fun restore(target: Snapshot, undo: List<Snapshot>, redo: List<Snapshot>): EditorState {
        val applied = draft.replace(TextRange(0, text.length), target.text, draft.revision) as EditResult.Applied
        return EditorState(applied.draft, target.selection, undo, redo, EditKind.OTHER)
    }

    private fun replace(start: Int, end: Int, value: String, kind: EditKind): EditorState {
        val result = draft.replace(TextRange(start, end), value, draft.revision)
        val newDraft = (result as? EditResult.Applied)?.draft ?: return this
        // Digitação contínua vira uma única etapa de desfazer (por palavra), para poupar toques.
        val coalesce = kind == EditKind.TYPING && lastEdit == EditKind.TYPING
        val newUndo = if (coalesce) undoStack else (undoStack + snapshot()).takeLast(MAX_UNDO)
        return EditorState(newDraft, TextSelection.cursor(start + value.length), newUndo, emptyList(), kind)
    }

    private fun withSelection(newSelection: TextSelection): EditorState {
        val clamped = TextSelection(newSelection.anchor.coerceIn(0, text.length), newSelection.focus.coerceIn(0, text.length))
        // Mover o cursor encerra a etapa de digitação atual.
        return EditorState(draft, clamped, undoStack, redoStack, EditKind.OTHER)
    }

    private fun snapshot() = Snapshot(text, selection)

    override fun equals(other: Any?): Boolean =
        other is EditorState && draft == other.draft && selection == other.selection &&
            undoStack == other.undoStack && redoStack == other.redoStack

    override fun hashCode(): Int = 31 * draft.hashCode() + selection.hashCode()

    override fun toString(): String = "EditorState(length=${text.length}, revision=$revision, selection=$selection)"

    private data class Snapshot(val text: String, val selection: TextSelection)

    private enum class EditKind { TYPING, DELETE, OTHER }

    public companion object {
        public const val MAX_LENGTH: Int = 2_000
        public const val MAX_UNDO: Int = 100
        private val SENTENCE_END = charArrayOf('.', '!', '?', '\n')
        private val OPENERS = charArrayOf('(', '"', '“', '\n')

        /** Restaura um rascunho salvo; a seleção é ajustada ao texto. */
        public fun restore(draft: Draft, selection: TextSelection = TextSelection.cursor(draft.text.length)): EditorState {
            val length = draft.text.length
            val safe = TextSelection(selection.anchor.coerceIn(0, length), selection.focus.coerceIn(0, length))
            return EditorState(draft, safe, emptyList(), emptyList(), EditKind.OTHER)
        }

        public val Empty: EditorState = restore(Draft())
    }
}
