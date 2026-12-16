package tech.bagaly.seli.phone

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.phone.ui.MosqueDayViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * « Une journée » suit le calcul de Seli tant que rien n'a été recopié (essai réel du 15/12 : après un calage envoyé
 * depuis le calendrier, la page gardait les anciens horaires sous « Pré-rempli avec les horaires de Seli »).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MosqueDayViewModelTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val day = LocalDate.of(2026, 12, 15)
    private val before = SeliSettings(place = niort)
    private val after = before.copy(calc = before.calc.copy(adjustments = before.calc.adjustments + (PrayerKind.DHUHR to 5)))

    private fun dhuhr(calc: CalcSettings): LocalTime =
        PrayerCalculator.compute(day, niort, calc)!![PrayerKind.DHUHR].instant.atZone(niort.zoneId).toLocalTime().truncatedTo(ChronoUnit.MINUTES)

    @Test
    fun `un calcul change refait le pre-remplissage`() {
        val vm = MosqueDayViewModel()
        vm.start(before, day)
        assertEquals(dhuhr(before.calc), vm.days.single().times[PrayerKind.DHUHR])
        vm.start(after, day)
        assertEquals(dhuhr(after.calc), vm.days.single().times[PrayerKind.DHUHR])
    }

    @Test
    fun `un horaire recopie n'est jamais efface`() {
        val vm = MosqueDayViewModel()
        vm.start(before, day)
        vm.set(0, PrayerKind.FAJR, LocalTime.of(7, 0))
        vm.start(after, day)
        assertEquals(LocalTime.of(7, 0), vm.days.single().times[PrayerKind.FAJR])
        assertEquals(dhuhr(before.calc), vm.days.single().times[PrayerKind.DHUHR])
    }

    @Test
    fun `en decembre - la deuxieme date est le 21 juin a venir, en juin le 21 decembre`() {
        val vm = MosqueDayViewModel()
        vm.start(before, day)
        vm.addSecondDay(before, day)
        assertEquals(listOf(day, LocalDate.of(2027, 6, 21)), vm.days.map { it.date })
        val june = LocalDate.of(2027, 6, 20)
        val other = MosqueDayViewModel()
        other.start(before, june)
        other.addSecondDay(before, june)
        assertEquals(LocalDate.of(2027, 12, 21), other.days.last().date)
    }

    @Test
    fun `date corrigee apres coup - l'heure recopiee reste`() {
        val vm = MosqueDayViewModel()
        vm.start(before, day)
        vm.set(0, PrayerKind.FAJR, LocalTime.of(7, 0))
        vm.setDate(before, 0, day.plusDays(30))
        assertEquals(day.plusDays(30), vm.days.single().date)
        assertEquals(LocalTime.of(7, 0), vm.days.single().times[PrayerKind.FAJR])
    }

    @Test
    fun `journee gardee au calage precedent - comptee, sauf si on l'ecarte`() {
        val vm = MosqueDayViewModel()
        vm.start(before, day)
        val kept = before.copy(mosqueKept = tech.bagaly.seli.core.mosque.MosqueEntry(vm.days.single(), niort))
        val june = LocalDate.of(2027, 6, 21)
        val next = MosqueDayViewModel()
        next.start(kept, june)
        assertEquals(listOf(june, day), next.inputs(kept).map { it.date })
        next.keep(false)
        assertEquals(listOf(june), next.inputs(kept).map { it.date })
    }
}
