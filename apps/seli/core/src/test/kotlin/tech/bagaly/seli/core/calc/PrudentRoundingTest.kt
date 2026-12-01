package tech.bagaly.seli.core.calc

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals

/**
 * Arrondis prudents (décision de Daouda du 01/12, Q11) : Maghrib (iftar) à la minute supérieure, Fajr (imsak) à la
 * minute inférieure, les autres à la minute la plus proche ; toutes les heures tombent sur une minute pleine.
 * Que le Maghrib ne soit jamais avant la référence ni le Fajr après : `NiortMawaqitTest`, `HabousCasablancaTest`.
 */
class PrudentRoundingTest {

    @Test
    fun `minute superieure, inferieure`() {
        val t = Instant.parse("2027-02-08T17:05:01Z")
        assertEquals(Instant.parse("2027-02-08T17:06:00Z"), PrayerCalculator.ceilToMinute(t))
        assertEquals(Instant.parse("2027-02-08T17:05:00Z"), PrayerCalculator.floorToMinute(t))
        val exact = Instant.parse("2027-02-08T17:05:00Z")
        assertEquals(exact, PrayerCalculator.ceilToMinute(exact))
        assertEquals(exact, PrayerCalculator.floorToMinute(exact))
    }

    @Test
    fun `toute l'annee - minutes pleines, Icha d'Umm al-Qura a 90 min du Maghrib affiche`() {
        val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
        val bamako = Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako"), "Bamako", "ML")
        for (place in listOf(paris, bamako)) for (method in listOf(Method.MF12, Method.MWL, Method.UMM_AL_QURA)) {
            var d = LocalDate.of(2027, 1, 1)
            while (d.year == 2027) {
                val day = PrayerCalculator.compute(d, place, CalcSettings(method = method))!!
                day.times.values.forEach { assertEquals(0, it.instant.epochSecond % 60, "$d $method : minute pleine") }
                // Umm al-Qura : Icha = Maghrib affiché + 90 min exactement.
                if (method == Method.UMM_AL_QURA) {
                    assertEquals(Duration.ofMinutes(90), Duration.between(day[PrayerKind.MAGHRIB].instant, day[PrayerKind.ISHA].instant), "$d")
                }
                d = d.plusDays(1)
            }
        }
    }
}
