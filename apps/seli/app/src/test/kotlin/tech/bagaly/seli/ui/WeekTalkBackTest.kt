package tech.bagaly.seli.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.ui.week.WeekScreen
import java.time.ZoneId

/**
 * BC101 (Pixel Watch 3, 09/12 au soir) : TalkBack lisait l'écran « 7 jours » ligne par ligne, « Fajr », « Chourouq »,
 * puis les heures. Chaque prière forme désormais un seul élément, nom et heure : « Fajr 07:20 ».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class WeekTalkBackTest {

    @get:Rule
    val compose = createComposeRule()

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")

    private fun texts(name: String) =
        compose.onAllNodesWithText(name).fetchSemanticsNodes()
            .map { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    @Test
    fun `chaque priere est lue avec son heure`() {
        compose.setContent { SeliTheme { WeekScreen(SeliSettings(onboardingDone = true, place = paris)) } }
        compose.waitForIdle()
        for (name in listOf("Fajr", "Chourouq", "Asr", "Maghrib", "Icha")) {
            val nodes = texts(name)
            assertTrue("$name affiché", nodes.isNotEmpty())
            nodes.forEach { parts ->
                assertEquals("$name : un seul élément, nom puis heure : $parts", 2, parts.size)
                assertEquals(name, parts[0])
                assertTrue("heure de $name : $parts", Regex("""\d{1,2}:\d{2}.*""").matches(parts[1]))
            }
        }
    }
}
