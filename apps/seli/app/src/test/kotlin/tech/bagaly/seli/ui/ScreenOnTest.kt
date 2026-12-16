package tech.bagaly.seli.ui

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.ui.theme.SeliTheme

/** Écran gardé allumé ([KeepScreenOn]), y compris après un message de Wear Compose (Pixel Watch 3, 16/12). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w227dp-h227dp-round")
class ScreenOnTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var awake by mutableStateOf<Awake?>(Awake.LONG)
    private lateinit var saved: SavedConfirmation
    private var done = 0

    private fun show() = compose.setContent {
        KeepScreenOn(compose.activity, awake)
        SeliTheme { saved = rememberSavedConfirmation { done++ } }
    }

    private fun kept(): Boolean {
        compose.waitForIdle()
        val window = compose.activity.window
        return window.decorView.keepScreenOn || window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
    }

    @Test
    fun `le message Enregistre ne rend pas la montre a la veille`() {
        show()
        assertTrue(kept())
        compose.runOnIdle { saved.show() }
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        assertTrue("le message s'est bien fermé", done == 1)
        assertTrue("écran toujours gardé allumé", kept())
    }

    @Test
    fun `veille normale sur un ecran de coup d'oeil, et apres la limite sans toucher`() {
        show()
        compose.runOnIdle { awake = null }
        assertFalse(kept())
        compose.runOnIdle { awake = Awake.SHORT }
        assertTrue(kept())
        compose.mainClock.advanceTimeBy(Awake.SHORT.idleMs + 1_000)
        assertFalse(kept())
    }
}
