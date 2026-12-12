package tech.bagaly.seli.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.ui.onboarding.LocationFoundScreen
import tech.bagaly.seli.ui.theme.SeliTheme
import java.time.ZoneId

/**
 * Demande de Daouda du 12/12 : à l'accueil, la position trouvée passait directement à la méthode, sans montrer la ville.
 * L'écran « Position trouvée » montre la ville et son pays, puis « Continuer » ou « Choisir une autre ville ».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocationFoundTest {

    @get:Rule
    val compose = createComposeRule()

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private var continued = 0
    private var other = 0

    private fun show(place: Place?) = compose.setContent {
        SeliTheme { LocationFoundScreen(place, onContinue = { continued++ }, onOtherCity = { other++ }) }
    }

    @Test
    @Config(qualifiers = "fr")
    fun `francais - ville, pays, puis Continuer`() {
        show(niort)
        compose.onNodeWithText("Position trouvée").assertIsDisplayed()
        compose.onNodeWithText("Niort").assertIsDisplayed()
        compose.onNodeWithText("France").assertIsDisplayed()
        compose.onNodeWithText("Continuer").performClick()
        compose.waitForIdle()
        assertEquals(1, continued)
        assertEquals(0, other)
    }

    @Test
    @Config(qualifiers = "fr")
    fun `francais - Choisir une autre ville`() {
        show(niort)
        compose.onNodeWithText("Choisir une autre ville").performClick()
        compose.waitForIdle()
        assertEquals(0, continued)
        assertEquals(1, other)
    }

    @Test
    @Config(qualifiers = "en")
    fun anglais() {
        show(niort.copy(name = "Bamako", countryCode = "ML", zoneId = ZoneId.of("Africa/Bamako")))
        compose.onNodeWithText("Location found").assertIsDisplayed()
        compose.onNodeWithText("Bamako").assertIsDisplayed()
        compose.onNodeWithText("Mali").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("Choose another city").assertIsDisplayed()
    }

    /**
     * Position en pleine mer (aucune ville proche) : on le dit, « Choisir une ville » d'abord, « Garder cette position »
     * ensuite (demande de Daouda du 12/12 au soir).
     */
    @Test
    @Config(qualifiers = "fr")
    fun `sans ville proche - on le dit et on propose de choisir`() {
        show(niort.copy(name = null, countryCode = null))
        compose.onNodeWithText("Position trouvée").assertIsDisplayed()
        compose.onNodeWithText("Aucune ville connue à proximité.").assertIsDisplayed()
        compose.onNodeWithText("Choisir une ville").performClick()
        compose.waitForIdle()
        assertEquals(1, other)
        compose.onNodeWithText("Garder cette position").performClick()
        compose.waitForIdle()
        assertEquals(1, continued)
    }
}
