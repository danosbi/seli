package tech.bagaly.seli.onboarding

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.onboarding.RemindersScreen
import tech.bagaly.seli.ui.theme.SeliTheme

/**
 * Demande de Daouda (09/12) : « Vibration forte » proposée dès l'accueil, sur l'étape des rappels, juste sous
 * l'interrupteur ; un réglage qu'on ne va pas chercher ensuite.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class StrongVibrationStepTest {

    @get:Rule
    val compose = createComposeRule()

    private fun open(remindersEnabled: Boolean) {
        val vm = OnboardingViewModel(RuntimeEnvironment.getApplication())
        compose.setContent { SeliTheme { RemindersScreen(vm, SeliSettings(remindersEnabled = remindersEnabled), onNext = {}) } }
        compose.waitForIdle()
    }

    private fun top(text: String) = compose.onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun `rappels actifs - vibration forte sous l'interrupteur, avant Continuer`() {
        open(remindersEnabled = true)
        val switch = top("Vibrer à l'heure")
        val strong = top("Vibration forte")
        val next = top("Continuer")
        assertTrue("sous l'interrupteur ($switch < $strong)", switch < strong)
        assertTrue("avant Continuer ($strong < $next)", strong < next)
    }

    @Test
    fun `rappels coupes - pas de vibration forte`() {
        open(remindersEnabled = false)
        assertTrue(compose.onAllNodesWithText("Vibration forte").fetchSemanticsNodes().isEmpty())
    }
}
