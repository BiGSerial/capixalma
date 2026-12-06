package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.prediction.PredictionContext
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.SpeakerGender
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionKind
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class RulePredictionEngineTest {
    private val engine = SharedEngine.engine

    private fun suggest(text: String, limit: Int = 12, context: PredictionContext = PredictionContext()): List<Suggestion> =
        runBlocking { engine.suggest(PredictionRequest("pt-BR", text, revision = 1, cursor = text.length, limit = limit, context = context)) }

    private fun words(text: String, limit: Int = 12, context: PredictionContext = PredictionContext()) =
        suggest(text, limit, context).filterNot { it.kind.isPunctuation }.map { it.text }

    private fun bestMark(text: String) = suggest(text).filter { it.kind.isPunctuation }.maxBy { it.score }.text

    /** Constrói a frase só escolhendo sugestões, como o usuário faria sem teclado. */
    private fun build(vararg steps: String, limit: Int = 12): String {
        var text = ""
        for (step in steps) {
            val all = suggest(text, limit)
            val choice = all.firstOrNull { it.text == step }
                ?: fail("'$step' não sugerido após '$text': ${all.map { it.text }}")
            val before = text.substring(0, choice.replacementRange.start).let { if (choice.kind.isPunctuation) it.trimEnd() else it }
            val lead = if (!choice.kind.isPunctuation && before.isNotEmpty() && !before.endsWith(" ")) " " else ""
            text = before + lead + choice.text + " " + text.substring(choice.replacementRange.endExclusive)
            text = text.replace("  ", " ")
        }
        return text.trim()
    }

    @Test
    fun noSuggestionBreaksTheJunctionOfLinkingWords() {
        for (text in listOf("Nós precisamos de ", "Eu quero o ", "Preciso do ", "Vou com a minha ", "Eu moro em ")) {
            val last = text.trim().substringAfterLast(' ')
            val bad = suggest(text, limit = 16).filterNot { it.kind.isPunctuation || it.replacementRange.start < text.length }
                .filterNot { Junction.allows(last, it.text.substringBefore(' ')) }
            assertTrue(bad.isEmpty(), "$text → ${bad.map { it.text }}")
        }
    }

    @Test
    fun connectorRowFollowsTheSentence() {
        fun row(text: String): Pair<List<String>, List<String>> {
            val all = suggest(text, limit = 12, context = PredictionContext(connectorSlots = 4)).filterNot { it.kind.isPunctuation }
            val (connectors, rest) = all.partition { it.id.startsWith(PredictionContext.CONNECTOR_PREFIX) }
            return connectors.map { it.text } to rest.map { it.text }
        }
        val (afterNeed, restNeed) = row("Eu vou precisar ")
        assertEquals(4, afterNeed.size)
        assertEquals("de", afterNeed.first(), afterNeed.toString())
        assertFalse("de" in restNeed, "conectivo não se repete fora da linha")
        // Depois de "de": artigos indefinidos e possessivos; nada de "de da", "de do", "de o".
        val afterDe = row("Nós precisamos de ").first
        assertTrue(afterDe.containsAll(listOf("um", "uma")), afterDe.toString())
        assertTrue(afterDe.none { it in setOf("da", "do", "das", "dos", "o", "a", "de", "para") }, afterDe.toString())
        // Depois de artigo, contração ou possessivo vem o nome: a linha some e devolve o espaço.
        for (text in listOf("Eu quero um ", "Preciso do ", "Cadê a minha ", "Eu quero o ", "Nós precisamos de um ")) {
            assertTrue(row(text).first.isEmpty(), "$text → ${row(text).first}")
            assertTrue(row(text).second.size >= 10, "posições da linha voltam para as palavras: $text → ${row(text).second}")
        }
        // Preposição que não contrai aceita artigo definido.
        assertTrue(row("Vou sair com ").first.any { it in setOf("o", "a", "um", "uma", "meu", "minha") }, row("Vou sair com ").first.toString())
        assertTrue(row("Eu quero comer ").first.any { it in setOf("um", "uma") }, row("Eu quero comer ").first.toString())
        // Começo da frase: artigos e possessivos, com maiúscula; a linha nunca fica vazia.
        val start = row("").first
        assertEquals(4, start.size)
        assertTrue(start.all { it.first().isUpperCase() } && start.any { it in setOf("O", "A", "Um", "Uma", "Meu", "Minha") }, start.toString())
    }

    @Test
    fun linkingWordsStayAmongTheFirstSuggestions() {
        // A grade mostra ~6 palavras do motor lexical (a outra metade vem do modelo local).
        assertTrue("de" in words("Eu vou precisar ", limit = 6), words("Eu vou precisar ", limit = 6).toString())
        assertTrue(words("Eu quero comer ", limit = 6).any { it in setOf("um", "uma", "o", "a") })
        assertTrue(words("Preciso de ", limit = 6).any { it in setOf("do", "da") })
        // Quem já está no topo continua no topo.
        assertEquals("de", words("Eu gosto ").first())
        assertEquals("com", words("Eu preciso falar ").first())
    }

    @Test
    fun `constrói os exemplos da especificação sem teclado`() {
        assertEquals("Eu gostaria de beber um copo de água.", build("Eu", "gostaria de", "beber", "um", "copo de água", "."))
        assertEquals("Estou com dor na cabeça.", build("Estou", "com", "dor", "na", "cabeça", "."))
        assertEquals("Você pode me ajudar?", build("Você", "pode", "me ajudar", "?"))
    }

    @Test
    fun `inícios variados aparecem com a tela vazia`() {
        val start = words("")
        listOf("Eu", "Você", "Nós", "Quero", "Preciso", "Estou", "Não").forEach { assertTrue(it in start, "$it ausente em $start") }
        assertTrue(start.any { it in setOf("Onde", "Que", "O que", "Como") }, "sem pergunta em $start")
        assertTrue(start.any { it in setOf("Bom dia", "Oi", "Tudo bem") }, "sem saudação em $start")
    }

    @Test
    fun `conjuga o verbo pela pessoa do sujeito`() {
        assertTrue("quero" in words("Eu "))
        assertTrue("quer" in words("Você "))
        assertTrue("queremos" in words("Nós ") || "estamos" in words("Nós "))
        assertTrue("querem" in words("Eles ", limit = 16) || "estão" in words("Eles ", limit = 16))
        assertFalse("quero" in words("Você "))
        assertFalse("quer" in words("Eu "))
    }

    @Test
    fun `negação mantém a conjugação do sujeito`() {
        assertTrue("quero" in words("Eu não "))
        assertTrue("quer" in words("Você não "))
        assertTrue("quero" in words("Não "))
        assertTrue("não" in words("Eu ").map { it.lowercase() })
    }

    @Test
    fun `perguntas sugerem interrogação`() {
        assertEquals("?", bestMark("Você pode me ajudar "))
        assertEquals("?", bestMark("Onde está minha mãe "))
        assertEquals(".", bestMark("Eu quero água "))
    }

    @Test
    fun `concordância de gênero e número`() {
        val ela = words("Ela está ", limit = 16)
        assertTrue("cansada" in ela, "$ela")
        assertFalse("cansado" in ela)
        val nos = words("Nós estamos ", limit = 16)
        assertTrue("cansados" in nos || "cansadas" in nos, "$nos")
        assertFalse("cansado" in nos)
        val a = words("Eu quero a ", limit = 16)
        assertTrue("água" in a, "$a")
        assertFalse("remédio" in a)
        val os = words("Eu quero os ", limit = 16)
        assertTrue(os.all { word -> word.endsWith("s") }, "$os")
    }

    @Test
    fun `gênero de quem fala ordena sem bloquear`() {
        val feminine = words("Eu estou ", limit = 16, context = PredictionContext(speakerGender = SpeakerGender.FEMININE))
        assertTrue("cansada" in feminine && "cansado" in feminine)
        assertTrue(feminine.indexOf("cansada") < feminine.indexOf("cansado"))
        val masculine = words("Eu estou ", limit = 16, context = PredictionContext(speakerGender = SpeakerGender.MASCULINE))
        assertTrue(masculine.indexOf("cansado") < masculine.indexOf("cansada"))
    }

    @Test
    fun `contração substitui a preposição escolhida`() {
        val after = suggest("Estou com dor em ")
        val na = after.firstOrNull { it.text == "na" } ?: fail("sem 'na': ${after.map { it.text }}")
        assertEquals(SuggestionKind.CONTRACTION, na.kind)
        assertEquals("Estou com dor ".length, na.replacementRange.start)
        assertTrue(suggest("Preciso de ").any { it.text == "do" && it.replacementRange.start == "Preciso ".length })
    }

    @Test
    fun `completa prefixo digitado sem acento`() {
        assertTrue("água" in words("Eu quero ag"))
        val partial = suggest("Eu quero ag").first { it.text == "água" }
        assertEquals("Eu quero ".length, partial.replacementRange.start)
        assertTrue("cansado" in words("Estou cans") || "cansada" in words("Estou cans"))
    }

    @Test
    fun `frase não prevista não bloqueia nem falha`() {
        val unknown = suggest("Xablau zum ")
        assertTrue(unknown.isNotEmpty())
        // Prefixo sem correspondência: nenhuma sugestão de palavra, mas o teclado continua valendo.
        assertTrue(words("Eu quero zzz").isEmpty())
    }

    @Test
    fun `maiúscula no início de frase respeita a preferência`() {
        assertTrue("Eu" in words(""))
        assertTrue("eu" in words("", context = PredictionContext(capitalizeSentenceStart = false)))
        assertTrue(words("Estou bem. ").contains("Eu"))
    }

    @Test
    fun `ids estáveis e resultado determinístico`() {
        val a = suggest("Eu quero ")
        val b = suggest("Eu quero ")
        assertEquals(a.map { it.id to it.score }, b.map { it.id to it.score })
        assertEquals(a.map { it.id }.toSet().size, a.size)
    }

    @Test
    fun `respeita o limite e devolve as quatro pontuações`() {
        val all = suggest("Eu quero ", limit = 6)
        assertEquals(6, all.count { !it.kind.isPunctuation })
        assertEquals(setOf(".", "?", "!", ","), all.filter { it.kind.isPunctuation }.map { it.text }.toSet())
        assertTrue(suggest("").none { it.kind.isPunctuation })
    }

    @Test
    fun `completa palavras fora do léxico, com ou sem acento`() {
        assertTrue(words("Eu faço fisiot").any { it.startsWith("fisioterap") }, words("Eu faço fisiot").toString())
        assertEquals("você", words("Obrigado, voce").first())
        assertEquals("Água", words("Agua").first(), "sem acento, a palavra exata vem antes de \"aguarde\"")
        assertTrue(words("Eu qer").any { it.startsWith("quer") }, "começo com erro: ${words("Eu qer")}")
    }

    @Test
    fun `corrige a palavra anterior sem mexer no resto`() {
        val all = suggest("Eu qero ")
        val first = all.first()
        assertEquals("quero", first.text)
        assertEquals(3, first.replacementRange.start)
        assertEquals(7, first.replacementRange.endExclusive)
        assertTrue(suggest("Fui com o Juca ").none { it.id.startsWith("c:") }, "nome no meio da frase não é corrigido")
        assertTrue(suggest("Eu quero ").none { it.id.startsWith("c:") })
    }

    @Test
    fun `outro idioma não recebe sugestões`() = runBlocking {
        assertTrue(engine.suggest(PredictionRequest("en-US", "I ", 1, 2, 5)).isEmpty())
    }
}

/** Motor compartilhado entre testes (léxico carregado uma vez). */
internal object SharedEngine {
    val engine: RulePredictionEngine by lazy { RulePredictionEngine().also { it.warmUp(); it.warmUpVocabulary() } }
}
