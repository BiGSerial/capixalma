package br.com.capixalma.engine.prediction.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConversationMemoryTest {
    @Test
    fun emptyMemoryMatchesBenchmarkPrompt() {
        val prompt = ConversationMemory().prompt("Eu quero ")
        assertEquals(
            "Mensagens curtas em português do Brasil, escritas por uma pessoa durante uma conversa do dia a dia.\nMensagem: Eu quero",
            prompt,
        )
    }

    @Test
    fun promptGrowsByAppendingSoPrefixStaysStable() {
        val m = ConversationMemory()
        m.add("Bom dia, Ana!")
        val before = m.prompt("")
        m.add("Vamos ao  mercado\n depois?")
        val after = m.prompt("Eu")
        assertTrue(after.startsWith(before.removeSuffix(ConversationMemory.LINE)))
        assertTrue("Mensagem: Vamos ao mercado depois?\n" in after)
        assertTrue(after.endsWith("Mensagem: Eu"))
    }

    @Test
    fun windowDropsOldestToHalfWhenTooLong() {
        val m = ConversationMemory(maxPromptChars = 100)
        repeat(6) { m.add("mensagem número $it com algum texto") }
        val prompt = m.prompt("")
        assertTrue("número 5" in prompt)
        assertTrue("número 0" !in prompt)
        assertTrue(prompt.length - ConversationMemory.HEADER.length <= 100 + ConversationMemory.LINE.length * 7)
        assertEquals(6, m.size, "a janela do prompt encolhe; a memória guardada não")
    }

    @Test
    fun keepsAtMostMaxStoredAndClears() {
        val m = ConversationMemory(maxStored = 3)
        listOf("a1", "b2", "c3", "d4", "d4").forEach(m::add)
        assertEquals(listOf("b2", "c3", "d4"), m.snapshot())
        val copy = ConversationMemory(maxStored = 3).apply { restore(m.snapshot()) }
        assertEquals(m.prompt("x"), copy.prompt("x"))
        m.clear()
        assertEquals(0, m.size)
        assertEquals("", m.learnedText())
    }
}
