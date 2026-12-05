package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.Suggestion
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Avaliação offline em frases que NÃO estão no corpus-semente (src/test/resources/eval-pt-BR.txt).
 *
 * Simula um usuário que, a cada palavra, escolhe a sugestão certa se ela estiver entre as
 * [SLOTS] posições; senão digita letra a letra (abrindo o teclado) até ela aparecer.
 * Compara com digitar tudo no teclado. É uma simulação idealizada (usuário que sempre acha
 * a sugestão): não mede tempo, esforço visual nem ganho clínico.
 */
class PredictionEvaluationTest {
    private val engine = SharedEngine.engine

    private fun suggest(text: String): List<Suggestion> =
        runBlocking { engine.suggest(PredictionRequest("pt-BR", text, 1, text.length, SLOTS)) }

    private data class Result(val actions: Int, val keyboard: Int, val steps: Int, val directHits: Int)

    private fun simulate(sentence: String): Result {
        val tokens = Text.sentences(sentence).single()
        var text = ""
        var actions = 0
        var steps = 0
        var hits = 0
        var i = 0
        while (i < tokens.size) {
            val target = tokens[i]
            steps++
            if (target in setOf(".", "?", "!", ",")) {
                actions++ // linha fixa de pontuação
                hits++
                text = text.trimEnd() + target + " "
                i++
                continue
            }
            val options = suggest(text).filterNot { it.kind.isPunctuation }
            val best = options.filter { matches(it.text, tokens, i) }.maxByOrNull { it.text.count { c -> c == ' ' } }
            if (best != null) {
                actions++
                hits++
                text += best.text + " "
                i += best.text.count { it == ' ' } + 1
                continue
            }
            // Digita letra a letra (com o teclado aberto: +2 para abrir e voltar às sugestões).
            actions += 2
            var typed = ""
            var done = false
            for (c in target) {
                typed += c
                actions++
                val completion = suggest(text + typed).filterNot { it.kind.isPunctuation }.firstOrNull { it.text.lowercase() == target }
                if (completion != null && typed.length < target.length) {
                    actions++
                    done = true
                    break
                }
            }
            if (!done) actions++ // espaço
            text += target + " "
            i++
        }
        return Result(actions, sentence.length, steps, hits)
    }

    private fun matches(candidate: String, tokens: List<String>, from: Int): Boolean {
        val parts = candidate.lowercase().split(' ')
        return parts.indices.all { k -> tokens.getOrNull(from + k) == parts[k] }
    }

    @Test
    fun `avaliação em frases fora do corpus`() {
        val sentences = javaClass.getResourceAsStream("/eval-pt-BR.txt")!!.bufferedReader().readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
        val results = sentences.map(::simulate)
        val actions = results.sumOf { it.actions }
        val keyboard = results.sumOf { it.keyboard }
        val steps = results.sumOf { it.steps }
        val hits = results.sumOf { it.directHits }

        // Latência na JVM do computador de desenvolvimento (não é a medida do tablet).
        val contexts = sentences.flatMap { s -> s.indices.filter { s[it] == ' ' }.map { s.substring(0, it + 1) } + "" }
        repeat(2) { contexts.forEach(::suggest) } // aquecimento
        val latencies = contexts.map { c -> val t = System.nanoTime(); suggest(c); (System.nanoTime() - t) / 1e6 }.sorted()
        fun pct(p: Double) = latencies[((latencies.size - 1) * p).toInt()]

        val report = buildString {
            appendLine("Avaliação de predição — ${sentences.size} frases fora do corpus, $SLOTS posições")
            appendLine("Ações com predição: $actions | ações só no teclado: $keyboard | economia: ${"%.1f".format(100.0 * (keyboard - actions) / keyboard)}%")
            appendLine("Ações por frase: predição ${"%.2f".format(actions.toDouble() / sentences.size)} | teclado ${"%.2f".format(keyboard.toDouble() / sentences.size)}")
            appendLine("Sugestões úteis (palavra certa sem digitar): $hits/$steps = ${"%.1f".format(100.0 * hits / steps)}%")
            appendLine("Latência JVM (ms) p50=${"%.2f".format(pct(0.5))} p95=${"%.2f".format(pct(0.95))} max=${"%.2f".format(latencies.last())} (n=${latencies.size})")
        }
        File("build/reports").mkdirs()
        File("build/reports/prediction-eval.txt").writeText(report)
        println(report)

        assertTrue(actions < keyboard, report)
        assertTrue(hits.toDouble() / steps > 0.5, report)
    }

    private companion object {
        const val SLOTS = 12
    }
}
