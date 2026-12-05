package br.com.capixalma

import android.os.Debug
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.capixalma.engine.piper.InstallResult
import br.com.capixalma.engine.piper.PiperParams
import br.com.capixalma.engine.piper.VoiceCatalog
import br.com.capixalma.engine.piper.VoicePackageInstaller
import br.com.capixalma.engine.piper.VoiceStore
import br.com.capixalma.engine.piper.createPiperSynthesizer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Benchmark comparativo Piper × Android TTS no aparelho (não roda no CI: exige pacotes em
 * Android/data/<app>/files/voice-packages). Grava WAVs e results.json em files/bench para
 * análise acústica e avaliação auditiva humana. Frases genéricas, sem dados pessoais.
 */
@RunWith(AndroidJUnit4::class)
class VoiceBenchmarkTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val packagesDir = File(context.getExternalFilesDir(null), "voice-packages")
    private val out = File(context.getExternalFilesDir(null), "bench").apply { mkdirs() }
    private val results = JSONArray()

    private val sentences = listOf(
        "s01" to "Você vai sair agora.",
        "s02" to "Você vai sair agora?",
        "s03" to "Você vai sair agora!",
        "s04" to "Está com fome?",
        "s05" to "Que horas são?",
        "s06" to "Quero água, por favor.",
        "s07" to "Não, obrigado. Prefiro ficar em casa hoje.",
        "s08" to "Espere um momento, estou escrevendo; logo termino a frase.",
        "s09" to "Avó, avô, pé, café, maçã, coração, pão, açúcar.",
        "s10" to "São 15 horas e 30 minutos.",
        "s11" to "Olá! Tudo bem com você?",
        "s12" to "Eu te amo.",
        // Controle: repetição de s01 mede a variação natural (o Piper é estocástico).
        "s01r" to "Você vai sair agora.",
    )

    @Test
    fun compararVozes() {
        val packages = packagesDir.listFiles { f -> f.name.endsWith(".zip") }.orEmpty().sortedBy { it.name }
        assumeTrue("Sem pacotes de voz em $packagesDir", packages.isNotEmpty())
        val store = VoiceStore(File(context.noBackupFilesDir, "piper"), context.cacheDir)
        val installer = VoicePackageInstaller(store)
        packages.forEach { zip ->
            val started = SystemClock.elapsedRealtime()
            val result = zip.inputStream().use(installer::install)
            results.put(JSONObject().put("kind", "install").put("file", zip.name).put("result", result.toString()).put("ms", SystemClock.elapsedRealtime() - started))
        }
        // Pacote adulterado: deve ser rejeitado (modelo inválido).
        val tampered = File(context.cacheDir, "tampered.zip")
        packages.first().copyTo(tampered, overwrite = true)
        RandomAccessFile(tampered, "rw").use { it.seek(it.length() / 2); it.write(byteArrayOf(1, 2, 3, 4)) }
        results.put(JSONObject().put("kind", "install").put("file", "tampered").put("result", tampered.inputStream().use(installer::install).toString()))

        store.installed().forEach { voice ->
            benchPiper(voice.spec.id, store, PiperParams(), sentences)
        }
        store.installed().firstOrNull { it.spec.id == "pt_BR-cadu-medium-int8" }?.let { cadu ->
            benchPiper("${cadu.spec.id}@card", store, PiperParams(noiseScale = 0.5f, noiseScaleW = 0.333f), sentences.take(5))
            listOf(1, 4).forEach { threads ->
                benchPiper("${cadu.spec.id}@t$threads", store, PiperParams(numThreads = threads), sentences.filter { it.first == "s07" })
            }
        }
        // Controle determinístico (ruído zero): isola o efeito da pontuação na entonação.
        val punctuation = sentences.filter { it.first in setOf("s01", "s01r", "s02", "s03") }
        store.installed().filter { it.spec.precision == br.com.capixalma.engine.piper.Precision.FP32 }.forEach { voice ->
            benchPiper("${voice.spec.id}@det", store, PiperParams(noiseScale = 0f, noiseScaleW = 0f), punctuation)
        }
        benchAndroid()
        File(out, "results.json").writeText(results.toString(2))
        assertNoFailures()
    }

    private fun benchPiper(label: String, store: VoiceStore, params: PiperParams, items: List<Pair<String, String>>) {
        val voice = store.installed().first { label.startsWith(it.spec.id) }
        Runtime.getRuntime().gc()
        val pssBefore = Debug.getPss()
        val loadStart = SystemClock.elapsedRealtime()
        val synth = createPiperSynthesizer(voice, params)
        val loadMs = SystemClock.elapsedRealtime() - loadStart
        val pssLoaded = Debug.getPss()
        var pssPeak = pssLoaded
        items.forEach { (id, text) ->
            val samples = ArrayList<FloatArray>()
            val start = SystemClock.elapsedRealtime()
            var first = -1L
            synth.generate(text, 1.0f) { chunk ->
                if (first < 0) first = SystemClock.elapsedRealtime() - start
                samples += chunk
                true
            }
            val total = SystemClock.elapsedRealtime() - start
            pssPeak = maxOf(pssPeak, Debug.getPss())
            val all = samples.flatMap { it.asIterable() }.toFloatArray()
            val audioMs = all.size * 1000L / synth.sampleRate
            writeWav(File(out, "$label/$id.wav"), all, synth.sampleRate)
            results.put(
                JSONObject().put("kind", "piper").put("voice", label).put("sentence", id)
                    .put("firstAudioMs", first).put("totalMs", total).put("audioMs", audioMs)
                    .put("rtf", if (audioMs > 0) (total.toDouble() / audioMs * 100).roundToInt() / 100.0 else -1.0),
            )
        }
        synth.release()
        results.put(
            JSONObject().put("kind", "piper_load").put("voice", label).put("loadMs", loadMs)
                .put("pssBeforeKb", pssBefore).put("pssLoadedKb", pssLoaded).put("pssPeakKb", pssPeak)
                .put("threads", params.numThreads).put("noiseScale", params.noiseScale.toDouble()).put("noiseScaleW", params.noiseScaleW.toDouble()),
        )
    }

    private fun benchAndroid() {
        val ready = CountDownLatch(1)
        var ok = false
        val initStart = SystemClock.elapsedRealtime()
        lateinit var tts: TextToSpeech
        tts = TextToSpeech(context) { status -> ok = status == TextToSpeech.SUCCESS; ready.countDown() }
        ready.await(15, TimeUnit.SECONDS)
        val initMs = SystemClock.elapsedRealtime() - initStart
        if (!ok) {
            results.put(JSONObject().put("kind", "android").put("error", "init"))
            return
        }
        val voice = tts.voices.orEmpty().filter {
            it.locale.isO3Language == "por" && it.locale.isO3Country == "BRA" && !it.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }.maxByOrNull { it.quality }
        voice?.let(tts::setVoice) ?: tts.setLanguage(Locale.forLanguageTag("pt-BR"))
        results.put(JSONObject().put("kind", "android_init").put("ms", initMs).put("engine", tts.defaultEngine).put("voice", tts.voice?.name ?: "-"))
        sentences.forEach { (id, text) ->
            val done = CountDownLatch(1)
            var startedAt = -1L
            val start = SystemClock.elapsedRealtime()
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) { startedAt = SystemClock.elapsedRealtime() - start }
                override fun onDone(utteranceId: String) = done.countDown()
                @Deprecated("") override fun onError(utteranceId: String) = done.countDown()
            })
            val file = File(out, "android/$id.wav").apply { parentFile?.mkdirs() }
            tts.synthesizeToFile(text, null, file, "bench-$id")
            done.await(30, TimeUnit.SECONDS)
            results.put(JSONObject().put("kind", "android").put("sentence", id).put("startMs", startedAt).put("totalMs", SystemClock.elapsedRealtime() - start).put("bytes", file.length()))
        }
        tts.shutdown()
    }

    private fun assertNoFailures() {
        for (i in 0 until results.length()) {
            val r = results.getJSONObject(i)
            if (r.getString("kind") == "install" && r.getString("file") != "tampered") {
                check(r.getString("result").startsWith("Installed")) { "Falha ao instalar ${r.getString("file")}: ${r.getString("result")}" }
            }
            if (r.getString("kind") == "install" && r.getString("file") == "tampered") {
                check(r.getString("result").startsWith("Rejected")) { "Pacote adulterado foi aceito" }
            }
        }
        check(VoiceCatalog.voices.isNotEmpty())
    }

    private fun writeWav(file: File, samples: FloatArray, rate: Int) {
        file.parentFile?.mkdirs()
        val pcm = java.nio.ByteBuffer.allocate(samples.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        samples.forEach { pcm.putShort((it.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()) }
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + pcm.capacity()); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(rate); putInt(rate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(pcm.capacity())
        }
        file.outputStream().use { it.write(header.array()); it.write(pcm.array()) }
    }
}
