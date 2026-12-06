package br.com.capixalma.engine.prediction.neural

import br.com.capixalma.core.domain.TextRange
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionKind
import br.com.capixalma.core.domain.prediction.SuggestionSource

/**
 * Converte continuações brutas de um modelo local (decodificação por ramos) em sugestões
 * aplicáveis pelo editor: corta em até [maxWords] palavras, descarta a última palavra de um
 * ramo interrompido, aplica o [NeuralContract] e calcula o trecho a substituir (a palavra
 * parcial antes do cursor é completada, nunca o texto já confirmado).
 *
 * Mesma regra de corte de ml/aacbench (HFEngine._branch / GGUFEngine).
 */
public object NeuralContinuations {
    private const val SENTENCE_END = ".!?"

    /** Mesma lista de ml/aacbench/engines.py (DANGLING). */
    private val DANGLING = setOf(
        "de", "do", "da", "dos", "das", "em", "no", "na", "nos", "nas", "com", "para", "pra", "por", "pelo", "pela",
        "a", "o", "as", "os", "um", "uma", "ao", "à", "aos", "às", "que", "e", "ou", "meu", "minha", "sem",
    )

    /** Ramo devolvido pelo motor: texto gerado e se terminou naturalmente (fim de frase/texto). */
    public data class Branch(val text: String, val finished: Boolean)

    public fun cut(branch: Branch, maxWords: Int): String? {
        var piece = branch.text
        var finished = branch.finished
        for (i in piece.indices) {
            if (piece[i] in SENTENCE_END && (i + 1 == piece.length || piece[i + 1] == ' ')) {
                piece = piece.substring(0, i + 1)
                finished = true
                break
            }
        }
        val lead = piece.takeWhile { it == ' ' }
        var body = piece.trim().split(' ').filter { it.isNotEmpty() }
        val ended = piece.trimEnd().lastOrNull()?.let { it in SENTENCE_END } == true
        val truncated = body.size > maxWords || (!finished && !ended && body.size > 1)
        if (body.size > maxWords) body = body.take(maxWords)
        else if (!finished && !ended && body.size > 1) body = body.dropLast(1)
        // Frase cortada não termina em conectivo solto ("de um copo de" → "de um copo").
        if (truncated) while (body.size > 1 && body.last().lowercase() in DANGLING) body = body.dropLast(1)
        val out = (lead + body.joinToString(" ")).trimEnd(' ', ',', ';', ':')
        return out.takeIf { it.isNotBlank() }
    }

    /** [learned]: mensagens que a pessoa já falou (aprendizado opt-in), para o [NeuralContract]. */
    public fun toSuggestions(
        request: PredictionRequest,
        branches: List<Branch>,
        maxWords: Int = 4,
        baseScore: Double = 1_000.0,
        learned: String = "",
        isWord: (String) -> Boolean = { true },
    ): List<Suggestion> {
        val draft = request.text.substring(0, request.cursor)
        val endsWithSpace = draft.isNotEmpty() && draft.last().isWhitespace()
        val wordStart = draft.indexOfLast { it.isWhitespace() } + 1
        val partial = if (endsWithSpace) "" else draft.substring(wordStart)
        val seen = HashSet<String>()
        val out = mutableListOf<Suggestion>()
        branches.forEach { branch ->
            val c = cut(branch, maxWords) ?: return@forEach
            val newWord = c.startsWith(" ")
            val (range, value) = when {
                // Rascunho termina em espaço: o modelo viu o texto sem o espaço e deve abrir palavra nova.
                endsWithSpace -> if (newWord) TextRange(request.cursor, request.cursor) to c.trim() else return@forEach
                newWord -> TextRange(request.cursor, request.cursor) to c.trim()
                // Continua a palavra parcial: substitui só ela.
                else -> TextRange(wordStart, request.cursor) to (partial + c).trim()
            }
            if (value.isEmpty() || value.first() in ",.;:!?") return@forEach
            val applied = draft.trimEnd() + c
            if (!NeuralContract.allowed(draft, applied, learned, isWord)) return@forEach
            val key = value.lowercase()
            if (!seen.add(key)) return@forEach
            val words = value.split(' ').count { it.isNotEmpty() }
            out += Suggestion(
                id = "n:$key",
                replacementRange = range,
                text = value,
                source = SuggestionSource.NEURAL,
                score = baseScore - out.size,
                revision = request.revision,
                kind = if (words >= 2) SuggestionKind.PHRASE else SuggestionKind.WORD,
            )
        }
        return out
    }
}
