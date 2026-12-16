package tech.bagaly.seli.onboarding

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.PhoneAppRule
import tech.bagaly.seli.ui.PhoneApp.Opened
import tech.bagaly.seli.ui.PhoneAppScreen
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.onboarding.PhoneSetupScreen
import tech.bagaly.seli.ui.onboarding.WelcomeScreen
import tech.bagaly.seli.ui.theme.SeliTheme

/** Accueil avec le téléphone (demande du 16/12) : ouverture, attente, appli pas encore installée, pas de réponse. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w227dp-h900dp")
class PhoneSetupTest {

    @get:Rule
    val compose = createComposeRule()

    private val installed = MutableSharedFlow<Boolean>(replay = 1)
    private var opened = 0
    private var onWatch = 0

    private fun show(openNow: Boolean, result: () -> Opened) {
        compose.setContent {
            SeliTheme {
                PhoneSetupScreen(SeliSettings(), openNow, { onWatch++ }, { opened++; result() }, { installed })
            }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(6_000)
        compose.waitForIdle()
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).performClick()
        settle()
    }

    @Test
    fun `appli installee - page ouverte une fois, attente, plus de bouton Ouvrir sur le telephone`() {
        installed.tryEmit(true)
        show(openNow = true) { Opened.SETUP }
        assertEquals(1, opened)
        assertTrue(shown("Continuez sur votre téléphone"))
        assertTrue(shown("La montre passera toute seule à la suite."))
        assertFalse(shown("Ouvrir sur le téléphone"))
        tap("Renvoyer sur le téléphone")
        assertEquals(2, opened)
        tap("Configurer sur la montre")
        assertEquals(1, onWatch)
    }

    @Test
    fun `appli absente - fiche Play, puis la configuration s'ouvre une fois l'appli installee`() {
        var result = Opened.PLAY
        installed.tryEmit(false)
        show(openNow = true) { result }
        assertTrue(shown("Installez Seli sur le téléphone"))
        assertEquals(1, opened)
        result = Opened.SETUP
        installed.tryEmit(true)
        settle()
        assertEquals(2, opened)
        assertTrue(shown("La montre passera toute seule à la suite."))
    }

    @Test
    fun `telephone injoignable - dit, avec de quoi renvoyer ou continuer sur la montre`() {
        installed.tryEmit(true)
        show(openNow = true) { Opened.FAILED }
        assertTrue(shown("Le téléphone n'a pas répondu."))
        assertTrue(shown("Renvoyer sur le téléphone"))
        assertTrue(shown("Configurer sur la montre"))
    }

    @Test
    fun `accueil repris - le telephone n'est pas rouvert sans qu'on l'ait demande`() {
        installed.tryEmit(true)
        show(openNow = false) { Opened.SETUP }
        assertEquals(0, opened)
        assertTrue(shown("Continuez sur votre téléphone"))
    }

    @Test
    fun `bienvenue - Configurer sur le telephone seulement avec un telephone Android relie`() {
        var phone = 0
        val vm = OnboardingViewModel(RuntimeEnvironment.getApplication())
        compose.setContent { SeliTheme { WelcomeScreen(vm, {}, {}, { phone++ }, PhoneAppRule.Display.PROPOSE) } }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Configurer sur le téléphone"))
        compose.onNodeWithText("Configurer sur le téléphone").performClick()
        assertEquals(1, phone)
    }

    @Test
    fun `bienvenue - sans telephone Android, rien de plus`() {
        val vm = OnboardingViewModel(RuntimeEnvironment.getApplication())
        compose.setContent { SeliTheme { WelcomeScreen(vm, {}, {}, {}, PhoneAppRule.Display.NOTHING) } }
        assertFalse(shown("Configurer sur le téléphone"))
    }

    @Test
    fun `appli du telephone proposee - attente apres l'ouverture, fermee une fois installee`() {
        var closed = 0
        installed.tryEmit(false)
        compose.setContent { SeliTheme { PhoneAppScreen(PhoneAppRule.Place.SETTINGS, { closed++ }, { true }, { installed }) } }
        tap("Ouvrir sur le téléphone")
        assertTrue(shown("Continuez sur votre téléphone"))
        assertFalse(shown("Ouvrir sur le téléphone"))
        assertEquals(0, closed)
        installed.tryEmit(true)
        settle()
        assertEquals(1, closed)
    }
}
