package tech.bagaly.seli.ui

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.seli
import java.time.Duration
import java.time.ZoneId

/** Appli quittée puis rouverte (16/12 au soir) : l'accueil après un quart d'heure, le même écran avant ; saisie gardée. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class AwayHomeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private fun open(): ActivityScenario<MainActivity> {
        val zone = ZoneId.systemDefault()
        runBlocking {
            RuntimeEnvironment.getApplication().seli.settings.update {
                it.copy(
                    onboardingDone = true, methodConfirmed = true, locationMode = LocationMode.CITY,
                    place = Place(46.3237, -0.4588, zone, "Niort", "FR"), zoneAcknowledged = zone.id, locationCheckedAt = System.currentTimeMillis(),
                )
            }
        }
        return ActivityScenario.launch(MainActivity::class.java).also { compose.waitForIdle() }
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun ActivityScenario<MainActivity>.away(minutes: Long) {
        moveToState(Lifecycle.State.CREATED)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(minutes))
        moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    @Test
    fun `reglages quittes - toujours la apres cinq minutes, l'accueil apres un quart d'heure`() {
        open().use { scenario ->
            tap("Réglages")
            assertTrue(shown("Lieu"))
            scenario.away(5)
            assertTrue("réglages gardés", shown("Lieu"))
            scenario.away(16)
            assertTrue("réglages fermés", !shown("Lieu"))
            assertTrue("accueil en haut de page", shown("Niort"))
            // « Qibla » n'est que sur Aujourd'hui.
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Qibla"))
        }
    }

    @Test
    fun `saisie des horaires de la mosquee - gardee meme apres une heure`() {
        open().use { scenario ->
            tap("Réglages")
            tap("Ajustements")
            tap("Caler sur ma mosquée")
            assertTrue(shown("Recopiez les horaires"))
            scenario.away(60)
            assertTrue(shown("Recopiez les horaires"))
        }
    }
}
