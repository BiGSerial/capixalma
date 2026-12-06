package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.prediction.LanguageLearner
import br.com.capixalma.core.domain.prediction.LearnedSequence
import br.com.capixalma.core.domain.prediction.LearningRepository
import br.com.capixalma.core.domain.prediction.SequenceKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.pow

/**
 * Modelo de sequência (trigramas com recuo simples) sobre o corpus-semente do projeto.
 * Imutável depois de construído; leitura concorrente segura.
 */
internal class NgramModel private constructor(
    private val counts: Map<String, Int>,
    private val contexts: Map<String, Int>,
) {
    /**
     * Probabilidade aproximada de [word] depois de [h2] [h1]. Sem unigrama: palavras que nunca
     * seguiram o contexto ficam com 0, para que a estatística não invente continuações.
     */
    fun probability(h2: String, h1: String, word: String): Double {
        val trigram = counts[key(h2, h1, word)] ?: 0
        if (trigram > 0) return trigram.toDouble() / (contexts[key(h2, h1)] ?: 1)
        val bigram = counts[key(h1, word)] ?: 0
        if (bigram > 0) return BACKOFF * bigram / (contexts[key(h1)] ?: 1)
        return 0.0
    }

    companion object {
        private const val BACKOFF = 0.4
        private const val RESOURCE = "/br/com/capixalma/engine/prediction/pt-BR.seed"

        fun key(vararg parts: String): String = parts.joinToString("\u0001")

        fun loadDefault(): NgramModel {
            val stream = NgramModel::class.java.getResourceAsStream(RESOURCE) ?: error("Corpus ausente: $RESOURCE")
            val lines = stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
                .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("@") }
            return build(lines.flatMap(Text::sentences))
        }

        fun build(sentences: List<List<String>>): NgramModel {
            val counts = HashMap<String, Int>()
            val contexts = HashMap<String, Int>()
            for (sentence in sentences) {
                val padded = listOf(Text.SENTENCE_START, Text.SENTENCE_START) + sentence
                for (i in 2 until padded.size) {
                    val (h2, h1, w) = Triple(padded[i - 2], padded[i - 1], padded[i])
                    counts.merge(key(h2, h1, w), 1, Int::plus)
                    counts.merge(key(h1, w), 1, Int::plus)
                    contexts.merge(key(h2, h1), 1, Int::plus)
                    contexts.merge(key(h1), 1, Int::plus)
                }
            }
            return NgramModel(counts, contexts)
        }
    }
}

/**
 * Aprendizado pessoal (ADR 0008): frequência e recência de sequências de palavras que o
 * usuário confirmou ao falar. Só aprende quando [enabled]; [forget] apaga memória e banco.
 * O texto nunca é registrado em log.
 */
public class PersonalModel(
    private val repository: LearningRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val halfLifeMillis: Long = 30L * 24 * 60 * 60 * 1000,
    /** A palavra existe em pt-BR? Sequências com palavra inexistente (erro de digitação) não são aprendidas. */
    private val isWord: (String) -> Boolean = { true },
) : LanguageLearner {
    @Volatile public var enabled: Boolean = false

    private val mutex = Mutex()

    @Volatile private var entries: Map<SequenceKey, LearnedSequence> = emptyMap()

    @Volatile private var contextTotals: Map<String, Int> = emptyMap()

    @Volatile private var byContext: Map<String, List<LearnedSequence>> = emptyMap()

    /** Carrega o histórico salvo (chamar uma vez, fora da thread principal). */
    public suspend fun load() {
        // Sequências gravadas antes do filtro de grafia: as que têm palavra inexistente são ignoradas.
        val loaded = repository.load().filter { e -> valid(e.key.next) && e.key.context.split(' ').all(::valid) }
        mutex.withLock { replace(loaded.associateBy { it.key }) }
    }

    override suspend fun learn(text: String) {
        if (!enabled) return
        val keys = sequences(text).filter { key -> valid(key.next) && key.context.split(' ').all(::valid) }
        if (keys.isEmpty()) return
        val now = clock()
        mutex.withLock {
            val updated = entries.toMutableMap()
            keys.forEach { key ->
                val previous = updated[key]
                updated[key] = LearnedSequence(key, (previous?.count ?: 0) + 1, now)
            }
            replace(updated)
        }
        repository.record(keys, now)
    }

    override suspend fun forget() {
        mutex.withLock { replace(emptyMap()) }
        repository.clear()
    }

    override suspend fun size(): Int = entries.size

    /** Pontuação pessoal de [word] depois de [h2] [h1], com decaimento por recência. */
    internal fun probability(h2: String, h1: String, word: String): Double {
        val snapshot = entries
        if (snapshot.isEmpty()) return 0.0
        val now = clock()
        snapshot[SequenceKey("$h2 $h1", word)]?.let { return share(it, "$h2 $h1", now) }
        snapshot[SequenceKey(h1, word)]?.let { return BACKOFF * share(it, h1, now) }
        return 0.0
    }

    private fun share(entry: LearnedSequence, context: String, now: Long): Double {
        val total = contextTotals[context] ?: entry.count
        val age = (now - entry.lastUsedMillis).coerceAtLeast(0)
        val recency = 0.5.pow(age.toDouble() / halfLifeMillis)
        return entry.count.toDouble() / total * recency
    }

    private fun replace(map: Map<SequenceKey, LearnedSequence>) {
        entries = map
        contextTotals = map.values.groupingBy { it.key.context }.fold(0) { acc, e -> acc + e.count }
        byContext = map.values.groupBy { it.key.context }
    }

    private fun valid(token: String): Boolean =
        token == Text.SENTENCE_START || token == Text.COMMA || token in SENTENCE_MARKS || isWord(token)

    /**
     * O que a pessoa costuma dizer depois de [h2] [h1]: palavras (e, quando ela repete sempre a
     * mesma sequência, expressões de até [maxWords] palavras), com a pontuação pessoal.
     * Com `<s> <s>` dá os inícios de frase preferidos ("Eu quero", "Bom dia").
     */
    internal fun continuations(h2: String, h1: String, limit: Int, maxWords: Int = 3): List<Pair<List<String>, Double>> {
        val map = byContext
        if (map.isEmpty()) return emptyList()
        val firsts = (map["$h2 $h1"].orEmpty() + map[h1].orEmpty())
            .map { it.key.next }
            .filter { it != Text.COMMA && it !in SENTENCE_MARKS }
            .distinct()
            .map { it to probability(h2, h1, it) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
        return firsts.map { (first, p) ->
            val words = mutableListOf(first)
            var prev2 = h1
            while (words.size < maxWords) {
                val last = words.last()
                val options = map["$prev2 $last"].orEmpty()
                val total = options.sumOf { it.count }
                val best = options.maxByOrNull { it.count } ?: break
                if (best.count < 2 || best.count < total * CHAIN_SHARE || best.key.next == Text.COMMA || best.key.next in SENTENCE_MARKS) break
                words += best.key.next
                prev2 = last
            }
            words to p
        }
    }

    internal companion object {
        private const val BACKOFF = 0.5
        private const val CHAIN_SHARE = 0.6
        private val SENTENCE_MARKS = setOf(".", "!", "?")

        /** Sequências (contexto de 1 e 2 palavras → próxima) de cada frase do texto. */
        fun sequences(text: String): List<SequenceKey> = Text.sentences(text).flatMap { sentence ->
            val padded = listOf(Text.SENTENCE_START, Text.SENTENCE_START) + sentence
            (2 until padded.size).flatMap { i ->
                listOf(
                    SequenceKey(padded[i - 1], padded[i]),
                    SequenceKey("${padded[i - 2]} ${padded[i - 1]}", padded[i]),
                )
            }
        }
    }
}
