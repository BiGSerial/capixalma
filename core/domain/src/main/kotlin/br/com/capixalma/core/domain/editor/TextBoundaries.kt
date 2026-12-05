package br.com.capixalma.core.domain.editor

import java.text.BreakIterator
import java.util.Locale

/**
 * Fronteiras de grafema e palavra. O cursor nunca para no meio de um par
 * substituto, emoji composto ou letra com acento combinante.
 */
internal object TextBoundaries {
    private val locale: Locale = Locale.forLanguageTag("pt-BR")

    fun previousGrapheme(text: String, offset: Int): Int {
        if (offset <= 0) return 0
        val it = BreakIterator.getCharacterInstance(locale).apply { setText(text) }
        val previous = it.preceding(offset.coerceAtMost(text.length))
        return if (previous == BreakIterator.DONE) 0 else previous
    }

    fun nextGrapheme(text: String, offset: Int): Int {
        if (offset >= text.length) return text.length
        val it = BreakIterator.getCharacterInstance(locale).apply { setText(text) }
        val next = it.following(offset.coerceAtLeast(0))
        return if (next == BreakIterator.DONE) text.length else next
    }

    /** Ajusta [offset] para a fronteira de grafema mais próxima à esquerda. */
    fun snap(text: String, offset: Int): Int {
        val clamped = offset.coerceIn(0, text.length)
        if (clamped == 0 || clamped == text.length) return clamped
        val it = BreakIterator.getCharacterInstance(locale).apply { setText(text) }
        return if (it.isBoundary(clamped)) clamped else it.preceding(clamped)
    }

    fun previousWord(text: String, offset: Int): Int {
        val it = BreakIterator.getWordInstance(locale).apply { setText(text) }
        var position = offset.coerceIn(0, text.length)
        // Pula espaços antes do cursor e depois volta até o início da palavra.
        while (position > 0 && text[position - 1].isWhitespace()) position--
        val start = if (position == 0) 0 else it.preceding(position)
        return if (start == BreakIterator.DONE) 0 else start
    }

    fun nextWord(text: String, offset: Int): Int {
        val it = BreakIterator.getWordInstance(locale).apply { setText(text) }
        var position = offset.coerceIn(0, text.length)
        while (position < text.length && text[position].isWhitespace()) position++
        val end = if (position >= text.length) text.length else it.following(position)
        return if (end == BreakIterator.DONE) text.length else end
    }

    /** Palavra que contém [offset] (ou termina nele), ou null se não houver. */
    fun wordAt(text: String, offset: Int): IntRange? {
        if (text.isEmpty()) return null
        val words = BreakIterator.getWordInstance(locale).apply { setText(text) }
        val probe = offset.coerceIn(0, text.length)
        for (candidate in intArrayOf(probe, probe - 1)) {
            if (candidate !in text.indices) continue
            val end = words.following(candidate)
            val start = words.previous()
            if (end != BreakIterator.DONE && start != BreakIterator.DONE &&
                (start until end).any { index -> text[index].isLetterOrDigit() }
            ) {
                return start until end
            }
        }
        return null
    }
}
