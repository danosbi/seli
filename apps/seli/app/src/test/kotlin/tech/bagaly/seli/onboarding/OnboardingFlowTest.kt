package tech.bagaly.seli.onboarding

import android.view.WindowManager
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.Awake
import tech.bagaly.seli.ui.onboarding.OnboardingProgress
import tech.bagaly.seli.ui.onboarding.OnboardingStep
import java.time.ZoneId

/** L'accueil dans l'appli entière (demande du 16/12) : écran allumé, reprise, suite donnée par le téléphone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class OnboardingFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")

    private fun open(settings: SeliSettings, step: OnboardingStep? = null): ActivityScenario<MainActivity> {
        runBlocking { app.seli.settings.update { settings } }
        OnboardingProgress.clear(app)
        step?.let { OnboardingProgress.save(app, it) }
        return ActivityScenario.launch(MainActivity::class.java).also { compose.waitForIdle() }
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) {
        var waited = 0
        while (!shown(text) && waited++ < 100) { Thread.sleep(50); compose.waitForIdle() }
        assertTrue(text, shown(text))
    }

    private fun ActivityScenario<MainActivity>.screenKeptOn(): Boolean {
        var on = false
        onActivity { on = it.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0 }
        return on
    }

    @Test
    fun `ecran allume pendant l'accueil, rendu apres dix minutes sans toucher, repris au toucher suivant`() {
        open(SeliSettings()).use { scenario ->
            assertTrue(scenario.screenKeptOn())
            compose.mainClock.advanceTimeBy(60_000)
            compose.waitForIdle()
            assertTrue("une minute sans toucher", scenario.screenKeptOn())
            compose.mainClock.advanceTimeBy(Awake.LONG.idleMs)
            compose.waitForIdle()
            assertFalse("montre oubliée", scenario.screenKeptOn())
            scenario.onActivity { it.onUserInteraction() }
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
            assertTrue(scenario.screenKeptOn())
        }
    }

    @Test
    fun `ecran normal une fois l'accueil termine, ou l'appli quittee`() {
        open(SeliSettings()).use { scenario ->
            scenario.moveToState(Lifecycle.State.STARTED)
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
            assertFalse("appli quittée", scenario.screenKeptOn())
        }
        open(SeliSettings(onboardingDone = true, methodConfirmed = true, place = niort)).use { assertFalse(it.screenKeptOn()) }
    }

    @Test
    fun `reprise a la methode apres un arret de l'appli`() {
        open(SeliSettings(place = niort), OnboardingStep.METHOD).use {
            waitFor(app.getString(tech.bagaly.seli.R.string.onb_method_title))
            assertEquals(OnboardingStep.METHOD, OnboardingProgress.step(app))
        }
    }

    @Test
    fun `l'etape affichee est enregistree`() {
        open(SeliSettings()).use {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Choisir une ville"))
            compose.onNodeWithText("Choisir une ville").performClick()
            compose.waitForIdle()
            assertEquals(OnboardingStep.CITY, OnboardingProgress.step(app))
        }
    }

    @Test
    fun `telephone termine - la montre passe toute seule aux rappels`() {
        open(SeliSettings(), OnboardingStep.PHONE).use {
            waitFor("Continuez sur votre téléphone")
            // Les réglages arrivent : l'attente montre la ville, sans quitter l'écran.
            runBlocking { app.seli.settings.update { it.copy(place = niort, methodConfirmed = true) } }
            waitFor("Niort")
            assertTrue(shown("Continuez sur votre téléphone"))
            OnboardingProgress.setPhoneDone(app, true)
            waitFor(app.getString(tech.bagaly.seli.R.string.onb_reminders_title))
            assertEquals(OnboardingStep.REMINDERS, OnboardingProgress.step(app))
        }
    }

    @Test
    fun `veille normale sur Aujourd'hui et Reglages, ecran allume sur la Qibla, rendu en la quittant`() {
        open(SeliSettings(onboardingDone = true, methodConfirmed = true, place = niort)).use { scenario ->
            fun go(text: String) {
                compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
                compose.onNodeWithText(text).performClick()
                compose.mainClock.advanceTimeBy(1_000)
                compose.waitForIdle()
            }
            go("Réglages")
            assertFalse("liste des réglages", scenario.screenKeptOn())
            go("Méthode")
            assertTrue("choix d'une méthode", scenario.screenKeptOn())
            compose.mainClock.advanceTimeBy(Awake.SHORT.idleMs + 1_000)
            compose.waitForIdle()
            assertFalse("deux minutes sans toucher", scenario.screenKeptOn())
        }
        open(SeliSettings(onboardingDone = true, methodConfirmed = true, place = niort)).use { scenario ->
            assertFalse("Aujourd'hui", scenario.screenKeptOn())
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Qibla"))
            compose.onNodeWithText("Qibla").performClick()
            compose.mainClock.advanceTimeBy(60_000)
            compose.waitForIdle()
            assertTrue("Qibla", scenario.screenKeptOn())
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            assertFalse("Qibla quittée", scenario.screenKeptOn())
        }
    }
}
