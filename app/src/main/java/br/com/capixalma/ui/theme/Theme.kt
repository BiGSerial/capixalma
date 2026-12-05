package br.com.capixalma.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.capixalma.core.domain.settings.ThemeMode
import br.com.capixalma.core.domain.settings.UserSettings

// Paleta de alto contraste (texto/fundo > 12:1). Cores dinâmicas desativadas
// de propósito: a aparência deve ser previsível para o usuário e o cuidador.
private val LightColors = lightColorScheme(
    primary = Color(0xFF0B3D5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6ECFF),
    onPrimaryContainer = Color(0xFF001E31),
    secondary = Color(0xFF1B5E20),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF2DC),
    onSecondaryContainer = Color(0xFF002204),
    tertiary = Color(0xFF8C1D18),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD5),
    onTertiaryContainer = Color(0xFF410001),
    error = Color(0xFFB3261E),
    onError = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFE8ECF0),
    onSurfaceVariant = Color(0xFF1F262C),
    outline = Color(0xFF3F4850),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB8E1FF),
    onPrimary = Color(0xFF00243A),
    primaryContainer = Color(0xFF0B3D5C),
    onPrimaryContainer = Color(0xFFE3F2FF),
    secondary = Color(0xFFB7F0B4),
    onSecondary = Color(0xFF00390A),
    secondaryContainer = Color(0xFF1B4D20),
    onSecondaryContainer = Color(0xFFE5FFE2),
    tertiary = Color(0xFFFFB4A9),
    onTertiary = Color(0xFF5F1410),
    tertiaryContainer = Color(0xFF7A1F19),
    onTertiaryContainer = Color(0xFFFFE9E5),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1E252B),
    onSurfaceVariant = Color(0xFFE3E9EF),
    outline = Color(0xFFA9B4BE),
)

/** Altura preferida dos alvos principais (configurável: 64, 80 ou 96 dp). */
val LocalTargetSize = staticCompositionLocalOf { 64.dp }

/** Mínimo absoluto de qualquer alvo tocável. */
val MinTarget: Dp = 48.dp

@Composable
fun CapixalmaTheme(
    settings: UserSettings = UserSettings(),
    content: @Composable () -> Unit,
) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val base = LocalDensity.current
    // Escala própria do app somada à escala de fonte do sistema.
    val density = Density(base.density, base.fontScale * settings.textScale)
    CompositionLocalProvider(LocalDensity provides density, LocalTargetSize provides settings.targetSize.dp.dp) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
    }
}
