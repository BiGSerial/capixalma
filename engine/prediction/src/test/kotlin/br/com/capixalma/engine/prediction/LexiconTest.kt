package br.com.capixalma.engine.prediction

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LexiconTest {
    private val lexicon = Lexicon.loadDefault()

    @Test
    fun `léxico versionado carrega`() {
        assertEquals("2026.12.0", lexicon.version)
        assertTrue(lexicon.forms.size > 1000, "${lexicon.forms.size}")
    }

    @Test
    fun `plurais e femininos regulares e irregulares`() {
        assertEquals("cansados", Morphology.plural("cansado"))
        assertEquals("corações", Morphology.plural("coração"))
        assertEquals("hospitais", Morphology.plural("hospital"))
        assertEquals("dores", Morphology.plural("dor"))
        assertEquals("cansada", Morphology.feminine("cansado"))
        assertTrue(lexicon.lookup("pães").any { it.pos == Pos.NOUN && it.number == Num.P })
        assertTrue(lexicon.lookup("boas").any { it.pos == Pos.ADJ && it.gender == Gender.F && it.number == Num.P })
    }

    @Test
    fun `conjugação regular e irregular`() {
        assertEquals(listOf("falo", "fala", "falamos", "falam"), Morphology.present("falar"))
        assertEquals(listOf("como", "come", "comemos", "comem"), Morphology.present("comer"))
        assertEquals(listOf("abro", "abre", "abrimos", "abrem"), Morphology.present("abrir"))
        assertEquals("gostaria", Morphology.conditional("gostar").first())
        assertTrue(lexicon.lookup("estou").any { it.pos == Pos.VERB && Person.P1S in it.persons })
        assertTrue(lexicon.lookup("queria").single { it.pos == Pos.VERB }.persons.containsAll(setOf(Person.P1S, Person.P3S)))
        assertTrue(lexicon.lookup("vão").any { it.lemma == "ir" && Person.P3P in it.persons })
    }

    @Test
    fun `classes de sentido e direção`() {
        assertTrue("drink" in lexicon.lookup("água").first().classes)
        assertTrue("drink" in lexicon.lookup("beber").first().prefers)
        assertTrue("dir" in lexicon.lookup("ao banheiro").first().tags)
    }

    @Test
    fun `formato desconhecido ou linha inválida falham explicitamente`() {
        assertFailsWith<IllegalArgumentException> { Lexicon.parse(listOf("@format=2")) }
        assertFailsWith<IllegalArgumentException> { Lexicon.parse(listOf("NOUN|água")) }
    }
}
