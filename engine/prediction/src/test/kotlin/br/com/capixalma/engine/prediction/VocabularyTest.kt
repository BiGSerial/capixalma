package br.com.capixalma.engine.prediction

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VocabularyTest {
    private val v = Vocabulary.default

    @Test
    fun knowsCommonRareAndEncliticForms() {
        listOf("você", "quero", "fisioterapia", "Flamengo", "ajude-me", "deixa-me", "acessibilidade", "ok", "whatsapp").forEach {
            assertTrue(v.isWord(it), it)
        }
        listOf("qero", "voce", "muit", "gost", "naqui", "obrigadu").forEach { assertFalse(v.isWord(it), it) }
    }

    @Test
    fun completesByFrequencyAndWithoutAccents() {
        assertEquals("você", v.complete("voc", 3).first())
        assertTrue("está" in v.complete("esta", 5))
        assertTrue(v.complete("fisiot", 5).any { it.startsWith("fisioterap") })
        assertTrue(v.complete("bã", 10).all { it.startsWith("bã") })
    }

    @Test
    fun correctsTypicalMistakes() {
        mapOf(
            "voce" to "você",
            "qero" to "quero",
            "obrigadu" to "obrigado",
            "presiso" to "preciso",
            "agua" to "água",
            "remedio" to "remédio",
            "cansdo" to "cansado",
            "fmailia" to "família",
        ).forEach { (typo, fix) ->
            val got = v.corrections(typo, 3)
            assertTrue(fix in got, "$typo → $got")
        }
        assertTrue(v.corrections("quero", 3).isEmpty())
    }

    @Test
    fun fuzzyCompletesBrokenPrefix() {
        assertTrue(v.fuzzyComplete("qer", 5).any { it.startsWith("quer") }, v.fuzzyComplete("qer", 5).toString())
        assertTrue(v.fuzzyComplete("presi", 5).any { it.startsWith("precis") }, v.fuzzyComplete("presi", 5).toString())
    }

    @Test
    fun damerauCountsTranspositionAsOne() {
        assertEquals(1, Vocabulary.damerau("fmailia".substring(0, 3), "fam", 2))
        assertEquals(1, Vocabulary.damerau("qero", "quero", 2))
        assertEquals(3, Vocabulary.damerau("abc", "xyzw", 2))
    }
}
