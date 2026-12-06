package br.com.capixalma

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Inicialização real do app (banco, preferências e motor de voz do aparelho). */
@RunWith(AndroidJUnit4::class)
class AppLaunchTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun abreTelaDeComunicacao() {
        compose.onNodeWithText("Falar").assertIsDisplayed()
        compose.onNodeWithText("Sim").assertIsDisplayed()
        // Modo principal é Sugestões; o teclado continua a um toque.
        compose.onNodeWithText("Teclado").assertIsDisplayed()
    }
}
