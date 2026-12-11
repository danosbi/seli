package tech.bagaly.seli.onboarding

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.onboarding.RemindersScreen
import tech.bagaly.seli.ui.onboarding.WelcomeScreen
import tech.bagaly.seli.ui.theme.SeliTheme

/**
 * Revue du 11/12 : deux touchers rapprochés demandaient deux fois la permission ; Android répond « refusé » à la seconde,
 * et les rappels étaient coupés sans le dire. Une seule demande part.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class DoubleTapTest {

    @get:Rule
    val compose = createComposeRule()

    /** Compte les demandes, sans jamais répondre (fenêtre système encore ouverte). */
    private var asked = 0
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                asked++
            }
        }
    }

    private fun twice(button: String, screen: @Composable (OnboardingViewModel) -> Unit) {
        val vm = OnboardingViewModel(RuntimeEnvironment.getApplication())
        compose.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { SeliTheme { screen(vm) } } }
        repeat(2) { compose.onNodeWithText(button).performClick() }
        compose.waitForIdle()
        assertEquals(1, asked)
    }

    @Test
    fun `rappels - une seule demande`() = twice("Continuer") { RemindersScreen(it, SeliSettings(), onNext = {}) }

    @Test
    fun `position - une seule demande`() =
        twice("Utiliser ma position") { WelcomeScreen(it, onLocate = {}, onCity = {}) }
}
