package tech.bagaly.seli.onboarding

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.onboarding.RemindersScreen
import tech.bagaly.seli.ui.theme.SeliTheme

/**
 * La montre s'endort sur « Autoriser les notifications ? » (Pixel Watch 3, 16/12) : Android répond « non accordé » sans
 * que l'utilisateur ait choisi. L'accueil reste sur les rappels au lieu de les couper sans le dire.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class NotificationAnswerTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var next = 0
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, false as O)
            }
        }
    }

    private fun show(refused: Boolean) {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS, refused)
        val vm = OnboardingViewModel(app)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { SeliTheme { RemindersScreen(vm, SeliSettings()) { next++ } } }
        }
    }

    private fun cont() {
        compose.onNodeWithText("Continuer").performClick()
        compose.waitForIdle()
    }

    @Test
    fun `sans reponse - on reste, et la deuxieme fois on avance`() {
        show(refused = false)
        cont()
        assertEquals(0, next)
        cont()
        assertEquals("jamais bloqué, même après un refus définitif", 1, next)
    }

    @Test
    fun `vrai refus - respecte tout de suite`() {
        show(refused = true)
        cont()
        assertEquals(1, next)
    }
}
