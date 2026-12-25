package tech.bagaly.seli.phone

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.faces.OurFace
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.phone.ui.FacesScreen
import tech.bagaly.seli.phone.ui.HelpScreen
import tech.bagaly.seli.phone.ui.SettingsScreen
import tech.bagaly.seli.phone.ui.theme.PhoneTheme

/** La liste de nos cadrans sur le téléphone, et les deux endroits qui l'ouvrent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class PhoneFacesTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun `chaque cadran ouvre sa fiche dans le Play Store`() {
        compose.setContent { PhoneTheme { FacesScreen(onNoPlayStore = { error("Play Store présent") }, onClose = {}) } }
        val someFaces = mapOf("Seli Prière" to OurFace.SELI, "Galet" to OurFace.PEBBLE, "Grande date" to OurFace.BIG_DATE)
        for ((name, face) in someFaces) {
            compose.onNodeWithText(name).performScrollTo().performClick()
            val opened = shadowOf(app).nextStartedActivity
            assertEquals(face.playPage, opened.dataString)
            assertEquals(OurFace.PLAY_STORE, opened.`package`)
        }
    }

    @Test
    fun `telephone sans Play Store - l'ecran previent`() {
        shadowOf(app).checkActivities(true)
        var warned = false
        compose.setContent { PhoneTheme { FacesScreen(onNoPlayStore = { warned = true }, onClose = {}) } }
        compose.onNodeWithText("Aiguilles").performScrollTo().performClick()
        assertTrue(warned)
    }

    @Test
    fun `reglages - la ligne marche aussi sans montre a portee`() {
        var opened = false
        val settings = SeliSettings(onboardingDone = true, calc = CalcSettings())
        compose.setContent {
            PhoneTheme { SettingsScreen(settings, canSend = false, confirm = {}, openFaces = { opened = true }) {} }
        }
        compose.onNodeWithText("Voir nos cadrans").performScrollTo().performClick()
        assertTrue(opened)
    }

    @Test
    fun `aide - le bouton ouvre la liste des cadrans`() {
        var opened = false
        compose.setContent { PhoneTheme { HelpScreen(canInstall = true, openFaces = { opened = true }) {} } }
        compose.onNodeWithText("Voir nos cadrans").performScrollTo().performClick()
        assertTrue(opened)
    }
}
