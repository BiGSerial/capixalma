package br.com.capixalma.engine.prediction

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JunctionTest {
    private fun ok(text: String) = Junction.allowsSequence(null, text.split(' '))

    @Test
    fun validJunctionsOfPortuguese() {
        listOf(
            "de um copo", "de uma vez", "de meu pai", "do meu filho", "da minha casa", "com o médico", "com a minha filha",
            "para a escola", "para o quarto", "em uma hora", "por um tempo", "esse meu remédio", "o meu remédio",
            "vou a um lugar", "a minha mãe", "água de coco", "um copo de água", "eu e ela", "de, o",
        ).forEach { assertTrue(ok(it), it) }
    }

    @Test
    fun invalidJunctionsOfPortuguese() {
        listOf(
            "de da", "de do", "de dos", "de o", "de a", "de para", "de de", "em o", "em esse", "por a", "a o",
            "o um", "o de", "o esse", "um o", "uma de", "do um", "da de", "na o", "meu o", "minha de", "meu minha",
            "esse o", "com de", "para do",
        ).forEach { assertFalse(ok(it), it) }
    }
}
