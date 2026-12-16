package tech.bagaly.seli.phone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Palette de la montre (décision du 12/12 : même thème unique, sombre), reprise des maquettes du compagnon : nuit,
 * sable, or, vert profond.
 */
object SeliColors {
    val Night = Color(0xFF0F2A2E)
    val NightHigh = Color(0xFF16302F)
    val NightLine = Color(0xFF22403E)
    val NavBar = Color(0xFF0B2124)
    // Contraste d'au moins 3:1 sur le fond (bords des champs et des boutons, revue du 12/12).
    val Outline = Color(0xFF7A9792)
    val Sand = Color(0xFFF3EAD8)
    val Gold = Color(0xFFD9A441)
    val GoldLight = Color(0xFFF3D48A)
    val Green = Color(0xFF1F5C4F)
    val GreenText = Color(0xFFCFE5DC)
    val Gray = Color(0xFFB9C3BD)
    val Ok = Color(0xFF5FBF9F)
    val OkText = Color(0xFF9FD8C4)

    // Précision de la boussole (16/12), les mêmes que sur la montre ; le mot est toujours écrit, jamais la couleur seule.
    val LevelGood = Color(0xFF6FD0A8)
    val LevelMedium = Color(0xFFFFA65C)
    val LevelLow = Color(0xFFFF8A80)
}

private val scheme = darkColorScheme(
    primary = SeliColors.Gold,
    onPrimary = SeliColors.Night,
    primaryContainer = SeliColors.Green,
    onPrimaryContainer = SeliColors.Sand,
    secondary = SeliColors.GoldLight,
    onSecondary = SeliColors.Night,
    secondaryContainer = SeliColors.NightLine,
    onSecondaryContainer = SeliColors.GoldLight,
    background = SeliColors.Night,
    onBackground = SeliColors.Sand,
    surface = SeliColors.Night,
    onSurface = SeliColors.Sand,
    surfaceVariant = SeliColors.NightHigh,
    onSurfaceVariant = SeliColors.Gray,
    surfaceContainerLowest = SeliColors.NavBar,
    surfaceContainerLow = SeliColors.NightHigh,
    surfaceContainer = SeliColors.NightHigh,
    surfaceContainerHigh = SeliColors.NightHigh,
    surfaceContainerHighest = SeliColors.NightLine,
    outline = SeliColors.Outline,
    outlineVariant = SeliColors.NightLine,
)

@Composable
fun PhoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
