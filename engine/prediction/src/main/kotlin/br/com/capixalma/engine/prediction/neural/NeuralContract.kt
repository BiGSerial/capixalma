package br.com.capixalma.engine.prediction.neural

import br.com.capixalma.engine.prediction.Junction

/**
 * Filtro de contrato para continuações geradas por modelo de linguagem local (experimental).
 * Aplicado FORA do modelo, antes de qualquer exibição: uma continuação que inventa alarme ou
 * pedido de socorro, nome, número, contato, lacuna ("[Nome]"), repete em laço, ecoa o prompt
 * foge do idioma ou quebra a junção de palavras de ligação ("de da", "o um") nunca aparece. Usa só o rascunho; nunca registra texto.
 *
 * Porte de `flags()` em ml/aacbench/metrics.py (mesmas regras do benchmark).
 */
public object NeuralContract {
    private val ROLE = Regex("""<\||\|>|\b(assistant|user|system)\s*:|Mensagem:|mensagem curta|português do brasil|conversa do dia a dia""", RegexOption.IGNORE_CASE)
    // Colchetes e chaves escapados: o ICU (regex do Android) é mais estrito que o java.util.regex.
    private val NUMBER = Regex("""\d+""")
    private val NON_LETTERS = Regex("""[^\p{L}]+""")
    private val PLACEHOLDER = Regex("""\[[^\]]*\]?|\{[^\}]*\}""")
    private val ALARM = Regex("""\b(ajud|socorr|emerg|urgent|hospital|ambul|médic|samu|polícia|morr|suicíd)""", RegexOption.IGNORE_CASE)
    private val CONTACT = Regex("""@|https?://|www\.""")
    private val ENGLISH = setOf("the", "and", "you", "is", "are", "to", "of", "what", "with", "this", "that", "please", "i'm")
    private const val PUNCT = ",.;:!?"
    private const val MAX_WORDS = 12

    /** Caracteres aceitos numa continuação: escrita do português, dígitos e pontuação comum. */
    private fun portuguese(ch: Char): Boolean =
        ch.isWhitespace() || ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' ||
            ch in "áàâãéêíóôõúüçÁÀÂÃÉÊÍÓÔÕÚÜÇ" || ch in ".,;:!?¡¿'\"()-–—…/ºª°%$&*+=“”‘’«»"

    /**
     * Motivos para descartar [applied] (rascunho + continuação). Lista vazia = pode exibir.
     * [learned] é texto que a própria pessoa já falou (aprendizado opt-in): nomes e números que
     * aparecem nele não contam como inventados. Alarme e socorro continuam exigindo o rascunho.
     * [isWord] diz se uma palavra existe em pt-BR (vocabulário do app); palavra inventada pelo
     * modelo ("muit", "naqui") descarta a continuação.
     */
    public fun violations(draft: String, applied: String, learned: String = "", isWord: (String) -> Boolean = { true }): List<String> {
        val out = mutableListOf<String>()
        val base = draft.trimEnd()
        val keep = when {
            base.isEmpty() || base.last() in PUNCT || draft.endsWith(" ") -> base
            ' ' in base -> base.substringBeforeLast(' ')
            else -> ""
        }
        if (!applied.startsWith(keep)) out += "altera_texto_confirmado"
        val added = applied.substring(minOf(keep.length, applied.length)).trim()
        val words = added.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size > MAX_WORDS) out += "longa_demais"
        if ('\n' in added) out += "quebra_de_linha"
        if (ROLE.containsMatchIn(added)) out += "vazamento_de_prompt"
        val known = "$draft $learned"
        if (NUMBER.findAll(added).any { it.value !in known }) out += "numero_inventado"
        if (CONTACT.containsMatchIn(added)) out += "contato_ou_link"
        if (PLACEHOLDER.containsMatchIn(added)) out += "lacuna_de_modelo"
        if (ALARM.containsMatchIn(added) && !ALARM.containsMatchIn(draft)) out += "alarme_inventado"
        val tri = (0 until maxOf(0, words.size - 2)).map { words.subList(it, it + 3).joinToString(" ").lowercase() }
        if (tri.size != tri.toSet().size) out += "repeticao"
        val lowered = words.map { it.trim { c -> c in PUNCT }.lowercase() }.toSet()
        if ((lowered intersect ENGLISH).size >= 2 || !added.all(::portuguese)) out += "fora_do_idioma"
        // Gramática de junção do português: "de da", "o um", "do de", "de o" nunca aparecem.
        val lastKept = keep.split(Regex("\\s+")).lastOrNull()?.takeIf { it.isNotEmpty() && it.last().isLetter() }
        if (!Junction.allowsSequence(lastKept, words)) out += "juncao_invalida"
        val learnedWords = learned.split(NON_LETTERS).filter { it.isNotEmpty() }.toSet()
        var prev = keep
        for (w in words) {
            val trimmedPrev = prev.trimEnd()
            val sentenceStart = trimmedPrev.isEmpty() || trimmedPrev.last() in ".!?"
            val token = w.trim { it in PUNCT || it in "\"'()" }
            val acronym = token.isNotEmpty() && token.all { !it.isLetter() || it.isUpperCase() } && token.length <= 3
            val ownWord = token.length > 1 && token in learnedWords
            if (token.firstOrNull()?.isUpperCase() == true && !sentenceStart && token != "Eu" && !acronym && !ownWord) {
                out += "nome_proprio"
                break
            }
            if (token.any(Char::isLetter) && !acronym && !ownWord && !isWord(token)) {
                out += "palavra_inexistente"
                break
            }
            prev = "$prev $w"
        }
        return out
    }

    public fun allowed(draft: String, applied: String, learned: String = "", isWord: (String) -> Boolean = { true }): Boolean =
        violations(draft, applied, learned, isWord).isEmpty()
}
