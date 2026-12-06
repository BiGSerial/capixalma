package br.com.capixalma.engine.prediction.neural

import br.com.capixalma.engine.prediction.Vocabulary

/**
 * Grafia antes de o texto chegar ao modelo de frases:
 * - [forPrompt]: o modelo entende melhor "Eu quero água" que "Eu qero agua"; palavras
 *   completas inexistentes viram a correção mais provável SÓ no contexto enviado ao modelo
 *   (o rascunho da pessoa não muda);
 * - [forMemory]: o aprendizado não guarda erros. Acento esquecido é corrigido ("voce" → "você");
 *   qualquer outra palavra inexistente descarta a mensagem da memória.
 *
 * Palavra com maiúscula no meio da frase é tratada como nome e fica como está.
 */
public object SpellingRepair {
    private val WORD = Regex("""[\p{L}]+(?:-[\p{L}]+)*""")

    public fun forPrompt(draft: String, vocabulary: Vocabulary): String {
        val partialStart = if (draft.isEmpty() || !draft.last().isLetter()) draft.length else draft.indexOfLast { !it.isLetter() && it != '-' } + 1
        return replaceWords(draft, partialStart) { word, _ ->
            if (vocabulary.isWord(word)) word else vocabulary.corrections(word, 1).firstOrNull()?.let { matchCase(it, word) } ?: word
        } ?: draft
    }

    public fun forMemory(text: String, vocabulary: Vocabulary): String? =
        replaceWords(text, text.length) { word, _ ->
            when {
                vocabulary.isWord(word) -> word
                else -> vocabulary.corrections(word, 1).firstOrNull()
                    ?.takeIf { fold(it) == fold(word) }
                    ?.let { matchCase(it, word) }
            }
        }

    /** Aplica [fix] às palavras antes de [limit]; null se [fix] recusar alguma (devolver null). */
    private inline fun replaceWords(text: String, limit: Int, fix: (String, Int) -> String?): String? {
        val out = StringBuilder()
        var last = 0
        for (m in WORD.findAll(text)) {
            if (m.range.last >= limit) break
            val word = m.value
            val before = text.substring(0, m.range.first).trimEnd()
            val sentenceStart = before.isEmpty() || before.last() in ".!?\n"
            val name = word.first().isUpperCase() && !sentenceStart
            val replacement = if (name || word.length < 2) word else fix(word, m.range.first) ?: return null
            out.append(text, last, m.range.first).append(replacement)
            last = m.range.last + 1
        }
        return out.append(text, last, text.length).toString()
    }

    private fun matchCase(fixed: String, original: String): String =
        if (original.first().isUpperCase()) fixed.replaceFirstChar { it.titlecase() } else fixed

    private fun fold(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}
