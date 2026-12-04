package fr.aurelien.geopose.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = Green40,
    onPrimary = OnGreen40,
    primaryContainer = GreenContainer40,
    onPrimaryContainer = OnGreenContainer40,
    secondary = Moss40,
    secondaryContainer = MossContainer40,
    tertiary = Earth40,
    tertiaryContainer = EarthContainer40,
    background = Background40,
    surface = Surface40,
    surfaceVariant = SurfaceVariant40,
)

private val DarkColorScheme = darkColorScheme(
    primary = Green80,
    onPrimary = OnGreen80,
    primaryContainer = GreenContainer80,
    onPrimaryContainer = OnGreenContainer80,
    secondary = Moss80,
    secondaryContainer = MossContainer80,
    tertiary = Earth80,
    tertiaryContainer = EarthContainer80,
    background = Background80,
    surface = Surface80,
    surfaceVariant = SurfaceVariant80,
)

/** Thème vert de l'appli (les couleurs dynamiques du téléphone ne sont pas utilisées). */
@Composable
fun GeoPoseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content,
    )
}
