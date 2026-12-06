package br.com.capixalma.engine.prediction.neural

import br.com.capixalma.core.domain.TextRange
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.SuggestionKind
import br.com.capixalma.core.domain.prediction.SuggestionSource
import br.com.capixalma.engine.prediction.neural.NeuralContinuations.Branch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NeuralContinuationsTest {
    private fun request(text: String) = PredictionRequest("pt-BR", text, revision = 7, cursor = text.length, limit = 12)

    @Test
    fun cutPhraseNeverEndsOnDanglingConnector() {
        assertEquals(" de um copo", NeuralContinuations.cut(Branch(" de um copo de água.", true), 4))
        assertEquals(" ir ao banheiro", NeuralContinuations.cut(Branch(" ir ao banheiro com voc", false), 4))
        // Frase completa (terminou dentro do limite) fica como está.
        assertEquals(" ir para a casa.", NeuralContinuations.cut(Branch(" ir para a casa.", true), 4))
        // Um conectivo sozinho continua sendo uma sugestão válida.
        assertEquals(" de", NeuralContinuations.cut(Branch(" de", true), 4))
    }

    @Test
    fun contractBlocksInventedContent() {
        assertTrue(NeuralContract.allowed("Eu estou com medo ", "Eu estou com medo de ficar sozinho."))
        assertFalse(NeuralContract.allowed("Eu estou com medo ", "Eu estou com medo e preciso de ajuda!"))
        assertTrue(NeuralContract.allowed("Preciso de ajuda ", "Preciso de ajuda para levantar."))
        assertFalse(NeuralContract.allowed("Meu nome é ", "Meu nome é Maria."))
        assertFalse(NeuralContract.allowed("Meu nome é ", "Meu nome é [Nome]."))
        assertFalse(NeuralContract.allowed("Eu tenho ", "Eu tenho 30 anos."))
        assertFalse(NeuralContract.allowed("Oi ", "Oi mensagem curta em português do Brasil"))
        assertFalse(NeuralContract.allowed("Oi ", "Oi 你好"))
        // Gramática de junção: a continuação respeita o que já está escrito.
        assertEquals(listOf("juncao_invalida"), NeuralContract.violations("Nós precisamos de ", "Nós precisamos de da água."))
        assertFalse(NeuralContract.allowed("Eu quero o ", "Eu quero o um copo"))
        assertFalse(NeuralContract.allowed("Eu vou ", "Eu vou para do quarto"))
        assertTrue(NeuralContract.allowed("Nós precisamos de ", "Nós precisamos de um copo de água."))
        assertTrue(NeuralContract.allowed("Eu quero o ", "Eu quero o meu remédio."))
        assertFalse(NeuralContract.allowed("Vamos ", "Vamos ver ver ver ver ver"))
        assertTrue(NeuralContract.allowed("Vamos ver ", "Vamos ver TV."))
        assertTrue(NeuralContract.allowed("Bom dia. ", "Bom dia. Eu quero café."))
    }

    @Test
    fun learnedNamesAndNumbersAreNotInvented() {
        val learned = "Quero ver a Ana amanhã. Moro no 302."
        assertTrue(NeuralContract.allowed("Vou ligar para ", "Vou ligar para a Ana.", learned))
        assertFalse(NeuralContract.allowed("Vou ligar para ", "Vou ligar para a Maria.", learned))
        assertTrue(NeuralContract.allowed("Meu apartamento é o ", "Meu apartamento é o 302.", learned))
        assertFalse(NeuralContract.allowed("Meu apartamento é o ", "Meu apartamento é o 301.", learned))
        // Alarme continua exigindo o rascunho, mesmo que a pessoa já tenha falado algo parecido.
        assertFalse(NeuralContract.allowed("Eu estou ", "Eu estou precisando de ajuda.", "Preciso de ajuda."))
    }

    @Test
    fun inventedWordsAreDropped() {
        val v = br.com.capixalma.engine.prediction.Vocabulary.default
        assertFalse(NeuralContract.allowed("Eu ", "Eu gost de você.", isWord = v::isWord))
        assertFalse(NeuralContract.allowed("Eu estou ", "Eu estou muit cansado.", isWord = v::isWord))
        assertTrue(NeuralContract.allowed("Eu estou ", "Eu estou muito cansado.", isWord = v::isWord))
        // Palavra própria da pessoa (já falada) passa.
        assertTrue(NeuralContract.allowed("Vamos no ", "Vamos no zap.", learned = "Me chama no zap", isWord = v::isWord))
    }

    @Test
    fun spellingRepairForPromptAndMemory() {
        val v = br.com.capixalma.engine.prediction.Vocabulary.default
        assertEquals("Eu quero água com ", SpellingRepair.forPrompt("Eu qero agua com ", v))
        assertEquals("Voce", SpellingRepair.forPrompt("Voce", v), "palavra ainda sendo digitada fica como está")
        assertEquals("Você esta com o Pedro?", SpellingRepair.forMemory("Voce esta com o Pedro?", v), "\"esta\" existe; só o acento óbvio muda")
        assertEquals(null, SpellingRepair.forMemory("Eu qero sair", v), "erro que não é só acento não é aprendido")
    }

    @Test
    fun cutsBranches() {
        assertEquals(" tudo bem?", NeuralContinuations.cut(Branch(" tudo bem? E você", false), 4))
        assertEquals(" falar com você sobre", NeuralContinuations.cut(Branch(" falar com você sobre umas coi", false), 4))
        assertEquals(" água", NeuralContinuations.cut(Branch(" água", true), 4))
        assertNull(NeuralContinuations.cut(Branch("  ", true), 4))
    }

    @Test
    fun newWordAfterSpaceInsertsAtCursor() {
        val out = NeuralContinuations.toSuggestions(request("Eu queria "), listOf(Branch(" ouvir uma música.", true), Branch("s", true)))
        assertEquals(1, out.size)
        val s = out.single()
        assertEquals("ouvir uma música.", s.text)
        assertEquals(TextRange(10, 10), s.replacementRange)
        assertEquals(SuggestionSource.NEURAL, s.source)
        assertEquals(SuggestionKind.PHRASE, s.kind)
        assertEquals(7, s.revision)
    }

    @Test
    fun partialWordIsCompletedNotDuplicated() {
        val out = NeuralContinuations.toSuggestions(request("Eu quero ág"), listOf(Branch("ua.", true), Branch(" de novo", true)))
        assertEquals("água.", out[0].text)
        assertEquals(TextRange(9, 11), out[0].replacementRange)
        assertEquals("de novo", out[1].text)
        assertEquals(TextRange(11, 11), out[1].replacementRange)
    }

    @Test
    fun filtersAndDedupes() {
        val out = NeuralContinuations.toSuggestions(
            request("Meu nome é "),
            listOf(Branch(" Ana.", true), Branch(" muito bonito.", true), Branch(" muito bonito.", true), Branch(" [Nome].", true)),
        )
        assertEquals(listOf("muito bonito."), out.map { it.text })
    }
}

class NeuralContractPatternTest {
    /**
     * O Android usa ICU, que recusa `]` e `}` sem escape fora de classe; a JVM aceita.
     * Garante que todo padrão do contrato só usa essas chaves escapadas.
     */
    @Test
    fun patternsAreIcuSafe() {
        val source = java.io.File("src/main/kotlin/br/com/capixalma/engine/prediction/neural/NeuralContract.kt").readText()
        val patterns = Regex("Regex\\(\"\"\"(.*?)\"\"\"").findAll(source).map { it.groupValues[1] }.toList()
        assertTrue(patterns.isNotEmpty())
        for (p in patterns) {
            var inClass = false
            var i = 0
            while (i < p.length) {
                val c = p[i]
                when {
                    // \p{L} e \P{L} (propriedades Unicode) são válidos no ICU: pula até a chave final.
                    c == '\\' && p.getOrNull(i + 1) in setOf('p', 'P') && p.getOrNull(i + 2) == '{' -> i = p.indexOf('}', i)
                    c == '\\' -> i++
                    c == '[' && !inClass -> { inClass = true; if (p.getOrNull(i + 1) == '^') i++; if (p.getOrNull(i + 1) == ']') i++ }
                    c == ']' && inClass -> inClass = false
                    (c == ']' || c == '}') && !inClass -> throw AssertionError("'$c' sem escape em: $p")
                    c == '{' && !inClass && p.getOrNull(i + 1)?.isDigit() != true -> throw AssertionError("'{' sem escape em: $p")
                }
                i++
            }
        }
    }
}
