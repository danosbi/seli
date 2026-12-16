package tech.bagaly.seli.phone

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.phone.PhoneViewModel.Setup
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchState
import tech.bagaly.seli.phone.ui.SetupScreen
import tech.bagaly.seli.phone.ui.theme.PhoneTheme
import java.time.ZoneId

/** « Configurer Seli pour votre montre » (accueil de la montre fait sur le téléphone, 16/12). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w400dp-h1200dp")
class SetupScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private var settings by mutableStateOf(SeliSettings())
    private var setup by mutableStateOf(Setup.RUNNING)
    private var finished = 0
    private var left = 0

    private fun show(status: LinkStatus = LinkStatus.CONNECTED) = compose.setContent {
        PhoneTheme {
            SetupScreen(setup, status, WatchState(settings, 100_041), false, { settings = it(settings) }, { finished++ }, { left++ }, {}) { Text("import du calendrier") }
        }
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `la ville d'abord, puis la methode, puis Terminer`() {
        show()
        assertTrue(shown("Configurer Seli pour votre montre"))
        compose.onNodeWithText("Méthode").assertIsNotEnabled()
        compose.onNodeWithText("Terminer").assertIsNotEnabled()
        settings = settings.copy(place = niort)
        compose.onNodeWithText("Terminer").assertIsNotEnabled()
        // La méthode par défaut n'est pas une réponse : « À choisir » tant qu'on n'a pas touché un choix.
        assertTrue(shown("À choisir"))
        compose.onNodeWithText("Méthode").assertIsEnabled().performClick()
        compose.onNodeWithText("Musulmans de France", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Valider").performClick()
        compose.waitForIdle()
        assertEquals(Method.MF12, settings.calc.method)
        assertTrue(settings.methodConfirmed)
        assertFalse(shown("À choisir"))
        compose.onNodeWithText("Terminer").assertIsEnabled().performClick()
        assertEquals(1, finished)
    }

    @Test
    fun `calendrier de la mosquee - facultatif, ouvert dans la page, avec un retour`() {
        settings = settings.copy(place = niort)
        show()
        compose.onNodeWithText("Importer le calendrier de ma mosquée").performScrollTo().performClick()
        assertTrue(shown("import du calendrier"))
        assertFalse(shown("Terminer"))
        compose.onNodeWithText("Revenir à la configuration").performClick()
        assertTrue(shown("Terminer"))
    }

    @Test
    fun `montre hors de portee - dit, rien a toucher`() {
        settings = settings.copy(place = niort, methodConfirmed = true)
        show(LinkStatus.NO_WATCH)
        compose.onNodeWithText("Ville").assertIsNotEnabled()
        compose.onNodeWithText("Terminer").assertIsNotEnabled()
        compose.onNodeWithText("Continuer sur la montre").performScrollTo().performClick()
        assertEquals(1, left)
    }

    @Test
    fun `termine - C'est pret, regardez votre montre`() {
        setup = Setup.DONE
        show()
        assertTrue(shown("C'est prêt"))
        assertTrue(shown("Regardez votre montre."))
        compose.onNodeWithText("Ouvrir Seli").performClick()
        assertEquals(1, left)
    }
}
