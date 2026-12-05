package br.com.capixalma.core.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CategoryEntity::class, PhraseEntity::class, DraftEntity::class, LearnedSequenceEntity::class],
    version = 2,
    exportSchema = true,
    // v2 (ADR 0008): só adiciona a tabela de aprendizado; frases e rascunho ficam intactos.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
internal abstract class CapixalmaDatabase : RoomDatabase() {
    abstract fun phraseDao(): PhraseDao

    abstract fun draftDao(): DraftDao

    abstract fun learningDao(): LearningDao

    companion object {
        const val NAME: String = "capixalma.db"

        fun build(context: Context, name: String? = NAME): CapixalmaDatabase {
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, CapixalmaDatabase::class.java)
            } else {
                Room.databaseBuilder(context, CapixalmaDatabase::class.java, name)
            }
            // Sem fallbackToDestructiveMigration: migrações ausentes devem falhar no teste, nunca apagar dados.
            return builder.addCallback(SeedCallback).build()
        }
    }

    /** Frases iniciais genéricas, inseridas só na criação do banco. */
    private object SeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            SeedPhrases.categories.forEachIndexed { categoryIndex, category ->
                val categoryId = categoryIndex + 1L
                db.execSQL(
                    "INSERT INTO category (id, name, position) VALUES (?, ?, ?)",
                    arrayOf<Any>(categoryId, category.name, categoryIndex),
                )
                category.phrases.forEachIndexed { phraseIndex, text ->
                    db.execSQL(
                        "INSERT INTO phrase (category_id, text, position, favorite) VALUES (?, ?, ?, 0)",
                        arrayOf<Any>(categoryId, text, phraseIndex),
                    )
                }
            }
        }
    }
}
