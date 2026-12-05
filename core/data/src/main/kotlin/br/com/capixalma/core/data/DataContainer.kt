package br.com.capixalma.core.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import br.com.capixalma.core.data.db.CapixalmaDatabase
import br.com.capixalma.core.data.settings.DataStoreSettingsRepository
import br.com.capixalma.core.domain.editor.DraftRepository
import br.com.capixalma.core.domain.phrases.PhraseRepository
import br.com.capixalma.core.domain.prediction.LearningRepository
import br.com.capixalma.core.domain.settings.SettingsRepository

/** Ponto de criação da camada de dados (DI manual). Criar uma única vez por processo. */
public class DataContainer(context: Context) {
    private val database = CapixalmaDatabase.build(context.applicationContext)

    public val phrases: PhraseRepository = RoomPhraseRepository(database.phraseDao())
    public val drafts: DraftRepository = RoomDraftRepository(database.draftDao())
    public val learning: LearningRepository = RoomLearningRepository(database.learningDao())
    public val settings: SettingsRepository = DataStoreSettingsRepository(
        PreferenceDataStoreFactory.create { context.applicationContext.preferencesDataStoreFile("settings") },
    )
}
