package br.com.capixalma.engine.speech

import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.speech.SpeechAvailability
import br.com.capixalma.core.domain.speech.SpeechEvent
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TtsSpeechEngineTest {
    private val ptOffline = TtsVoice("pt-br-local", "pt", "BR", requiresNetwork = false, installed = true, quality = 400, latency = 200)
    private val ptNetwork = TtsVoice("pt-br-rede", "pt", "BR", requiresNetwork = true, installed = true, quality = 500, latency = 100)
    private val ptNotInstalled = TtsVoice("pt-br-falta", "pt", "BR", requiresNetwork = false, installed = false, quality = 500, latency = 100)
    private val enUs = TtsVoice("en-us", "en", "US", requiresNetwork = false, installed = true, quality = 500, latency = 100)
    private val issuer = SpeechRequestIssuer("t")

    /** Fake controlável: o teste decide quando o onInit chega. */
    private class FakeClient(
        val engine: String,
        val allEngines: List<String>,
        val voiceList: List<TtsVoice>,
        val embedded: Boolean = false,
        val speakResult: Boolean = true,
    ) : TtsClient {
        lateinit var callbacks: TtsCallbacks
        val spoken = mutableListOf<Pair<String, String>>()
        var stopped = 0
        var shutdown = false

        override fun initialize(enginePackage: String?, callbacks: TtsCallbacks) {
            this.callbacks = callbacks
        }

        override fun currentEngine() = engine
        override fun engines() = allEngines.map { TtsEngineInfo(it, "Motor $it") }
        override fun voices() = voiceList
        override fun supportsEmbeddedLanguage(languageTag: String) = embedded
        override fun selectVoice(name: String) = true
        override fun selectLanguage(languageTag: String) = true
        override fun speak(text: String, utteranceId: String, rate: Float, pitch: Float): Boolean {
            spoken += utteranceId to text
            return speakResult
        }
        override fun stop() { stopped++ }
        override fun shutdown() { shutdown = true }
    }

    private fun engineWith(vararg clients: FakeClient): Pair<TtsSpeechEngine, List<FakeClient>> {
        val queue = ArrayDeque(clients.toList())
        val created = mutableListOf<FakeClient>()
        val engine = TtsSpeechEngine(clientFactory = { queue.removeFirst().also { created += it } })
        return engine to created
    }

    private fun utterance(text: String) = issuer.confirm(text, InputAction.Speak, "pt-BR")!!

    @Test
    fun `escolhe voz pt-BR offline e ignora voz de rede e não instalada`() {
        assertEquals(ptOffline, TtsSpeechEngine.chooseOfflineVoice(listOf(ptNetwork, ptNotInstalled, enUs, ptOffline), "pt-BR"))
        assertNull(TtsSpeechEngine.chooseOfflineVoice(listOf(ptNetwork, enUs), "pt-BR"))
        val iso3 = ptOffline.copy(language = "por", country = "BRA")
        assertEquals(iso3, TtsSpeechEngine.chooseOfflineVoice(listOf(iso3), "pt-BR"))
        assertNull(TtsSpeechEngine.chooseOfflineVoice(listOf(ptOffline.copy(country = "PT")), "pt-BR"))
    }

    @Test
    fun `fica pronto com motor padrão que tem voz offline`() = runTest {
        val (engine, created) = engineWith(FakeClient("samsung", listOf("samsung", "google"), listOf(ptOffline)))
        engine.start()
        created[0].callbacks.onInit(true)

        assertEquals(SpeechStatus.Ready("samsung", "Motor samsung", "pt-br-local"), engine.status.value)
        assertEquals(SpeechAvailability.Available, engine.availability("pt-BR"))
    }

    @Test
    fun `tenta outro motor quando o padrão só tem voz de rede`() = runTest {
        val first = FakeClient("google", listOf("google", "samsung"), listOf(ptNetwork))
        val second = FakeClient("samsung", listOf("google", "samsung"), listOf(ptOffline))
        val (engine, created) = engineWith(first, second)
        engine.start()
        created[0].callbacks.onInit(true)
        created[1].callbacks.onInit(true)

        assertTrue(first.shutdown)
        assertEquals("samsung", (engine.status.value as SpeechStatus.Ready).enginePackage)
    }

    @Test
    fun `indisponível quando nenhum motor tem voz offline`() = runTest {
        val (engine, created) = engineWith(FakeClient("google", listOf("google"), listOf(ptNetwork)))
        engine.start()
        created[0].callbacks.onInit(true)

        val status = assertIs<SpeechStatus.Unavailable>(engine.status.value)
        assertEquals(SpeechAvailability.NoOfflineVoiceForLanguage, status.reason)
    }

    @Test
    fun `usa síntese embarcada quando o motor não lista vozes`() = runTest {
        val (engine, created) = engineWith(FakeClient("x", listOf("x"), emptyList(), embedded = true))
        engine.start()
        created[0].callbacks.onInit(true)

        assertEquals(SpeechStatus.Ready("x", "Motor x", null), engine.status.value)
    }

    @Test
    fun `falha de inicialização fica indisponível`() = runTest {
        val (engine, created) = engineWith(FakeClient("x", listOf("x"), listOf(ptOffline)))
        engine.start()
        created[0].callbacks.onInit(false)

        assertEquals(SpeechAvailability.InitializationFailed, engine.availability("pt-BR"))
    }

    @Test
    fun `fala sem motor pronto emite falha e não chama o cliente`() = runTest(UnconfinedTestDispatcher()) {
        val (engine, created) = engineWith(FakeClient("x", listOf("x"), listOf(ptOffline)))
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.start()

        val u = utterance("oi")
        engine.speak(u)

        assertEquals(listOf<SpeechEvent>(SpeechEvent.Failed(u.id, TtsSpeechEngine.REASON_UNAVAILABLE)), events)
        assertTrue(created[0].spoken.isEmpty())
    }

    @Test
    fun `ciclo de fala e repetição do mesmo texto com ids distintos`() = runTest(UnconfinedTestDispatcher()) {
        val (engine, created) = engineWith(FakeClient("x", listOf("x"), listOf(ptOffline)))
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.start()
        val client = created[0]
        client.callbacks.onInit(true)

        val first = utterance("sim")
        engine.speak(first)
        client.callbacks.onStart(first.id)
        client.callbacks.onDone(first.id)
        val second = utterance("sim")
        engine.speak(second)

        assertEquals(
            listOf(
                SpeechEvent.Queued(first.id), SpeechEvent.Started(first.id), SpeechEvent.Completed(first.id),
                SpeechEvent.Queued(second.id),
            ),
            events,
        )
        assertEquals(listOf(first.id, second.id), client.spoken.map { it.first })
    }

    @Test
    fun `nova fala cancela a anterior e descarta callbacks atrasados`() = runTest(UnconfinedTestDispatcher()) {
        val (engine, created) = engineWith(FakeClient("x", listOf("x"), listOf(ptOffline)))
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.start()
        val client = created[0]
        client.callbacks.onInit(true)

        val old = utterance("frase longa")
        engine.speak(old)
        val new = utterance("parar")
        engine.speak(new)
        client.callbacks.onDone(old.id) // atrasado: deve ser descartado

        assertEquals(
            listOf(SpeechEvent.Queued(old.id), SpeechEvent.Cancelled(old.id), SpeechEvent.Queued(new.id)),
            events,
        )
        assertEquals(1, engine.discardedCallbacks)
    }

    @Test
    fun `parar cancela pendentes e ignora onStop posterior`() = runTest(UnconfinedTestDispatcher()) {
        val (engine, created) = engineWith(FakeClient("x", listOf("x"), listOf(ptOffline)))
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.start()
        val client = created[0]
        client.callbacks.onInit(true)

        val u = utterance("oi")
        engine.speak(u)
        engine.stop()
        client.callbacks.onStop(u.id, interrupted = true)

        assertEquals(listOf(SpeechEvent.Queued(u.id), SpeechEvent.Cancelled(u.id)), events)
        assertEquals(1, client.stopped)
    }

    @Test
    fun `callbacks de instância anterior são descartados após reinício`() = runTest {
        val old = FakeClient("x", listOf("x"), listOf(ptOffline))
        val fresh = FakeClient("x", listOf("x"), listOf(ptOffline))
        val (engine, _) = engineWith(old, fresh)
        engine.start()
        engine.start()

        old.callbacks.onInit(true)

        assertEquals(SpeechStatus.Initializing, engine.status.value)
        assertEquals(1, engine.discardedCallbacks)
    }

    @Test
    fun `recusa de speak vira falha e reconecta o motor`() = runTest(UnconfinedTestDispatcher()) {
        val broken = FakeClient("x", listOf("x"), listOf(ptOffline), speakResult = false)
        val healthy = FakeClient("x", listOf("x"), listOf(ptOffline))
        val (engine, created) = engineWith(broken, healthy)
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.start()
        created[0].callbacks.onInit(true)

        val u = utterance("oi")
        engine.speak(u)

        assertEquals(listOf(SpeechEvent.Queued(u.id), SpeechEvent.Failed(u.id, TtsSpeechEngine.REASON_REJECTED)), events)
        assertTrue(broken.shutdown)
        assertEquals(SpeechStatus.Initializing, engine.status.value)
        created[1].callbacks.onInit(true)
        val again = utterance("oi")
        engine.speak(again)
        assertEquals(listOf(again.id), healthy.spoken.map { it.first })
    }

    @Test
    fun `erro do motor durante a fala vira falha`() = runTest(UnconfinedTestDispatcher()) {
        val (engine, created) = engineWith(FakeClient("x", listOf("x"), listOf(ptOffline)))
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { engine.events.toList(events) }
        engine.start()
        created[0].callbacks.onInit(true)

        val u = utterance("oi")
        engine.speak(u)
        created[0].callbacks.onError(u.id, -4)

        assertEquals(listOf(SpeechEvent.Queued(u.id), SpeechEvent.Failed(u.id, "engine_error_-4")), events)
    }
}
