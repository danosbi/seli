package tech.bagaly.seli.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/** Palette de la maquette (docs/cahier-des-charges.html) : nuit, sable, or, vert profond. */
object SeliColors {
    val Night = Color(0xFF0F2A2E)
    val NightHigh = Color(0xFF16302F)
    val Sand = Color(0xFFF3EAD8)
    val Gold = Color(0xFFD9A441)
    val GoldLight = Color(0xFFF3D48A)
    val Green = Color(0xFF1F5C4F)
    val Gray = Color(0xFFB9C3BD)
    val Dim = Color(0xFF7F8C87)

    // Précision de la boussole (16/12), les mêmes sur le téléphone ; le mot est toujours écrit, jamais la couleur seule.
    val LevelGood = Color(0xFF6FD0A8)
    val LevelMedium = Color(0xFFFFA65C)
    val LevelLow = Color(0xFFFF8A80)
}

private val scheme = ColorScheme(
    primary = SeliColors.Gold,
    primaryDim = SeliColors.Gold,
    primaryContainer = SeliColors.Green,
    onPrimary = SeliColors.Night,
    onPrimaryContainer = SeliColors.Sand,
    secondary = SeliColors.GoldLight,
    onSecondary = SeliColors.Night,
    surfaceContainerLow = SeliColors.Night,
    surfaceContainer = SeliColors.NightHigh,
    surfaceContainerHigh = SeliColors.NightHigh,
    onSurface = SeliColors.Sand,
    onSurfaceVariant = SeliColors.Gray,
    background = Color.Black,
    onBackground = SeliColors.Sand,
)

@Composable
fun SeliTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
