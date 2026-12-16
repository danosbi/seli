package tech.bagaly.seli.jumuah

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.jumuah.JumuahState
import tech.bagaly.seli.core.jumuah.JumuahTime
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.onboarding.DoneScreen
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.settings.JumuahScreen
import tech.bagaly.seli.ui.settings.JumuahTimeScreen
import tech.bagaly.seli.ui.settings.SettingsPage
import tech.bagaly.seli.ui.settings.jumuahFirstTime
import tech.bagaly.seli.ui.settings.jumuahState
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.ui.today.TodayScreen
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Écrans de l'heure de la Joumou'a (décision du 11/12) : proposée, facultative, jamais bloquante. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class JumuahScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val niort = Place(46.3221, -0.4758, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val base = SeliSettings(onboardingDone = true, place = niort, calc = CalcSettings(method = Method.MF12))
    private val mosque = base.copy(jumuah = JumuahTime(LocalTime.of(13, 0), niort))
    private val summerFriday = Instant.parse("2027-07-09T09:00:00Z")
    private val winterFriday = Instant.parse("2027-01-08T09:00:00Z")
    private val one get() = Labels(RuntimeEnvironment.getApplication()).clock(LocalTime.of(13, 0))

    private fun inList(text: String): Boolean = try {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text, substring = true))
        true
    } catch (_: AssertionError) {
        false
    }

    @Test
    fun `accueil - proposee sur le dernier ecran, comme le Dhohr, et Termine reste la`() {
        var opened = false
        val vm = OnboardingViewModel(RuntimeEnvironment.getApplication())
        compose.setContent { SeliTheme { DoneScreen(vm, base, onJumuah = { opened = true }, onFinished = {}) } }
        assertTrue(inList("Comme le Dhohr"))
        compose.onNodeWithText("Joumou'a", substring = true).performClick()
        assertTrue(opened)
        assertTrue(inList("Terminé"))
    }

    @Test
    fun `reglage - comme le Dhohr coche par defaut, l'autre choix ouvre l'heure`() {
        var page: SettingsPage? = null
        compose.setContent { SeliTheme { JumuahScreen(base, {}) { page = it } } }
        compose.onNodeWithText("Comme le Dhohr").assertIsSelected()
        assertTrue(inList("Heure de votre mosquée"))
        compose.onNodeWithText("Heure de votre mosquée", substring = true).performClick()
        assertEquals(SettingsPage.JUMUAH_TIME, page)
    }

    @Test
    fun `reglage - revenir a l'heure du Dhohr`() {
        var s = mosque
        compose.setContent { SeliTheme { JumuahScreen(mosque, { s = it(s) }) {} } }
        assertTrue(inList(one))
        assertTrue(inList("Comme le Dhohr"))
        compose.onNodeWithText("Comme le Dhohr").performClick()
        assertEquals(null, s.jumuah)
    }

    @Test
    fun `autre ville ou heure impossible - dit dans le reglage`() {
        assertEquals(JumuahState.USED, jumuahState(mosque, summerFriday))
        val paris = mosque.copy(place = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR"))
        assertEquals(JumuahState.ELSEWHERE, jumuahState(paris, summerFriday))
        val four = base.copy(jumuah = JumuahTime(LocalTime.of(16, 0), niort))
        assertEquals(JumuahState.OUT_OF_RANGE, jumuahState(four, winterFriday))
        compose.setContent { SeliTheme { JumuahScreen(paris, {}) {} } }
        assertTrue(inList("Heure réglée pour une autre ville"))
    }

    @Test
    fun `heure proposee d'abord - le Dhohr au quart d'heure, puis celle deja reglee`() {
        assertEquals(LocalTime.of(14, 15), jumuahFirstTime(base, summerFriday))
        assertEquals(LocalTime.of(13, 15), jumuahFirstTime(base, winterFriday))
        assertEquals(LocalTime.of(13, 0), jumuahFirstTime(mosque, summerFriday))
    }

    @Test
    fun `Aujourd'hui, vendredi d'ete - l'heure du Dhohr reste visible sous la Joumou'a`() {
        compose.setContent { SeliTheme { TodayScreen(mosque, {}, {}, {}, clock = { summerFriday }) } }
        assertTrue(inList("Dhohr "))
    }

    @Test
    fun `resume du reglage`() {
        val labels = Labels(RuntimeEnvironment.getApplication())
        assertEquals("Comme le Dhohr", labels.jumuah(base))
        assertEquals("$one, rappel 30\u00A0min avant", labels.jumuah(mosque.copy(jumuahAdvance = 30)))
    }

    @Test
    fun `choix de l'heure - Confirmer enregistre l'heure et le lieu, le dit une seconde, puis revient`() {
        var s = mosque
        var done = false
        compose.setContent { SeliTheme { JumuahTimeScreen(base.copy(jumuah = mosque.jumuah), { s = it(base) }, { done = true }) } }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Confirm", substring = true, ignoreCase = true)).performClick()
        assertEquals(JumuahTime(LocalTime.of(13, 0), niort), s.jumuah)
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        assertTrue(done)
    }
}
