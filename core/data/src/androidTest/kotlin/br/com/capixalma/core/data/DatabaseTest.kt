package br.com.capixalma.core.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.capixalma.core.data.db.CapixalmaDatabase
import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.editor.StoredDraft
import br.com.capixalma.core.domain.editor.TextSelection
import br.com.capixalma.core.domain.prediction.SequenceKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = CapixalmaDatabase.build(context, name = null)
    private val drafts = RoomDraftRepository(database.draftDao())
    private val phrases = RoomPhraseRepository(database.phraseDao())

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), CapixalmaDatabase::class.java)

    @After
    fun close() = database.close()

    @Test
    fun rascunhoAntigoNaoSobrescreveNovo() = runTest {
        drafts.save(StoredDraft(Draft("novo", revision = 5), TextSelection.cursor(4)))
        drafts.save(StoredDraft(Draft("antigo", revision = 3), TextSelection.cursor(6)))

        assertEquals(Draft("novo", revision = 5), drafts.load()?.draft)
    }

    @Test
    fun rascunhoGuardaSelecaoNaMesmaRevisao() = runTest {
        drafts.save(StoredDraft(Draft("abc", revision = 2), TextSelection.cursor(3)))
        drafts.save(StoredDraft(Draft("abc", revision = 2), TextSelection(0, 1)))

        assertEquals(TextSelection(0, 1), drafts.load()?.selection)
    }

    @Test
    fun seedsGenericosSaoCriados() = runTest {
        val categories = phrases.categories.first()

        assertEquals(listOf("Conversa", "Humor", "Necessidades", "Conforto", "Família"), categories.map { it.name })
        assertTrue(phrases.phrases.first().size >= 25)
        assertTrue(phrases.phrases.first().none { it.favorite })
    }

    @Test
    fun crudDeFrasesEFavoritos() = runTest {
        val category = phrases.addCategory("  Médicos  ")
        val id = phrases.addPhrase(category, "Que horas é a consulta?")
        phrases.setFavorite(id, true)
        phrases.updatePhraseText(id, "Que horas é a consulta de hoje?")

        val saved = phrases.phrases.first().single { it.id == id }
        assertEquals("Que horas é a consulta de hoje?", saved.text)
        assertTrue(saved.favorite)
        assertEquals("Médicos", phrases.categories.first().single { it.id == category }.name)
    }

    @Test
    fun excluirCategoriaRemoveFrasesDela() = runTest {
        val category = phrases.addCategory("Temporária")
        phrases.addPhrase(category, "Frase de teste")

        phrases.deleteCategory(category)

        assertFalse(phrases.phrases.first().any { it.categoryId == category })
    }

    @Test
    fun esquemaVersao1ExportadoEValido() {
        // Cria o banco a partir do JSON exportado e valida contra as entidades atuais.
        migrationHelper.createDatabase(TEST_DB, 1).close()
        migrationHelper.runMigrationsAndValidate(TEST_DB, 1, true)
    }

    @Test
    fun migracao1Para2PreservaFrasesERascunho() {
        migrationHelper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL("INSERT INTO category (id, name, position) VALUES (1, 'Conversa', 0)")
            db.execSQL("INSERT INTO phrase (category_id, text, position, favorite) VALUES (1, 'Oi', 0, 1)")
            db.execSQL("INSERT INTO draft (id, text, revision, selection_anchor, selection_focus) VALUES (1, 'rascunho', 7, 8, 8)")
        }
        migrationHelper.runMigrationsAndValidate(TEST_DB, 2, true).use { db ->
            db.query("SELECT text, favorite FROM phrase").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Oi", c.getString(0))
                assertEquals(1, c.getInt(1))
            }
            db.query("SELECT text, revision FROM draft").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("rascunho", c.getString(0))
                assertEquals(7, c.getInt(1))
            }
            db.query("SELECT COUNT(*) FROM learned_sequence").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }
        }
    }

    @Test
    fun aprendizadoSomaFrequenciaGuardaRecenciaEApaga() = runTest {
        val learning = RoomLearningRepository(database.learningDao())
        val key = SequenceKey("eu quero", "água")
        learning.record(listOf(key, SequenceKey("<s>", "eu")), nowMillis = 100)
        learning.record(listOf(key), nowMillis = 200)

        val saved = learning.load().single { it.key == key }
        assertEquals(2, saved.count)
        assertEquals(200, saved.lastUsedMillis)
        assertEquals(2, learning.load().size)

        learning.clear()
        assertTrue(learning.load().isEmpty())
    }

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
