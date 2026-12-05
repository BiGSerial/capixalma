package br.com.capixalma.engine.prediction

import java.text.Normalizer
import java.util.Locale

/** Utilitários de texto: normalização, tokens e frases. Nunca registra o texto. */
internal object Text {
    val LOCALE: Locale = Locale.forLanguageTag("pt-BR")
    private val MARKS = Regex("\\p{M}+")
    private val SENTENCE_END = charArrayOf('.', '!', '?', '\n')
    const val SENTENCE_START = "<s>"
    const val COMMA = ","

    /** Minúsculas sem acentos, para comparar prefixos digitados sem acento ("agua" → "água"). */
    fun fold(text: String): String = MARKS.replace(Normalizer.normalize(text.lowercase(LOCALE), Normalizer.Form.NFD), "")

    fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '-' || c == '\''

    /**
     * Separa o texto antes do cursor em: tokens completos da frase atual (minúsculos, com
     * vírgula como token), o prefixo em edição (palavra colada no cursor) e onde ele começa.
     */
    fun analyze(text: String, cursor: Int): Context {
        val before = text.substring(0, cursor)
        var prefixStart = cursor
        while (prefixStart > 0 && isWordChar(before[prefixStart - 1])) prefixStart--
        val prefix = before.substring(prefixStart)
        val head = before.substring(0, prefixStart)
        val sentenceStartIndex = head.indexOfLast { it in SENTENCE_END } + 1
        val sentence = head.substring(sentenceStartIndex)
        val tokens = ArrayList<Token>()
        var index = 0
        while (index < sentence.length) {
            val c = sentence[index]
            when {
                isWordChar(c) -> {
                    val startIndex = index
                    while (index < sentence.length && isWordChar(sentence[index])) index++
                    tokens += Token(sentence.substring(startIndex, index).lowercase(LOCALE), sentenceStartIndex + startIndex)
                }
                c == ',' || c == ';' || c == ':' -> {
                    tokens += Token(COMMA, sentenceStartIndex + index)
                    index++
                }
                else -> index++
            }
        }
        return Context(tokens, prefix, prefixStart)
    }

    /** Frases do texto como listas de tokens (para aprendizado e n-gramas), com pontuação final como token. */
    fun sentences(text: String): List<List<String>> {
        val result = ArrayList<List<String>>()
        var current = ArrayList<String>()
        var index = 0
        while (index < text.length) {
            val c = text[index]
            when {
                isWordChar(c) -> {
                    val startIndex = index
                    while (index < text.length && isWordChar(text[index])) index++
                    current += text.substring(startIndex, index).lowercase(LOCALE)
                }
                c == ',' || c == ';' || c == ':' -> {
                    current += COMMA
                    index++
                }
                c in SENTENCE_END -> {
                    if (c != '\n') current += c.toString()
                    if (current.isNotEmpty()) result += current
                    current = ArrayList()
                    index++
                }
                else -> index++
            }
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    fun capitalize(text: String): String = text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(LOCALE) else it.toString() }

    data class Token(val word: String, val start: Int)

    data class Context(val tokens: List<Token>, val prefix: String, val prefixStart: Int) {
        val words: List<String> get() = tokens.map { it.word }
    }
}
