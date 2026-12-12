package tech.bagaly.seli.ui

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.mosque.MosqueFitResult
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.mosque.MosqueResultScreen
import tech.bagaly.seli.ui.mosque.MosqueScreen
import tech.bagaly.seli.ui.mosque.MosqueViewModel
import tech.bagaly.seli.ui.theme.SeliTheme
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** « Caler sur ma mosquée » (12/12) : saisie pré-remplie, calcul hors du fil de l'interface, résultat et doutes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class MosqueFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val settings = SeliSettings(onboardingDone = true, place = niort, calc = CalcSettings(method = Method.MWL))
    private val day = LocalDate.of(2027, 1, 15)

    /** Les heures d'une « mosquée » qui suit France 12° avec des décalages, saisies dans le parcours. */
    private fun MosqueViewModel.enterMosque(adjust: Map<PrayerKind, Int>) {
        start(settings, day)
        val mosque = PrayerCalculator.compute(day, niort, CalcSettings(method = Method.MF12, adjustments = adjust))!!
        PrayerKind.entries.forEach { k -> set(0, k, mosque[k].instant.atZone(niort.zoneId).toLocalTime().truncatedTo(ChronoUnit.MINUTES)) }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(10_000) { shows(text) }

    @Test
    fun `saisie pre-remplie avec les six heures de Seli`() {
        val vm = MosqueViewModel()
        vm.start(settings, day)
        compose.setContent { SeliTheme { MosqueScreen(vm, settings, onTime = { _, _ -> }, onFind = {}) } }
        compose.waitForIdle()
        assertEquals(1, vm.days.size)
        assertEquals(PrayerKind.entries.toSet(), vm.days.single().times.keys)
        val seli = PrayerCalculator.compute(day, niort, settings.calc)!!
        assertEquals(seli[PrayerKind.FAJR].instant.atZone(niort.zoneId).toLocalTime().truncatedTo(ChronoUnit.MINUTES), vm.days.single().times[PrayerKind.FAJR])
        assertTrue(shows("Chourouq"))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Trouver le calcul"))
    }

    @Test
    fun `resultat - France 12 retrouvee, Dhohr ajuste, appliquer`() {
        val vm = MosqueViewModel()
        vm.enterMosque(mapOf(PrayerKind.DHUHR to 4))
        var applied: MosqueFitResult? = null
        compose.setContent { SeliTheme { MosqueResultScreen(vm, settings, onApply = { applied = it }, onAddDay = {}) } }
        waitFor("Musulmans de France")
        assertTrue(shows("Dhohr +4"))
        assertTrue("deuxième jour proposé", shows("Ajouter le"))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Appliquer"))
        compose.onNodeWithText("Appliquer").performClick()
        assertEquals(Method.MF12, applied!!.settings.method)
        assertEquals(4, applied!!.settings.adjustments[PrayerKind.DHUHR])
    }

    @Test
    fun `Maghrib tres en retard - doute sur l'iqama`() {
        val vm = MosqueViewModel()
        vm.enterMosque(mapOf(PrayerKind.MAGHRIB to 25))
        compose.setContent { SeliTheme { MosqueResultScreen(vm, settings, onApply = {}, onAddDay = {}) } }
        waitFor("iqama")
    }

    @Test
    fun `deuxieme jour a l'autre saison, puis plus de proposition`() {
        val vm = MosqueViewModel()
        vm.start(settings, day)
        vm.addSecondDay(settings)
        assertEquals(listOf(day, LocalDate.of(2027, 6, 21)), vm.days.map { it.date })
        vm.addSecondDay(settings)
        assertEquals(2, vm.days.size)
        compose.setContent { SeliTheme { MosqueResultScreen(vm, settings, onApply = {}, onAddDay = {}) } }
        waitFor("Appliquer")
        assertTrue(!shows("Ajouter le"))
    }
}
