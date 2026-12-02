package tech.bagaly.seli.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.ramadan.RamadanCalendarScreen
import tech.bagaly.seli.ui.theme.SeliTheme
import java.time.LocalDate
import java.time.ZoneId

/** Revue du 02/12 : marge d'imsak à 0, la colonne s'appelle « Fajr » (cahier 6.2), pas « Imsak ». */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class RamadanCalendarFajrTest {

    @get:Rule
    val compose = createComposeRule()

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")

    private fun shows(prefix: String) =
        compose.onAllNodesWithText(prefix, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `marge a 0 - Fajr et non Imsak`() {
        compose.setContent { SeliTheme { RamadanCalendarScreen(SeliSettings(onboardingDone = true, place = paris, imsakMinutes = 0), date = LocalDate.of(2027, 2, 1)) } }
        compose.waitForIdle()
        assertTrue("« Fajr … · Iftar … » attendu", shows("Fajr "))
        assertTrue("pas d'« Imsak »", !shows("Imsak "))
    }

    @Test
    fun `marge de 10 min - Imsak`() {
        compose.setContent { SeliTheme { RamadanCalendarScreen(SeliSettings(onboardingDone = true, place = paris, imsakMinutes = 10), date = LocalDate.of(2027, 2, 1)) } }
        compose.waitForIdle()
        assertTrue(shows("Imsak "))
    }
}
