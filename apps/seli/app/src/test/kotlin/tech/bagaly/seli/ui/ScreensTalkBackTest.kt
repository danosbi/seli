package tech.bagaly.seli.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.qibla.QiblaScreen
import tech.bagaly.seli.ui.ramadan.RamadanCalendarScreen
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.ui.today.TodayScreen
import tech.bagaly.seli.ui.week.WeekScreen
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * BC103 (revue TalkBack de l'appli, 10/12) : une annonce par information complète, les heures estimées lues
 * « environ », les changements de valeur annoncés.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w227dp-h3000dp")
class ScreensTalkBackTest {

    @get:Rule
    val compose = createComposeRule()

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val oslo = Place(59.9139, 10.7522, ZoneId.of("Europe/Oslo"), "Oslo", "NO")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { SeliTheme { content() } }
        compose.waitForIdle()
    }

    /** Textes de chaque élément qui affiche [text] (un élément = une annonce de TalkBack). */
    private fun stops(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes()
        .map { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    @Test
    fun `Aujourd'hui - la prochaine priere en une annonce`() {
        val at = LocalDateTime.parse("2026-12-10T10:00:00").atZone(paris.zoneId).toInstant()
        show { TodayScreen(settings, {}, {}, {}, clock = { at }) }
        assertEquals(listOf(listOf("Dhohr", "12:45", "dans 2\u00A0h\u00A045")), stops("dans 2\u00A0h\u00A045"))
    }

    @Test
    fun `7 jours - le jour et sa date en une annonce, en titre`() {
        show { WeekScreen(settings) }
        val node = compose.onAllNodesWithText("Aujourd'hui").fetchSemanticsNodes().single()
        assertEquals(2, node.config.getOrNull(SemanticsProperties.Text).orEmpty().size)
        assertTrue(node.config.contains(SemanticsProperties.Heading))
    }

    @Test
    fun `calendrier du Ramadan - une annonce par jour`() {
        show { RamadanCalendarScreen(settings, LocalDate.of(2027, 2, 20)) }
        val node = compose.onAllNodesWithText("Ramadan · jour 1").fetchSemanticsNodes().single()
        val spoken = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        assertEquals(listOf("Ramadan, jour 1", "lundi 8 février", "Imsak 06:13, Iftar 18:00"), spoken)
    }

    @Test
    fun `heures estimees des notes - environ`() {
        val at = LocalDateTime.parse("2027-06-15T15:00:00").atZone(oslo.zoneId).toInstant()
        show { TodayScreen(settings.copy(place = oslo), {}, {}, {}, clock = { at }) }
        val spoken = compose.onAllNodesWithText("≈", substring = true).fetchSemanticsNodes()
            .map { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() }
        assertTrue(spoken.isNotEmpty())
        spoken.forEach { assertTrue(it, it.contains("environ") && !it.contains("≈")) }
    }

    @Test
    @Config(qualifiers = "fr-w227dp-h227dp-round")
    fun `reglage pas a pas - la nouvelle valeur est annoncee`() {
        show {
            var v by remember { mutableStateOf(0) }
            StepperScreen("Décalage hégirien", v, -2..2, { "$it j" }, { v = it }, detail = { "${2 + it} Rajab 1448" })
        }
        compose.onNodeWithContentDescription("Augmenter", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Augmenter").performClick()
        val value = compose.onNodeWithContentDescription("1 j, 3 Rajab 1448").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, value.config.getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test
    fun `Qibla - la direction n'est dite qu'une fois`() {
        show { QiblaScreen(settings) }
        compose.onNodeWithContentDescription("119° depuis le nord", substring = true).assertExists()
        compose.onAllNodesWithText("119° depuis le nord").assertCountEquals(0)
    }
}
