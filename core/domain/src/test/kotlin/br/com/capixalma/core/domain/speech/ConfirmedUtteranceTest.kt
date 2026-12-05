package br.com.capixalma.core.domain.speech

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.input.InputAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class ConfirmedUtteranceTest {
    @Test
    fun `confirma rascunho com texto`() {
        val utterance = Draft("quero água", revision = 7).confirmForSpeech(InputAction.Speak, "pt-BR")

        assertEquals("quero água", utterance?.text)
        assertEquals("draft-7", utterance?.id)
    }

    @Test
    fun `não confirma rascunho vazio`() {
        assertNull(Draft("   ").confirmForSpeech(InputAction.Speak, "pt-BR"))
    }

    @Test
    fun `toString não expõe o conteúdo falado`() {
        val utterance = Draft("dado sensível fictício").confirmForSpeech(InputAction.Speak, "pt-BR")!!

        assertFalse(utterance.toString().contains("sensível"))
    }
}
