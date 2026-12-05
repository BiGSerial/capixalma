package br.com.capixalma.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import br.com.capixalma.core.data.settings.DataStoreSettingsRepository
import br.com.capixalma.core.domain.prediction.SpeakerGender
import br.com.capixalma.core.domain.settings.InputMode
import br.com.capixalma.core.domain.settings.SuggestionCount
import br.com.capixalma.core.domain.settings.Synthesizer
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

    @Test
    fun `grava e remove a voz Piper escolhida`() = runTest {
        val repo = repository()

        repo.update { it.copy(synthesizer = Synthesizer.PIPER, piperVoiceId = "pt_BR-cadu-medium", piperIntonationVariation = 3f) }
        assertEquals("pt_BR-cadu-medium", repo.settings.first().piperVoiceId)
        assertEquals(1.0f, repo.settings.first().piperIntonationVariation)

        repo.update { it.copy(piperVoiceId = null) }
        assertEquals(null, repo.settings.first().piperVoiceId)
        assertEquals(Synthesizer.PIPER, repo.settings.first().synthesizer)
    }

    @Test
    fun `aprendizado vem desligado e modo preditivo é o padrão`() = runTest {
        val saved = repository().settings.first()
        assertEquals(false, saved.learningEnabled)
        assertEquals(InputMode.PREDICTIVE, saved.inputMode)
    }

    @Test
    fun `grava preferências de predição`() = runTest {
        val repo = repository()

        repo.update {
            it.copy(inputMode = InputMode.KEYBOARD, suggestionCount = SuggestionCount.FEW, speakerGender = SpeakerGender.FEMININE, learningEnabled = true)
        }

        val saved = repo.settings.first()
        assertEquals(InputMode.KEYBOARD, saved.inputMode)
        assertEquals(SuggestionCount.FEW, saved.suggestionCount)
        assertEquals(SpeakerGender.FEMININE, saved.speakerGender)
        assertEquals(true, saved.learningEnabled)
    }
}
