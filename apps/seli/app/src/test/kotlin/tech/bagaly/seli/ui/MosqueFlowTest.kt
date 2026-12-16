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
        compose.setContent { SeliTheme { MosqueScreen(vm, settings, onDate = {}, onTime = { _, _ -> }, onFind = {}) } }
        compose.waitForIdle()
        assertEquals(1, vm.days.size)
        assertEquals(PrayerKind.entries.toSet(), vm.days.single().times.keys)
        val seli = PrayerCalculator.compute(day, niort, settings.calc)!!
        assertEquals(seli[PrayerKind.FAJR].instant.atZone(niort.zoneId).toLocalTime().truncatedTo(ChronoUnit.MINUTES), vm.days.single().times[PrayerKind.FAJR])
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Chourouq"))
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
        assertTrue(shows("Rappel le 21 juin"))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Ajouter le 21 juin", substring = true))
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
    fun `deuxieme date - ajoutee une fois, puis plus de proposition`() {
        val vm = MosqueViewModel()
        val december = LocalDate.of(2026, 12, 16)
        vm.start(settings, december)
        vm.addSecondDay(settings, LocalDate.of(2027, 6, 21))
        assertEquals(listOf(december, LocalDate.of(2027, 6, 21)), vm.days.map { it.date })
        vm.addSecondDay(settings, LocalDate.of(2026, 6, 21))
        assertEquals(2, vm.days.size)
        compose.setContent { SeliTheme { MosqueResultScreen(vm, settings, onApply = {}, onAddDay = {}) } }
        waitFor("Appliquer")
        assertTrue(!shows("Ajouter le"))
        assertTrue(!shows("Rappel le"))
    }

    @Test
    fun `deuxieme date - l'annee passee ou la prochaine, au choix`() {
        val vm = MosqueViewModel()
        val today = LocalDate.now(niort.zoneId)
        vm.start(settings, today)
        val (past, next) = tech.bagaly.seli.core.mosque.MosquePlan.usefulDates(today, today)
        val picked = mutableListOf<LocalDate>()
        compose.setContent { SeliTheme { MosqueResultScreen(vm, settings, onApply = {}, onAddDay = { picked += it }) } }
        waitFor("Appliquer")
        for (date in listOf(past, next)) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Ajouter le", substring = true) and hasText(date.year.toString(), substring = true))
            compose.onNode(hasText("Ajouter le", substring = true) and hasText(date.year.toString(), substring = true)).performClick()
        }
        assertEquals(listOf(past, next), picked)
    }

    @Test
    fun `la question de la date - aujourd'hui par defaut, une autre date au choix`() {
        val vm = MosqueViewModel()
        val today = LocalDate.now(niort.zoneId)
        vm.start(settings, today)
        var asked = -1
        compose.setContent { SeliTheme { MosqueScreen(vm, settings, onDate = { asked = it }, onTime = { _, _ -> }, onFind = {}) } }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Aujourd'hui"))
        assertTrue(shows("Pour quelle date avez-vous les horaires"))
        compose.onNodeWithText("Aujourd'hui", substring = true).performClick()
        assertEquals(0, asked)
    }

    @Test
    fun `date corrigee apres coup - l'heure recopiee reste, les autres suivent la date`() {
        val vm = MosqueViewModel()
        vm.start(settings, day)
        vm.set(0, PrayerKind.FAJR, java.time.LocalTime.of(7, 1))
        val before = vm.days.single().times
        vm.setDate(settings, 0, day.plusDays(40))
        assertEquals(java.time.LocalTime.of(7, 1), vm.days.single().times[PrayerKind.FAJR])
        assertTrue(before[PrayerKind.MAGHRIB] != vm.days.single().times[PrayerKind.MAGHRIB])
        // Une date passée reste possible.
        vm.setDate(settings, 0, day.minusYears(1))
        assertEquals(day.minusYears(1), vm.days.single().date)
    }

    @Test
    fun `en juin - la journee gardee de decembre complete le calcul, et on peut l'ecarter`() {
        val december = LocalDate.of(2026, 12, 16)
        val first = MosqueViewModel().apply { start(settings, december) }.days.single()
        val s = settings.copy(mosqueKept = tech.bagaly.seli.core.mosque.MosqueEntry(first, niort))
        val vm = MosqueViewModel()
        vm.start(s, LocalDate.of(2027, 6, 21))
        assertEquals(listOf(LocalDate.of(2027, 6, 21), december), vm.inputs(s).map { it.date })
        compose.setContent { SeliTheme { MosqueScreen(vm, s, onDate = {}, onTime = { _, _ -> }, onFind = {}) } }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Avec le 16 décembre"))
        compose.onNodeWithText("Avec le 16 décembre", substring = true).performClick()
        assertEquals(1, vm.inputs(s).size)
    }
}
