package br.com.capixalma.speech

import br.com.capixalma.communication.FakeSpeechEngine
import br.com.capixalma.core.domain.input.InputAction
import br.com.capixalma.core.domain.speech.SpeechEvent
import br.com.capixalma.core.domain.speech.SpeechRequestIssuer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechRouterTest {
    private val android = FakeSpeechEngine()
    private val piper = FakeSpeechEngine()
    private val issuer = SpeechRequestIssuer("r")
    private var piperReady = true
    private var reloads = 0

    private fun TestScope.router() = SpeechRouter(android, piper, { piperReady }, { reloads++ }, backgroundScope)

    private fun utterance(text: String) = issuer.confirm(text, InputAction.Speak, "pt-BR")!!

    @Test
    fun `usa Android quando Piper não é preferido`() = runTest(UnconfinedTestDispatcher()) {
        val router = router()

        router.speak(utterance("oi"))

        assertEquals(1, android.spoken.size)
        assertTrue(piper.spoken.isEmpty())
        assertEquals(Route.ANDROID, router.lastRoute.value)
    }

    @Test
    fun `usa Piper quando preferido e pronto`() = runTest(UnconfinedTestDispatcher()) {
        val router = router().apply { preferPiper = true }

        router.speak(utterance("oi"))

        assertEquals(1, piper.spoken.size)
        assertTrue(android.spoken.isEmpty())
        assertEquals(Route.PIPER, router.lastRoute.value)
    }

    @Test
    fun `Piper não pronto cai para Android e pede recarga`() = runTest(UnconfinedTestDispatcher()) {
        piperReady = false
        val router = router().apply { preferPiper = true }

        router.speak(utterance("oi"))

        assertEquals(1, android.spoken.size)
        assertEquals(1, reloads)
    }

    @Test
    fun `falha do Piper antes do áudio refaz no Android com o mesmo id e esconde a falha`() = runTest(UnconfinedTestDispatcher()) {
        val router = router().apply { preferPiper = true }
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { router.events.toList(events) }
        val u = utterance("oi")

        router.speak(u)
        piper.events.emit(SpeechEvent.Failed(u.id, "piper_not_ready"))

        assertEquals(listOf(u.id), android.spoken.map { it.id })
        assertTrue(events.none { it is SpeechEvent.Failed })
        assertEquals(Route.ANDROID, router.lastRoute.value)
    }

    @Test
    fun `falha do Piper depois do áudio não repete a fala`() = runTest(UnconfinedTestDispatcher()) {
        val router = router().apply { preferPiper = true }
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { router.events.toList(events) }
        val u = utterance("frase longa")

        router.speak(u)
        piper.events.emit(SpeechEvent.Started(u.id))
        piper.events.emit(SpeechEvent.Failed(u.id, "piper_OutOfMemoryError"))

        assertTrue(android.spoken.isEmpty())
        assertEquals(SpeechEvent.Failed(u.id, "piper_OutOfMemoryError"), events.last())
    }

    @Test
    fun `parar interrompe os dois motores`() = runTest(UnconfinedTestDispatcher()) {
        val router = router()

        router.stop()

        assertEquals(1, android.stops)
        assertEquals(1, piper.stops)
    }

    @Test
    fun `eventos dos dois motores chegam ao app`() = runTest(UnconfinedTestDispatcher()) {
        val router = router().apply { preferPiper = true }
        val events = mutableListOf<SpeechEvent>()
        backgroundScope.launch { router.events.toList(events) }
        val u = utterance("oi")

        router.speak(u)
        piper.events.emit(SpeechEvent.Started(u.id))
        piper.events.emit(SpeechEvent.Completed(u.id))

        assertEquals(listOf(SpeechEvent.Queued(u.id), SpeechEvent.Started(u.id), SpeechEvent.Completed(u.id)), events)
    }
}
