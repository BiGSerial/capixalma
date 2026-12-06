package br.com.capixalma

import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.engine.prediction.RulePredictionEngine
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.ceil

/**
 * Medição no aparelho (ADR 0008): aquecimento, latência p50/p95 por pedido e memória (PSS)
 * do motor preditivo. Roda no processo do app (que também inicializa o próprio motor):
 * o PSS relevante é a diferença após GC, não o valor absoluto do processo. Frases genéricas, sem dados pessoais; resultado só em files/bench.
 * Imprime métricas numéricas no logcat (tag CapixalmaBench), nunca o texto.
 */
@RunWith(AndroidJUnit4::class)
class PredictionBenchmarkTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun latenciaEMemoriaDoMotor() = runBlocking {
        settle()
        val pssBefore = Debug.getPss()
        val warmStart = SystemClock.elapsedRealtimeNanos()
        val engine = RulePredictionEngine().also { it.warmUp() }
        val warmUpMs = (SystemClock.elapsedRealtimeNanos() - warmStart) / 1e6
        val vocabularyStart = SystemClock.elapsedRealtimeNanos()
        engine.warmUpVocabulary()
        val vocabularyMs = (SystemClock.elapsedRealtimeNanos() - vocabularyStart) / 1e6
        val pssPeak = Debug.getPss()
        settle()
        val pssAfter = Debug.getPss()

        val inputs = SENTENCES.flatMap { sentence ->
            // Todos os prefixos em fronteira de palavra e um prefixo parcial por palavra.
            sentence.indices.filter { it == 0 || sentence[it - 1] == ' ' }.flatMap { i -> listOf(sentence.substring(0, i), sentence.substring(0, minOf(i + 2, sentence.length))) }
        }
        repeat(3) { inputs.forEach { engine.suggest(PredictionRequest("pt-BR", it, 1, it.length, 12)) } } // JIT
        val samples = mutableListOf<Double>()
        repeat(5) {
            inputs.forEach { text ->
                val t = SystemClock.elapsedRealtimeNanos()
                engine.suggest(PredictionRequest("pt-BR", text, 1, text.length, 12))
                samples += (SystemClock.elapsedRealtimeNanos() - t) / 1e6
            }
        }
        samples.sort()
        fun pct(p: Double) = samples[(ceil(p * samples.size).toInt() - 1).coerceIn(0, samples.lastIndex)]
        val result = JSONObject()
            .put("n", samples.size)
            .put("warmup_ms", warmUpMs)
            .put("vocabulary_warmup_ms", vocabularyMs)
            .put("p50_ms", pct(0.50))
            .put("p95_ms", pct(0.95))
            .put("p99_ms", pct(0.99))
            .put("max_ms", samples.last())
            .put("pss_before_kb", pssBefore)
            .put("pss_peak_kb", pssPeak)
            .put("pss_after_gc_kb", pssAfter)
            .put("pss_delta_after_gc_kb", pssAfter - pssBefore)
        Log.i("CapixalmaBench", "prediction $result")
        File(context.getExternalFilesDir(null), "bench").apply { mkdirs() }.resolve("prediction.json").writeText(result.toString(2))
        check(engine.toString().isNotEmpty()) // mantém o motor vivo até medir
        check(pct(0.95) < 200) { "p95 acima da meta de 200 ms: ${pct(0.95)}" }
    }

    /** GC explícito só para medir o que o motor retém (não o lixo temporário da carga). */
    private fun settle() {
        repeat(3) {
            Runtime.getRuntime().gc()
            System.runFinalization()
            Thread.sleep(200)
        }
    }

    private companion object {
        val SENTENCES = listOf(
            "Eu gostaria de beber um copo de água.",
            "Estou com dor na cabeça.",
            "Você pode me ajudar?",
            "Nós vamos sair amanhã de manhã.",
            "Onde está o meu remédio?",
            "Não quero comer agora, obrigado.",
            "Preciso ir ao banheiro.",
            "Ela está cansada hoje.",
            "Quero assistir televisão na sala.",
            "Bom dia, tudo bem com você?",
            // Erros de digitação: exercitam correção e completação tolerante (vocabulário amplo).
            "Eu qero ir na fisioterapia amanha.",
            "Voce pode chamar minha fmailia?",
            "Presiso tomar o remedio da presao.",
        )
    }
}
