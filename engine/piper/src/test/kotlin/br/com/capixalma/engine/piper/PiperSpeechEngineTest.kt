package br.com.capixalma.engine.piper

import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.speech.SpeechEvent
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PiperSpeechEngineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val issuer = SpeechRequestIssuer("p")
    private val spec = VoiceCatalog.voices.first()

    /** Executor manual: o teste decide quando o "thread" do worker roda. */
    private class ManualExecutor : Executor {
        val queue = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { queue.addLast(command) }
        fun runAll() { while (queue.isNotEmpty()) queue.removeFirst().run() }
    }

    private class FakeSink : AudioSink {
        var written = 0
        var stops = 0
        override fun open(sampleRate: Int) {}
        override fun write(samples: FloatArray) { written += samples.size }
        override fun drain(cancelled: () -> Boolean) {}
        override fun stop() { stops++ }
    }

    private class FakeSynth(val chunks: Int = 3, val failWith: Throwable? = null, val onChunk: (Int) -> Unit = {}) : PiperSynthesizer {
        val texts = mutableListOf<String>()
        var released = false
        override val sampleRate = 22_050
        override fun generate(text: String, speed: Float, onChunk: (FloatArray) -> Boolean) {
            texts += text
            failWith?.let { throw it }
            for (i in 0 until chunks) {
                this.onChunk(i)
                if (!onChunk(FloatArray(100))) return
            }
        }
        override fun release() { released = true }
    }

    /** Store com a voz "instalada" (arquivos vazios bastam: o sintetizador é fake). */
    private fun storeWithVoice(): VoiceStore {
        val root = tmp.newFolder("root")
        val voiceDir = root.resolve("voices/${spec.id}").apply { mkdirs() }
        spec.files.keys.forEach { voiceDir.resolve(it).writeText("") }
        voiceDir.resolve(".verified").writeText("ok")
        root.resolve("espeak/${spec.espeakTreeSha256}/espeak-ng-data").mkdirs()
        root.resolve("espeak/${spec.espeakTreeSha256}/.verified").writeText("ok")
        return VoiceStore(root, tmp.newFolder("cache"))
    }

    private fun utterance(text: String) = issuer.confirm(text, InputAction.Speak, "pt-BR")!!

    @Test
    fun `carrega voz instalada e fala com ciclo completo`() = runTest(UnconfinedTestDispatcher()) {
        val worker = ManualExecutor()
        val synth = FakeSynth()
        val sink = FakeSink()
        val engine = PiperSpeechEngine(storeWithVoice(), worker, sink, { _, _ -> synth })
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }

        engine.load(spec.id, PiperParams())
        worker.runAll()
        assertIs<PiperStatus.Ready>(engine.status.value)

        val u = utterance("Você vai sair?")
        engine.speak(u)
        worker.runAll()

        assertEquals(listOf(SpeechEvent.Queued(u.id), SpeechEvent.Started(u.id), SpeechEvent.Completed(u.id)), events)
        assertEquals(listOf("Você vai sair?"), synth.texts)
        assertEquals(300, sink.written)
    }

    @Test
    fun `voz não instalada fica em falha e fala falha sem áudio`() = runTest(UnconfinedTestDispatcher()) {
        val worker = ManualExecutor()
        val engine = PiperSpeechEngine(VoiceStore(tmp.newFolder("r"), tmp.newFolder("c")), worker, FakeSink(), { _, _ -> FakeSynth() })
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }

        engine.load(spec.id, PiperParams())
        worker.runAll()
        val u = utterance("oi")
        engine.speak(u)
        worker.runAll()

        assertEquals(PiperStatus.Failed(spec.id, PiperSpeechEngine.REASON_NOT_INSTALLED), engine.status.value)
        assertEquals(listOf(SpeechEvent.Queued(u.id), SpeechEvent.Failed(u.id, PiperSpeechEngine.REASON_NOT_READY)), events)
    }

    @Test
    fun `modelo inválido vira falha de carga sem derrubar o app`() = runTest {
        val worker = ManualExecutor()
        val engine = PiperSpeechEngine(storeWithVoice(), worker, FakeSink(), { _, _ -> throw IllegalStateException("onnx inválido") })

        engine.load(spec.id, PiperParams())
        worker.runAll()

        assertEquals(PiperStatus.Failed(spec.id, "IllegalStateException"), engine.status.value)
    }

    @Test
    fun `parar durante a síntese interrompe a geração e cancela`() = runTest(UnconfinedTestDispatcher()) {
        val worker = ManualExecutor()
        lateinit var engine: PiperSpeechEngine
        val synth = FakeSynth(chunks = 10, onChunk = { i -> if (i == 2) engine.stop() })
        val sink = FakeSink()
        engine = PiperSpeechEngine(storeWithVoice(), worker, sink, { _, _ -> synth })
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.load(spec.id, PiperParams())
        worker.runAll()

        val u = utterance("frase longa")
        engine.speak(u)
        worker.runAll()

        assertEquals(listOf(SpeechEvent.Queued(u.id), SpeechEvent.Started(u.id), SpeechEvent.Cancelled(u.id)), events)
        assertTrue(sink.written < 1000)
        assertTrue(sink.stops >= 1)
    }

    @Test
    fun `nova fala cancela a anterior ainda na fila e repetição tem ids distintos`() = runTest(UnconfinedTestDispatcher()) {
        val worker = ManualExecutor()
        val synth = FakeSynth()
        val engine = PiperSpeechEngine(storeWithVoice(), worker, FakeSink(), { _, _ -> synth })
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.load(spec.id, PiperParams())
        worker.runAll()

        val first = utterance("sim")
        val second = utterance("sim")
        engine.speak(first)
        engine.speak(second)
        worker.runAll()

        assertNotEquals(first.id, second.id)
        assertEquals(
            listOf(
                SpeechEvent.Queued(first.id), SpeechEvent.Queued(second.id), SpeechEvent.Cancelled(first.id),
                SpeechEvent.Started(second.id), SpeechEvent.Completed(second.id),
            ),
            events,
        )
        assertEquals(listOf("sim"), synth.texts)
    }

    @Test
    fun `erro na síntese vira falha`() = runTest(UnconfinedTestDispatcher()) {
        val worker = ManualExecutor()
        val engine = PiperSpeechEngine(storeWithVoice(), worker, FakeSink(), { _, _ -> FakeSynth(failWith = OutOfMemoryError()) })
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.load(spec.id, PiperParams())
        worker.runAll()

        val u = utterance("oi")
        engine.speak(u)
        worker.runAll()

        assertEquals(SpeechEvent.Failed(u.id, "piper_OutOfMemoryError"), events.last())
    }

    @Test
    fun `liberar memória descarrega o modelo e recarrega depois`() = runTest {
        val worker = ManualExecutor()
        val created = mutableListOf<FakeSynth>()
        val engine = PiperSpeechEngine(storeWithVoice(), worker, FakeSink(), { _, _ -> FakeSynth().also { created += it } })
        engine.load(spec.id, PiperParams())
        worker.runAll()

        engine.release()
        worker.runAll()
        assertEquals(PiperStatus.Released(spec.id), engine.status.value)
        assertTrue(created.single().released)

        engine.load(spec.id, PiperParams())
        worker.runAll()
        assertIs<PiperStatus.Ready>(engine.status.value)
        assertEquals(2, created.size)
    }

    @Test
    fun `trocar parâmetros de expressividade recarrega o modelo`() = runTest {
        val worker = ManualExecutor()
        val params = mutableListOf<PiperParams>()
        val engine = PiperSpeechEngine(storeWithVoice(), worker, FakeSink(), { _, p -> params += p; FakeSynth() })

        engine.load(spec.id, PiperParams())
        engine.load(spec.id, PiperParams())
        engine.load(spec.id, PiperParams(noiseScale = 0.5f))
        worker.runAll()

        assertEquals(listOf(PiperParams(), PiperParams(noiseScale = 0.5f)), params)
    }
}
