package tech.bagaly.seli.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Test
import tech.bagaly.seli.ui.theme.SeliColors
import kotlin.math.max
import kotlin.math.min
import kotlin.test.assertTrue

/**
 * Contrastes du texte (WCAG 2.1 AA : 4,5:1 pour le petit texte), paire par paire telle qu'utilisée dans les écrans,
 * la tuile et le widget (revue du 01/12, BC17).
 */
class ContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test
    fun `texte sur les fonds de l'appli - au moins 4,5 pour 1`() {
        val pairs = mapOf(
            "Sand / noir" to (SeliColors.Sand to Color.Black),
            "Gray / noir" to (SeliColors.Gray to Color.Black),
            "Dim / noir (prières passées)" to (SeliColors.Dim to Color.Black),
            "GoldLight / noir" to (SeliColors.GoldLight to Color.Black),
            "Sand / Green (carte du jour)" to (SeliColors.Sand to SeliColors.Green),
            "GoldLight / Green (jour de Ramadan)" to (SeliColors.GoldLight to SeliColors.Green),
            "Gray / NightHigh (autres cartes)" to (SeliColors.Gray to SeliColors.NightHigh),
            "Sand / NightHigh (widget)" to (SeliColors.Sand to SeliColors.NightHigh),
            "GoldLight / NightHigh (widget, prochaine)" to (SeliColors.GoldLight to SeliColors.NightHigh),
            "DimOnCard / NightHigh (widget, passées)" to (SeliColors.DimOnCard to SeliColors.NightHigh),
            "Night / Gold (bouton principal)" to (SeliColors.Night to SeliColors.Gold),
        )
        for ((name, pair) in pairs) {
            val r = ratio(pair.first, pair.second)
            assertTrue(r >= 4.5, "$name : ${"%.2f".format(r)}:1")
        }
    }
}
