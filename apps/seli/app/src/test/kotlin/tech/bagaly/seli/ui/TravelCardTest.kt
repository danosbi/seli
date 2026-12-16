package tech.bagaly.seli.ui

import android.Manifest
import android.location.LocationManager
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import java.time.ZoneId
import java.util.TimeZone

/**
 * Carte « Vous avez changé de fuseau horaire » (décision du 05/12, recette point 2), dans l'appli entière : ses trois
 * réponses, et les défauts trouvés sur ce chemin pendant la recette du 04/12 (ville touchée sans effet, localisation
 * coupée sans message).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class TravelCardTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val original = TimeZone.getDefault()
    private val app get() = RuntimeEnvironment.getApplication()
    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")

    @After
    fun restore() = TimeZone.setDefault(original)

    /** Niort choisie avec la montre à Paris, montre passée sur Bamako, appli ouverte. */
    private fun open(mode: LocationMode = LocationMode.CITY): ActivityScenario<MainActivity> {
        runBlocking {
            app.seli.settings.update {
                it.copy(onboardingDone = true, methodConfirmed = true, locationMode = mode, place = niort, zoneAcknowledged = "Europe/Paris", locationCheckedAt = System.currentTimeMillis())
            }
        }
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Bamako"))
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        return scenario
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Vrai si [text] est dans la liste, au besoin plus bas (les éléments hors de l'écran ne sont pas composés). */
    private fun inList(text: String): Boolean = try {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text, substring = true))
        true
    } catch (_: AssertionError) {
        false
    }

    @Test
    fun `carte, etiquette de la ville, puis Garder`() {
        open().use {
            assertTrue(shown("Vous avez changé de fuseau horaire (UTC+0). Mettre à jour votre ville\u00a0?"))
            assertTrue(inList("Horaires à l'heure de Niort (UTC+1)"))
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Garder Niort"))
            compose.onNodeWithText("Garder Niort").performClick()
            compose.waitForIdle()
            Thread.sleep(200)
            compose.waitForIdle()
            assertTrue("carte masquée", !shown("Mettre à jour votre ville"))
            assertTrue("l'étiquette reste", inList("Horaires à l'heure de Niort (UTC+1)"))
        }
    }

    @Test
    fun `Choisir une ville - la ville touchee est prise et l'on revient a Aujourd'hui`() {
        open().use { scenario ->
            compose.onNodeWithText("Choisir une ville").performScrollTo().performClick()
            compose.waitForIdle()
            scenario.onActivity { ViewModelProvider(it)[OnboardingViewModel::class.java].search("Bamako") }
            var waited = 0
            while (!shown("Mali") && waited++ < 100) { Thread.sleep(50); compose.waitForIdle() }
            compose.onNodeWithText("Bamako").performScrollTo().performClick()
            compose.waitForIdle()
            Thread.sleep(200)
            compose.waitForIdle()
            val s = runBlocking { app.seli.settings.readOrNull() }!!
            assertEquals("Bamako", s.place!!.name)
            assertEquals(ZoneId.of("Africa/Bamako"), s.place!!.zoneId)
            assertTrue("retour à Aujourd'hui, sans carte", shown("Bamako") && !shown("Mettre à jour votre ville"))
        }
    }

    @Test
    fun `Utiliser ma position, localisation coupee - message et acces aux villes`() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(false)
        open().use {
            compose.onNodeWithText("Utiliser ma position").performScrollTo().performClick()
            compose.waitForIdle()
            var waited = 0
            while (!shown("localisation est désactivée") && waited++ < 100) { Thread.sleep(50); compose.waitForIdle() }
            assertTrue(shown("La localisation est désactivée sur la montre."))
            assertTrue(inList("Choisir une ville"))
            assertTrue("relancer une fois la localisation activée", inList("Réessayer"))
        }
    }
}
