package br.com.capixalma.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import br.com.capixalma.core.data.settings.DataStoreSettingsRepository
import br.com.capixalma.core.domain.settings.TargetSize
import br.com.capixalma.core.domain.settings.ThemeMode
import br.com.capixalma.core.domain.settings.UserSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.repository() = DataStoreSettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.newFile("settings.preferences_pb").also { it.delete() } },
    )

    @Test
    fun `retorna padrões quando vazio`() = runTest {
        assertEquals(UserSettings(), repository().settings.first())
    }

    @Test
    fun `grava e lê preferências limitando valores`() = runTest {
        val repo = repository()

        repo.update { it.copy(themeMode = ThemeMode.DARK, targetSize = TargetSize.EXTRA_LARGE, textScale = 5f, phraseTapSpeaks = true) }

        val saved = repo.settings.first()
        assertEquals(ThemeMode.DARK, saved.themeMode)
        assertEquals(TargetSize.EXTRA_LARGE, saved.targetSize)
        assertEquals(2.0f, saved.textScale)
        assertEquals(true, saved.phraseTapSpeaks)
    }
}
