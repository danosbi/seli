package tech.bagaly.seli.phone

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchState
import tech.bagaly.seli.phone.ui.HomeScreen
import tech.bagaly.seli.phone.ui.MosqueScreen
import tech.bagaly.seli.phone.ui.SettingsScreen
import tech.bagaly.seli.phone.ui.theme.PhoneTheme
import java.time.ZoneId

/** Écrans de l'appli compagnon : accueil, réglages (en ligne et hors de portée), calage sur une journée. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class PhoneScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val settings = SeliSettings(onboardingDone = true, place = niort, calc = CalcSettings(method = Method.MF12))

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `accueil - montre reliee, prochaine priere, six horaires`() {
        compose.setContent { PhoneTheme { HomeScreen(LinkStatus.CONNECTED, WatchState(settings, 101001), onMosque = {}, onInstall = {}) } }
        assertTrue(shows("Montre reliée"))
        // Carte lue d'un bloc par TalkBack : « Prochaine prière : Asr à 14:51, dans 1 h 58 ».
        assertTrue(compose.onAllNodesWithContentDescription("Prochaine prière", substring = true).fetchSemanticsNodes().isNotEmpty())
        listOf("Fajr", "Chourouq", "Asr", "Maghrib", "Icha").forEach { assertTrue(it, shows(it)) }
        assertTrue(shows("Caler sur ma mosquée"))
    }

    @Test
    fun `accueil - Seli absente de la montre - bouton d'installation`() {
        compose.setContent { PhoneTheme { HomeScreen(LinkStatus.NOT_INSTALLED, null, onMosque = {}, onInstall = {}) } }
        assertTrue(shows("Seli n'est pas sur la montre"))
        assertTrue(shows("Installer sur la montre"))
    }

    @Test
    fun `reglages - un interrupteur part vers la montre`() {
        var sent: SeliSettings? = null
        compose.setContent { PhoneTheme { SettingsScreen(settings, canSend = true, confirm = { error("un interrupteur se voit tout seul") }) { t -> sent = t(settings) } } }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Vibration forte"))
        compose.onNodeWithText("Vibration forte").performClick()
        assertEquals(true, sent?.strongVibration)
        assertTrue(shows("Musulmans de France"))
    }

    @Test
    fun `reglages - toucher un choix coche, Valider enregistre, Annuler ne change rien`() {
        var saved: SeliSettings? = null
        compose.setContent { PhoneTheme { SettingsScreen(settings, canSend = true, confirm = { t -> saved = t(settings) }) { error("passe par « Valider »") } } }
        compose.onNodeWithText("Méthode").performClick()
        compose.onNodeWithText("Ligue islamique mondiale", substring = true).performScrollTo().performClick()
        assertNull(saved)
        compose.onNodeWithText("Annuler").performClick()
        assertNull(saved)
        compose.onNodeWithText("Méthode").performClick()
        compose.onNodeWithText("Ligue islamique mondiale", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Valider").performClick()
        assertEquals(Method.MWL, saved?.calc?.method)
        compose.onNodeWithText("Valider").assertDoesNotExist()
    }

    @Test
    fun `reglages - montre hors de portee - lecture seule`() {
        compose.setContent { PhoneTheme { SettingsScreen(settings, canSend = false, confirm = { error("rien ne doit partir") }) { error("rien ne doit partir") } } }
        assertTrue(shows("lecture seule"))
        compose.onNodeWithText("Méthode").assertIsNotEnabled()
    }

    @Test
    fun `une journee - horaires de Seli retrouves, envoi du calcul`() {
        var sent: SeliSettings? = null
        compose.setContent { PhoneTheme { MosqueScreen(settings, canSend = true, sending = false, apply = { t, done -> sent = t(settings); done() }) {} } }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Trouver le calcul"))
        compose.onNodeWithText("Trouver le calcul").performClick()
        compose.waitUntil(15_000) { shows("Mêmes horaires que votre mosquée") }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Envoyer à la montre"))
        compose.onNodeWithText("Envoyer à la montre").performClick()
        assertEquals(Method.MF12, sent?.calc?.method)
        assertTrue(sent!!.methodConfirmed)
        compose.waitUntil(5_000) { shows("Envoyé à la montre") }
    }
}
