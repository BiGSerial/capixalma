package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.prediction.LearnedSequence
import br.com.capixalma.core.domain.prediction.LearningRepository
import br.com.capixalma.core.domain.prediction.PredictionContext
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.SequenceKey
import br.com.capixalma.core.domain.prediction.SuggestionSource
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FakeLearningRepository : LearningRepository {
    val stored = LinkedHashMap<SequenceKey, LearnedSequence>()
    var clears = 0

    override suspend fun load(): List<LearnedSequence> = stored.values.toList()

    override suspend fun record(sequences: List<SequenceKey>, nowMillis: Long) {
        sequences.forEach { key -> stored[key] = LearnedSequence(key, (stored[key]?.count ?: 0) + 1, nowMillis) }
    }

    override suspend fun clear() {
        stored.clear()
        clears++
    }
}

class PersonalModelTest {
    private var now = 1_000_000L
    private val repo = FakeLearningRepository()
    private val model = PersonalModel(repo, clock = { now })
    private val engine = RulePredictionEngine(lazy { RulePredictionEngine.Resources.load() }, model)

    private suspend fun rank(text: String, word: String, personal: Boolean = true): Int =
        engine.suggest(PredictionRequest("pt-BR", text, 1, text.length, 16, PredictionContext(usePersonal = personal)))
            .filterNot { it.kind.isPunctuation }.indexOfFirst { it.text == word }

    @Test
    fun `não aprende palavras com erro e oferece os inícios de frase da pessoa`() = runTest {
        val checked = PersonalModel(repo, clock = { now }, isWord = { Vocabulary.default.isWord(it) }).apply { enabled = true }
        val rules = RulePredictionEngine(lazy { RulePredictionEngine.Resources.load() }, checked).also { it.warmUpVocabulary() }
        checked.learn("Eu qero pipoca.")
        assertTrue(repo.stored.keys.none { it.next == "qero" || "qero" in it.context }, "erro de digitação não é aprendido")
        repeat(3) { checked.learn("Bom dia, Flamengo ganhou ontem.") }
        repeat(2) { checked.learn("Cadê o controle da televisão?") }
        val start = rules.suggest(PredictionRequest("pt-BR", "", 1, 0, 12, PredictionContext(usePersonal = true)))
        assertTrue(start.take(4).any { it.text == "Bom dia" }, start.map { it.text }.toString())
        assertTrue(start.any { it.text.startsWith("Cadê o controle") }, start.map { it.text }.toString())
        val next = rules.suggest(PredictionRequest("pt-BR", "Bom dia, ", 1, 9, 12, PredictionContext(usePersonal = true)))
        assertTrue(next.any { it.text.startsWith("flamengo", ignoreCase = true) }, "palavra fora do léxico aprendida: ${next.map { it.text }}")
    }

    @Test
    fun `desligado não aprende nem grava`() = runTest {
        model.enabled = false
        model.learn("Eu quero pipoca.")
        assertEquals(0, model.size())
        assertTrue(repo.stored.isEmpty())
    }

    @Test
    fun `aprende expressões confirmadas e passa a sugeri-las`() = runTest {
        model.enabled = true
        val before = rank("Eu quero ", "ver")
        repeat(3) { model.learn("Eu quero ver o jardim.") }
        val after = rank("Eu quero ", "ver")
        assertTrue(after in 0 until before || (before == -1 && after >= 0), "antes=$before depois=$after")
        assertTrue(repo.stored.isNotEmpty())
        val suggestion = engine.suggest(PredictionRequest("pt-BR", "Eu quero ver o ", 1, 15, 12, PredictionContext(usePersonal = true)))
        assertTrue(suggestion.any { it.text == "jardim" }, suggestion.map { it.text }.toString())
    }

    @Test
    fun `sem permissão de uso o histórico não influencia`() = runTest {
        model.enabled = true
        repeat(5) { model.learn("Eu quero ver o jardim.") }
        val withPersonal = engine.suggest(PredictionRequest("pt-BR", "Eu quero ver o ", 1, 15, 12, PredictionContext(usePersonal = true)))
        val without = engine.suggest(PredictionRequest("pt-BR", "Eu quero ver o ", 1, 15, 12, PredictionContext(usePersonal = false)))
        assertTrue(withPersonal.any { it.source == SuggestionSource.PERSONAL })
        assertTrue(without.none { it.source == SuggestionSource.PERSONAL })
    }

    @Test
    fun `esquecer apaga memória e armazenamento`() = runTest {
        model.enabled = true
        model.learn("Bom dia, Maria.")
        model.forget()
        assertEquals(0, model.size())
        assertEquals(1, repo.clears)
        assertTrue(repo.stored.isEmpty())
    }

    @Test
    fun `recarrega o histórico salvo`() = runTest {
        model.enabled = true
        model.learn("Eu quero ver o jardim.")
        val reloaded = PersonalModel(repo, clock = { now }).apply { enabled = true }
        reloaded.load()
        assertEquals(model.size(), reloaded.size())
    }

    @Test
    fun `recência reduz o peso de usos antigos`() = runTest {
        model.enabled = true
        model.learn("Eu quero ver o jardim.")
        val fresh = model.probability("ver", "o", "jardim")
        now += 60L * 24 * 60 * 60 * 1000 // 60 dias
        val old = model.probability("ver", "o", "jardim")
        assertTrue(old < fresh / 3, "fresh=$fresh old=$old")
    }

    @Test
    fun `sequências cobrem contexto de uma e duas palavras`() {
        val keys = PersonalModel.sequences("Eu quero água.")
        assertTrue(SequenceKey("<s>", "eu") in keys)
        assertTrue(SequenceKey("eu quero", "água") in keys)
        assertTrue(SequenceKey("água", ".") in keys)
    }
}
