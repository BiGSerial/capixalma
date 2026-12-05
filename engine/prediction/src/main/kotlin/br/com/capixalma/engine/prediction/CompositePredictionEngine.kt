package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.TextRange
import br.com.capixalma.core.domain.prediction.PredictionEngine
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionKind
import br.com.capixalma.core.domain.prediction.SuggestionSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Orquestra motores de predição (ADR 0008):
 * - [primary] determinístico e local, com orçamento de tempo [primaryBudgetMillis];
 * - [augmenters] opcionais (ex.: inferência local futura), cada um com o próprio orçamento:
 *   se não responder a tempo, é ignorado e a resposta sai só com o primário;
 * - [fallback] estático, usado se o primário falhar ou estourar o tempo. A comunicação
 *   básica nunca depende de um motor funcionar.
 */
public class CompositePredictionEngine(
    private val primary: PredictionEngine,
    private val fallback: PredictionEngine = StaticPredictionEngine(),
    private val augmenters: List<Augmenter> = emptyList(),
    private val primaryBudgetMillis: Long = 400,
    private val onFailure: (reason: String) -> Unit = {},
) : PredictionEngine {
    /** Fonte adicional com peso e orçamento próprios. */
    public class Augmenter(public val engine: PredictionEngine, public val weight: Double, public val budgetMillis: Long)

    override suspend fun suggest(request: PredictionRequest): List<Suggestion> = coroutineScope {
        val extra = augmenters.map { augmenter ->
            async { runCatchingCancellable { withTimeoutOrNull(augmenter.budgetMillis) { augmenter.engine.suggest(request) } }.getOrNull().orEmpty() to augmenter.weight }
        }
        val main = runCatchingCancellable { withTimeoutOrNull(primaryBudgetMillis) { primary.suggest(request) } }
        val base = main.getOrNull() ?: run {
            onFailure(if (main.isFailure) "primary_error" else "primary_timeout")
            fallback.suggest(request)
        }
        val additions = extra.map { it.await() }
        if (additions.all { it.first.isEmpty() }) return@coroutineScope base
        merge(base, additions, request.limit)
    }

    private fun merge(base: List<Suggestion>, additions: List<Pair<List<Suggestion>, Double>>, limit: Int): List<Suggestion> {
        val (punctuation, words) = base.partition { it.kind.isPunctuation }
        val merged = LinkedHashMap<String, Suggestion>()
        words.forEach { merged[it.id] = it }
        for ((list, weight) in additions) {
            for (s in list.filterNot { it.kind.isPunctuation }) {
                val scaled = s.copy(score = s.score * weight)
                merged.merge(s.id, scaled) { a, b -> if (b.score > a.score) b else a }
            }
        }
        return merged.values.sortedWith(compareByDescending<Suggestion> { it.score }.thenBy { it.text }).take(limit) + punctuation
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * Contingência determinística sem léxico nem corpus: inícios de frase e pontuação.
 * Mantém a interface preditiva utilizável se o motor principal falhar.
 */
public class StaticPredictionEngine : PredictionEngine {
    override suspend fun suggest(request: PredictionRequest): List<Suggestion> {
        val before = request.text.substring(0, request.cursor)
        val atStart = before.isBlank() || before.trimEnd().last() in ".!?"
        val range = TextRange(request.cursor, request.cursor)
        val words = if (atStart) STARTERS else CONTINUATIONS
        val list = words.take(request.limit).mapIndexed { index, text ->
            Suggestion("w:${text.lowercase()}", range, text, SuggestionSource.FALLBACK, (words.size - index).toDouble(), request.revision)
        }
        val marks = if (atStart) emptyList() else listOf(".", "?", "!", ",").mapIndexed { index, mark ->
            Suggestion("p:$mark", range, mark, SuggestionSource.FALLBACK, (4 - index).toDouble(), request.revision, SuggestionKind.PUNCTUATION)
        }
        return list + marks
    }

    private companion object {
        val STARTERS = listOf("Eu", "Você", "Quero", "Preciso", "Estou", "Não", "Sim", "Por favor", "Obrigado", "Obrigada", "Ajuda", "Onde")
        val CONTINUATIONS = listOf("por favor", "agora", "não", "e", "com", "de", "para", "você", "água", "ajuda", "bem", "mais")
    }
}
