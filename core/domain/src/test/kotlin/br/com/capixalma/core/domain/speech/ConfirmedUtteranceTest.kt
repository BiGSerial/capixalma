package br.com.capixalma.core.domain.speech

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.input.InputAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ConfirmedUtteranceTest {
    private val issuer = SpeechRequestIssuer(sessionId = "s")

    @Test
    fun `confirma rascunho com texto`() {
        val utterance = issuer.confirm(Draft("quero água", revision = 7), InputAction.Speak, "pt-BR")

        assertEquals("quero água", utterance?.text)
        assertEquals("pt-BR", utterance?.languageTag)
    }

    @Test
    fun `mesmo texto falado duas vezes recebe identificadores distintos`() {
        val draft = Draft("sim", revision = 3)

        val first = issuer.confirm(draft, InputAction.Speak, "pt-BR")!!
        val second = issuer.confirm(draft, InputAction.Speak, "pt-BR")!!

        assertNotEquals(first.id, second.id)
    }

    @Test
    fun `sessões diferentes não colidem`() {
        val a = SpeechRequestIssuer().confirm("oi", InputAction.Speak, "pt-BR")!!
        val b = SpeechRequestIssuer().confirm("oi", InputAction.Speak, "pt-BR")!!

        assertNotEquals(a.id, b.id)
    }

    @Test
    fun `não confirma texto vazio ou só espaços`() {
        assertNull(issuer.confirm(Draft("   "), InputAction.Speak, "pt-BR"))
        assertNull(issuer.confirm("", InputAction.Speak, "pt-BR"))
    }

    @Test
    fun `toString não expõe o conteúdo falado`() {
        val utterance = issuer.confirm("dado sensível fictício", InputAction.Speak, "pt-BR")!!

        assertFalse(utterance.toString().contains("sensível"))
    }
}
