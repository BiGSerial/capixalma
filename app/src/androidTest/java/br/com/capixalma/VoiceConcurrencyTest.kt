package br.com.capixalma

import android.os.Debug
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.capixalma.engine.piper.PiperParams
import br.com.capixalma.engine.piper.VoiceStore
import br.com.capixalma.engine.piper.createPiperSynthesizer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.roundToInt

/**
 * Mede a voz Piper com a tela principal aberta, em rodadas, para comparar com e sem um processo
 * concorrente (ex.: a sonda de LLM em ml/device, executada via adb ao mesmo tempo). Não roda no CI:
 * exige voz instalada no aparelho. Argumentos (am instrument -e): voice, rounds, label.
 * Grava files/bench/concurrency-<label>.json. Frases genéricas, sem dados pessoais.
 */
@RunWith(AndroidJUnit4::class)
class VoiceConcurrencyTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val args = InstrumentationRegistry.getArguments()
    private val out = File(context.getExternalFilesDir(null), "bench").apply { mkdirs() }

    private val sentences = listOf(
        "Bom dia! Tudo bem com você?",
        "Quero água, por favor.",
        "Estou com dor nas costas desde ontem.",
        "Podemos começar a reunião agora?",
        "Mãe, já almocei, pode ficar tranquila.",
        "Que saudade, vamos marcar alguma coisa no fim de semana.",
        "Não, obrigado. Prefiro ficar em casa hoje.",
        "Preciso sair mais cedo para uma consulta médica.",
    )

    @Test
    fun vozComTelaAberta() {
        val voiceId = args.getString("voice") ?: "pt_BR-cadu-medium-int8"
        val rounds = args.getString("rounds")?.toInt() ?: 3
        val label = args.getString("label") ?: "sozinho"
        val store = VoiceStore(File(context.noBackupFilesDir, "piper"), context.cacheDir)
        val voice = store.installed().firstOrNull { it.spec.id == voiceId }
        assumeTrue("voz $voiceId não instalada", voice != null)

        val results = JSONArray()
        ActivityScenario.launch(MainActivity::class.java).use {
            instrumentation.waitForIdleSync()
            val loadStart = SystemClock.elapsedRealtime()
            val synth = createPiperSynthesizer(voice!!, PiperParams())
            val loadMs = SystemClock.elapsedRealtime() - loadStart
            results.put(JSONObject().put("kind", "load").put("voice", voiceId).put("loadMs", loadMs).put("pssKb", Debug.getPss()))
            repeat(rounds) { round ->
                sentences.forEachIndexed { i, text ->
                    val start = SystemClock.elapsedRealtime()
                    var first = -1L
                    var samples = 0L
                    synth.generate(text, 1.0f) { chunk ->
                        if (first < 0) first = SystemClock.elapsedRealtime() - start
                        samples += chunk.size
                        true
                    }
                    val total = SystemClock.elapsedRealtime() - start
                    val audioMs = samples * 1000L / synth.sampleRate
                    results.put(
                        JSONObject().put("kind", "speak").put("round", round).put("sentence", i)
                            .put("firstAudioMs", first).put("totalMs", total).put("audioMs", audioMs)
                            .put("rtf", if (audioMs > 0) (total.toDouble() / audioMs * 100).roundToInt() / 100.0 else -1.0)
                            .put("pssKb", Debug.getPss()).put("memAvailableKb", memAvailableKb()),
                    )
                }
            }
            synth.release()
        }
        File(out, "concurrency-$label.json").writeText(results.toString(2))
    }

    private fun memAvailableKb(): Long =
        File("/proc/meminfo").readLines().first { it.startsWith("MemAvailable:") }.filter(Char::isDigit).toLong()
}
