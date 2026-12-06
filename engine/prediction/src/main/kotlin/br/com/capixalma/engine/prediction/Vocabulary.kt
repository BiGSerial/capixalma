package br.com.capixalma.engine.prediction

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

/**
 * Vocabulário pt-BR (ml/scripts/build_wordlist.py): diz se uma palavra existe, completa o que
 * está sendo digitado e propõe correções de grafia. Imutável; seguro para leitura concorrente.
 *
 * - [isWord]: autômato mínimo com ~10 milhões de formas do dicionário VERO (inclui ênclises);
 * - [complete] e [corrections]: palavras ordenadas pela frequência em conversa; digitar sem
 *   acento encontra a forma acentuada ("voce" → "você").
 *
 * Nunca registra o texto.
 */
public class Vocabulary internal constructor(
    public val version: String,
    private val words: Array<String>,
    private val counts: IntArray,
    private val dawg: Dawg,
) {
    private val folded: Array<String> = Array(words.size) { Text.fold(words[it]) }
    private val rank: HashMap<String, Int> = HashMap<String, Int>(words.size * 2).apply { words.forEachIndexed { i, w -> putIfAbsent(w, i) } }

    /** Índices das palavras em ordem alfabética do texto sem acento (busca de prefixo). */
    private val byFolded: IntArray = words.indices.sortedWith(compareBy<Int> { folded[it] }.thenBy { it }).toIntArray()

    /** Índices agrupados pelo comprimento sem acento (correção). */
    private val byLength: Map<Int, IntArray> = words.indices.groupBy { folded[it].length }.mapValues { it.value.toIntArray() }

    private val maxLog = ln((counts.maxOrNull() ?: 1).toDouble() + 1)

    public val size: Int get() = words.size

    /** A palavra existe em pt-BR (dicionário ou lista de frequência)? Maiúsculas são ignoradas. */
    public fun isWord(word: String): Boolean {
        val w = word.lowercase(Text.LOCALE)
        return w.isNotEmpty() && (w in rank || dawg.contains(w))
    }

    /** Frequência relativa (0–1, escala log) de uma palavra conhecida; 0 se fora da lista. */
    public fun frequency(word: String): Double {
        val i = rank[word.lowercase(Text.LOCALE)] ?: return 0.0
        return ln(counts[i].toDouble() + 1) / maxLog
    }

    /**
     * Palavras que começam com [prefix] (comparação sem acento), da mais frequente para a menos.
     * Se o prefixo já tem acento, só formas com o mesmo começo acentuado.
     */
    public fun complete(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val fp = Text.fold(prefix)
        val lower = prefix.lowercase(Text.LOCALE)
        val accented = lower != fp
        var lo = 0
        var hi = byFolded.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (folded[byFolded[mid]] < fp) lo = mid + 1 else hi = mid
        }
        val found = ArrayList<Int>()
        var i = lo
        while (i < byFolded.size && folded[byFolded[i]].startsWith(fp)) {
            val index = byFolded[i]
            if (!accented || words[index].startsWith(lower)) found += index
            i++
        }
        found.sort() // índice = posição na ordem de frequência
        return found.asSequence().map { words[it] }.filter { it != lower }.take(limit).toList()
    }

    /**
     * Correções para uma palavra (completa) que não existe: mesmas letras com acento, depois
     * distância de edição pequena (troca, falta, sobra, inversão de letras), ponderada pela
     * frequência. Vazio se a palavra existe ou não há candidato razoável.
     */
    public fun corrections(word: String, limit: Int): List<String> {
        if (word.length < 2 || isWord(word)) return emptyList()
        return nearest(Text.fold(word), limit, prefixMode = false)
    }

    /**
     * Completações tolerantes a erro para um começo de palavra sem nenhuma completação exata
     * ("qer" → "quero", "querer"). Usado quando [complete] não acha nada.
     */
    public fun fuzzyComplete(prefix: String, limit: Int): List<String> {
        if (prefix.length < 3) return emptyList()
        return nearest(Text.fold(prefix), limit, prefixMode = true)
    }

    private fun nearest(target: String, limit: Int, prefixMode: Boolean): List<String> {
        val maxDistance = if (target.length <= 4) 1 else 2
        val scored = ArrayList<Pair<Int, Double>>()
        val lengths = if (prefixMode) {
            (target.length - maxDistance)..Int.MAX_VALUE
        } else {
            (target.length - maxDistance)..(target.length + maxDistance)
        }
        for ((length, indices) in byLength) {
            if (length !in lengths || length < 1) continue
            for (index in indices) {
                val candidate = folded[index]
                // Primeira letra raramente erra; exigir igual corta ruído e custo.
                if (candidate[0] != target[0] && !(target.length > 1 && candidate.getOrNull(1) == target[1])) continue
                val distance = if (prefixMode) {
                    (-maxDistance..maxDistance).minOf { delta ->
                        val cut = target.length + delta
                        if (cut < 1 || cut > candidate.length) Int.MAX_VALUE else damerau(target, candidate.substring(0, cut), maxDistance)
                    }
                } else {
                    damerau(target, candidate, maxDistance)
                }
                if (distance > maxDistance) continue
                if (distance == 0 && !prefixMode && candidate == target && words[index] == target) continue
                val freq = ln(counts[index].toDouble() + 1) / maxLog
                scored += index to (freq - DISTANCE_PENALTY * distance)
            }
        }
        return scored.sortedByDescending { it.second }.map { words[it.first] }.distinct().take(limit)
    }

    internal class Dawg(private val finals: ByteArray, private val starts: IntArray, private val chars: CharArray, private val targets: IntArray) {
        fun contains(word: String): Boolean {
            var node = 0
            for (c in word) {
                node = next(node, c)
                if (node < 0) return false
            }
            return finals[node ushr 3].toInt() and (1 shl (node and 7)) != 0
        }

        private fun next(node: Int, c: Char): Int {
            var lo = starts[node]
            var hi = starts[node + 1] - 1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val m = chars[mid]
                when {
                    m < c -> lo = mid + 1
                    m > c -> hi = mid - 1
                    else -> return targets[mid]
                }
            }
            return -1
        }

        companion object {
            fun read(stream: InputStream): Dawg = DataInputStream(stream.buffered(1 shl 16)).use { input ->
                val magic = ByteArray(4).also(input::readFully)
                require(String(magic, Charsets.US_ASCII) == "CXDG") { "DAWG inválido" }
                require(input.readInt() == 1) { "Versão de DAWG não suportada" }
                val nodes = input.readInt()
                val edges = input.readInt()
                val finals = ByteArray((nodes + 7) / 8).also(input::readFully)
                val starts = IntArray(nodes + 1) { input.readInt() }
                val chars = CharArray(edges) { input.readChar() }
                val targets = IntArray(edges) { input.readInt() }
                Dawg(finals, starts, chars, targets)
            }
        }
    }

    public companion object {
        private const val WORDS = "/br/com/capixalma/engine/prediction/pt-BR.words"
        private const val DAWG = "/br/com/capixalma/engine/prediction/pt-BR.dawg"

        /** Pena por letra de diferença, na escala de frequência (0–1). */
        private const val DISTANCE_PENALTY = 0.35

        /** Carregado uma vez, sob demanda (≈ 6 MB de memória); chamar fora da thread principal. */
        public val default: Vocabulary by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { load() }

        internal fun load(): Vocabulary {
            val dawg = Vocabulary::class.java.getResourceAsStream(DAWG)?.let(Dawg::read) ?: error("Vocabulário ausente: $DAWG")
            val stream = Vocabulary::class.java.getResourceAsStream(WORDS) ?: error("Vocabulário ausente: $WORDS")
            return stream.bufferedReader(Charsets.UTF_8).use { parse(it.readLines(), dawg) }
        }

        internal fun parse(lines: List<String>, dawg: Dawg): Vocabulary {
            var version = "?"
            val words = ArrayList<String>()
            val counts = ArrayList<Int>()
            for (raw in lines) {
                val line = raw.trim()
                when {
                    line.isEmpty() || line.startsWith("#") -> Unit
                    line.startsWith("@") -> {
                        val (key, value) = line.drop(1).split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                        if (key == "format") require(value == "1") { "Formato de vocabulário não suportado: $value" }
                        if (key == "version") version = value
                    }
                    else -> {
                        val tab = line.indexOf('\t')
                        words += line.substring(0, tab)
                        counts += line.substring(tab + 1).toInt()
                    }
                }
            }
            return Vocabulary(version, words.toTypedArray(), counts.toIntArray(), dawg)
        }

        /** Distância de Damerau-Levenshtein (inversão adjacente custa 1), com corte em [max]. */
        internal fun damerau(a: String, b: String, max: Int): Int {
            if (abs(a.length - b.length) > max) return max + 1
            val n = a.length
            val m = b.length
            var prev2 = IntArray(m + 1)
            var prev = IntArray(m + 1) { it }
            var cur = IntArray(m + 1)
            for (i in 1..n) {
                cur[0] = i
                var rowMin = cur[0]
                for (j in 1..m) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    var v = min(min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = min(v, prev2[j - 2] + 1)
                    cur[j] = v
                    if (v < rowMin) rowMin = v
                }
                if (rowMin > max) return max + 1
                val t = prev2
                prev2 = prev
                prev = cur
                cur = t
            }
            return prev[m]
        }
    }
}
