package tech.bagaly.seli.core.mosque

import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Calage sur un calendrier importé (décision de Daouda du 14/12/2026). Référence réelle : le calendrier 2026 de la
 * mosquée ACMDS de Niort publié sur Mawaqit (`reference/niort-mawaqit-acmds.json`, voir `NiortMawaqitTest`).
 */
class TimetableFitTest {

    private val order = listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)

    private fun niort(): Pair<Place, Map<LocalDate, Map<PrayerKind, LocalTime>>> {
        val r = References.read("niort-mawaqit-acmds.json")
        val place = Place(r["latitude"]!!.jsonPrimitive.double, r["longitude"]!!.jsonPrimitive.double, ZoneId.of("Europe/Paris"), "Niort", "FR")
        val days = mutableMapOf<LocalDate, Map<PrayerKind, LocalTime>>()
        r["calendar"]!!.jsonArray.forEachIndexed { m, month ->
            month.jsonObject.forEach { (d, times) ->
                if (m == 1 && d == "29") return@forEach
                days[LocalDate.of(2026, m + 1, d.toInt())] = times.jsonArray.mapIndexed { k, t -> order[k] to LocalTime.parse(t.jsonPrimitive.content) }.toMap()
            }
        }
        return place to days
    }

    /** Part des heures de [calendar] à [tolerance] minutes près avec [settings]. */
    private fun share(place: Place, calendar: Map<LocalDate, Map<PrayerKind, LocalTime>>, settings: CalcSettings, tolerance: Int): Double {
        var ok = 0
        var all = 0
        for ((date, times) in calendar) {
            val day = PrayerCalculator.compute(date, place, settings) ?: continue
            for ((kind, expected) in times) {
                all++
                if (abs(day[kind].instant.atZone(place.zoneId).toLocalTime().toSecondOfDay() / 60 - expected.toSecondOfDay() / 60) <= tolerance) ok++
            }
        }
        return ok.toDouble() / all
    }

    private fun isRamadan(d: LocalDate) = (-1..1).any { HijriCalendar.of(d.plusDays(it.toLong()))?.month == HijriDate.RAMADAN }

    @Test
    fun `Niort - janvier seul cale toute l'annee, et demande juin`() {
        val (place, calendar) = niort()
        val january = calendar.filterKeys { it.month == Month.JANUARY }
        val plan = TimetableFit.plan(january)!!
        assertEquals(listOf(Month.JUNE), plan.missing)
        assertTrue(!plan.ramadanOnly)
        val fit = MosqueFit.fit(place, plan.days, CalcSettings(method = Method.MWL))!!
        // Comme avec un seul jour : France 12°, sans Icha à intervalle fixe (faux l'été).
        assertEquals(Method.MF12, fit.settings.method)
        assertNull(fit.settings.ishaAfterMaghrib)
        val s = share(place, calendar, fit.settings, 2)
        assertTrue(s >= 0.95, "à 2 min près sur l'année : $s")
    }

    @Test
    fun `Niort - l'annee entiere, jours repartis sur l'annee, rien a ajouter`() {
        val (place, calendar) = niort()
        val plan = TimetableFit.plan(calendar)!!
        assertTrue(plan.missing.isEmpty())
        assertTrue(plan.days.size <= TimetableFit.MAX_DAYS)
        assertEquals(12, plan.days.map { it.date.month }.toSet().size, "${plan.days.map { it.date }}")
        assertTrue(plan.days.none { isRamadan(it.date) }, "jours du Ramadan écartés")
        val fit = MosqueFit.fit(place, plan.days, CalcSettings(method = Method.MWL))!!
        assertTrue(share(place, calendar, fit.settings, 2) >= 0.97)
    }

    @Test
    fun `Icha retarde pendant le Ramadan - le calage ne le reprend pas pour l'annee`() {
        val (place, calendar) = niort()
        // La mosquée retarde l'Icha de 20 min pendant le Ramadan (tarawih).
        val shifted = calendar.mapValues { (d, t) -> if (isRamadan(d)) t + (PrayerKind.ISHA to t.getValue(PrayerKind.ISHA).plusMinutes(20)) else t }
        val plan = TimetableFit.plan(shifted)!!
        val fit = MosqueFit.fit(place, plan.days, CalcSettings(method = Method.MWL))!!
        val outside = calendar.filterKeys { !isRamadan(it) }
        assertTrue(share(place, outside, fit.settings, 2) >= 0.97)
    }

    @Test
    fun `calendrier du Ramadan seul - utilise, avec la mise en garde`() {
        val (place, calendar) = niort()
        val ramadan = calendar.filterKeys(::isRamadan)
        assertTrue(ramadan.size in 29..33, "${ramadan.size}")
        val plan = TimetableFit.plan(ramadan)!!
        assertTrue(plan.ramadanOnly)
        assertTrue(plan.days.isNotEmpty())
        // Février–mars 2026 : ni juin ni décembre.
        assertEquals(listOf(Month.JUNE, Month.DECEMBER), plan.missing)
        assertNotNull(MosqueFit.fit(place, plan.days, CalcSettings(method = Method.MWL)))
    }

    @Test
    fun `jours incomplets ecartes - sans jour complet, rien a caler`() {
        val (_, calendar) = niort()
        val noIsha = calendar.filterKeys { it.month == Month.JANUARY }.mapValues { (_, t) -> t - PrayerKind.ISHA }
        assertNull(TimetableFit.plan(noIsha))
        // Chourouq absent (beaucoup d'affiches) : le jour compte.
        val noSunrise = calendar.filterKeys { it.month == Month.JANUARY }.mapValues { (_, t) -> t - PrayerKind.SUNRISE }
        val plan = TimetableFit.plan(noSunrise)!!
        assertTrue(plan.days.size in 16..TimetableFit.MAX_DAYS, "${plan.days.size}")
    }
}
