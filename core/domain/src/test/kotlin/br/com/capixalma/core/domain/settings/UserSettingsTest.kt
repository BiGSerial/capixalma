package br.com.capixalma.core.domain.settings

import br.com.capixalma.core.domain.phrases.PhraseRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserSettingsTest {
    @Test
    fun `limita valores fora da faixa`() {
        val sanitized = UserSettings(textScale = 9f, speechRate = 0f, speechPitch = 3f).sanitized()

        assertEquals(2.0f, sanitized.textScale)
        assertEquals(0.5f, sanitized.speechRate)
        assertEquals(2.0f, sanitized.speechPitch)
    }

    @Test
    fun `normaliza frases`() {
        assertEquals("Quero água", PhraseRules.normalize("  Quero   água ", 40))
        assertNull(PhraseRules.normalize("   ", 40))
        assertNull(PhraseRules.normalize("x".repeat(41), 40))
    }
}
