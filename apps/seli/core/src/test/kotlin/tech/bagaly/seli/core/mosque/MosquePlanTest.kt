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
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Dates de « Caler sur ma mosquée » (16/12) : jamais une date passée imposée, une seule suffit, la deuxième est à venir. */
class MosquePlanTest {

    private val order = listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)
    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val december = LocalDate.of(2026, 12, 16)
    private val june = LocalDate.of(2027, 6, 20)

    private fun day(date: LocalDate, calc: CalcSettings = CalcSettings(method = Method.MF12), place: Place = niort): MosqueDay {
        val d = PrayerCalculator.compute(date, place, calc)!!
        return MosqueDay(date, order.associateWith { d[it].instant.atZone(place.zoneId).toLocalTime().withSecond(0).withNano(0) })
    }

    private fun at(date: LocalDate, hour: Int): Instant = date.atTime(hour, 0).atZone(niort.zoneId).toInstant()

    @Test
    fun `en decembre - le 21 juin a venir, jamais celui qui est passe`() {
        assertEquals(LocalDate.of(2027, 6, 21), MosquePlan.nextUseful(december, today = december))
        assertEquals(LocalDate.of(2027, 6, 21), MosquePlan.nextUseful(LocalDate.of(2027, 1, 3), today = december))
    }

    @Test
    fun `au choix - la derniere passee ou la prochaine`() {
        assertEquals(listOf(LocalDate.of(2026, 6, 21), LocalDate.of(2027, 6, 21)), MosquePlan.usefulDates(december, december))
        assertEquals(listOf(LocalDate.of(2026, 12, 21), LocalDate.of(2027, 12, 21)), MosquePlan.usefulDates(june, june))
    }

    @Test
    fun `l'annee ne change rien - memes heures a une minute pres, meme calcul trouve`() {
        val bamako = Place(12.65, -8.0, ZoneId.of("Africa/Bamako"), "Bamako", "ML")
        for (place in listOf(niort, bamako)) for (calc in listOf(CalcSettings(method = Method.MF12), CalcSettings(method = Method.MWL))) {
            val (past, next) = MosquePlan.usefulDates(december, december).map { day(it, calc, place) }
            for (k in order) {
                val gap = abs(past.times.getValue(k).toSecondOfDay() - next.times.getValue(k).toSecondOfDay()) / 60
                assertTrue(gap <= 1, "${place.name} $k : $gap min")
            }
            val first = day(december, calc, place)
            val a = assertNotNull(MosqueFit.fit(place, listOf(first, past), CalcSettings())).settings
            val b = assertNotNull(MosqueFit.fit(place, listOf(first, next), CalcSettings())).settings
            assertEquals(b, a)
        }
    }

    @Test
    fun `en juin - le 21 decembre a venir`() {
        assertEquals(LocalDate.of(2027, 12, 21), MosquePlan.nextUseful(june, today = june))
    }

    @Test
    fun `debut, milieu ou fin juin - toujours le 21 decembre, passe ou a venir`() {
        for (d in listOf(1, 15, 30)) {
            val today = LocalDate.of(2027, 6, d)
            assertEquals(listOf(LocalDate.of(2026, 12, 21), LocalDate.of(2027, 12, 21)), MosquePlan.usefulDates(today, today))
        }
    }

    @Test
    fun `date saisie passee - la suivante reste a venir`() {
        // Un vieux calendrier de juin, recopié en décembre après le 21 : l'année d'après.
        assertEquals(LocalDate.of(2026, 12, 21), MosquePlan.nextUseful(LocalDate.of(2026, 6, 10), today = december))
        assertEquals(LocalDate.of(2027, 12, 21), MosquePlan.nextUseful(LocalDate.of(2026, 6, 10), today = LocalDate.of(2026, 12, 25)))
    }

    @Test
    fun `chaque jour de l'annee - la date proposee est a venir, dans l'annee, et d'une autre saison`() {
        for (i in 0L until 365L) {
            val today = LocalDate.of(2026, 12, 16).plusDays(i)
            val next = MosquePlan.nextUseful(today, today)
            assertTrue(next > today && next <= today.plusYears(1), "$today → $next")
            assertTrue(MosquePlan.seasonGap(today, next) >= MosquePlan.SEASONS_DAYS, "$today → $next")
        }
    }

    @Test
    fun `la meme date l'annee suivante est la meme saison`() {
        assertEquals(0, MosquePlan.seasonGap(december, december.plusYears(1)))
        assertTrue(MosquePlan.severalSeasons(listOf(day(december), day(june))))
        assertTrue(!MosquePlan.severalSeasons(listOf(day(december), day(december.plusYears(1)))))
    }

    private val base = SeliSettings(onboardingDone = true, place = niort, calc = CalcSettings(method = Method.MWL))

    private fun applied(days: List<MosqueDay>, remind: Boolean = true, today: LocalDate = december) =
        MosquePlan.applied(base, days, MosqueFit.fit(niort, days, base.calc)!!, remind, today)

    @Test
    fun `une seule date - calcul applique, journee gardee, rappel le 21 juin`() {
        val s = applied(listOf(day(december)))
        assertEquals(Method.MF12, s.calc.method)
        assertTrue(s.methodConfirmed)
        assertEquals(day(december), s.mosqueKept?.day)
        assertEquals(LocalDate.of(2027, 6, 21), s.mosqueRemindOn)
        assertEquals(at(LocalDate.of(2027, 6, 21), 10), MosquePlan.reminderAt(s, at(december, 12)))
    }

    @Test
    fun `rappel refuse - la journee reste gardee, aucun rappel`() {
        val s = applied(listOf(day(december)), remind = false)
        assertNotNull(s.mosqueKept)
        assertNull(MosquePlan.reminderAt(s, at(december, 12)))
        // Les réglages des rappels proposent encore la date.
        assertEquals(LocalDate.of(2027, 6, 21), MosquePlan.reminderDate(s, december))
    }

    @Test
    fun `en juin, la journee de decembre complete celle du jour - plus rien a completer ensuite`() {
        val s = applied(listOf(day(december)))
        val kept = MosquePlan.kept(s, june)
        assertEquals(day(december), kept)
        // Toujours en décembre (même l'année d'après) : rien à compléter avec elle.
        assertNull(MosquePlan.kept(s, december.plusYears(1)))
        val two = MosquePlan.applied(s, listOf(day(june), kept!!), MosqueFit.fit(niort, listOf(day(june), kept), s.calc)!!, true, june)
        assertNull(two.mosqueKept)
        assertNull(two.mosqueRemindOn)
        assertNull(MosquePlan.reminderDate(two, june))
    }

    @Test
    fun `autre ville, rappels coupes ou rappel trop vieux - rien`() {
        val s = applied(listOf(day(december)))
        val bamako = Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako"), "Bamako", "ML")
        assertNull(MosquePlan.kept(s.copy(place = bamako), june))
        assertNull(MosquePlan.reminderAt(s.copy(place = bamako), at(december, 12)))
        assertNull(MosquePlan.reminderAt(s.copy(remindersEnabled = false), at(december, 12)))
        // Montre éteinte le 21 juin : encore rappelé la semaine suivante, plus un mois après.
        assertNotNull(MosquePlan.reminderAt(s, at(LocalDate.of(2027, 6, 28), 12)))
        assertNull(MosquePlan.reminderAt(s, at(LocalDate.of(2027, 7, 21), 12)))
    }

    /** Écarts, en minutes, entre un calendrier réel et Seli réglé par [calc]. */
    private fun gaps(place: Place, calendar: Map<LocalDate, MosqueDay>, calc: CalcSettings): List<Int> =
        calendar.values.flatMap { d ->
            val c = PrayerCalculator.compute(d.date, place, calc)!!
            order.map { k ->
                val t = c[k].instant.atZone(place.zoneId).toLocalTime()
                val m = d.times.getValue(k)
                abs(Math.floorMod(t.hour * 60 + t.minute - m.hour * 60 - m.minute + 720, 1440) - 720)
            }
        }

    private fun stats(g: List<Int>): String {
        val s = g.sorted()
        return "moyenne %.2f min, 95 %% à %d min, max %d, à 2 min près %.1f %%".format(g.average(), s[s.size * 95 / 100], s.last(), 100.0 * g.count { it <= 2 } / g.size)
    }

    /** Un calendrier réel, calé depuis chaque jour : une date, puis la même et la prochaine date utile. */
    private fun measure(name: String, place: Place, calendar: Map<LocalDate, MosqueDay>, start: CalcSettings): Pair<List<Int>, List<Int>> {
        println("$name, sans calage : " + stats(gaps(place, calendar, start)))
        val one = mutableListOf<Int>()
        val two = mutableListOf<Int>()
        val june = mutableListOf<Int>()
        for (first in calendar.values.filterIndexed { i, _ -> i % 5 == 0 }) {
            val next = MosquePlan.nextUseful(first.date, first.date)
            val second = calendar.values.filter { MosquePlan.seasonGap(it.date, next) <= 10 }.minBy { MosquePlan.seasonGap(it.date, next) }
            val g1 = gaps(place, calendar, MosqueFit.fit(place, listOf(first), start)!!.settings)
            val g2 = gaps(place, calendar, MosqueFit.fit(place, listOf(first, second), start)!!.settings)
            one += g1
            if (first.date.month == Month.JUNE) june += g1
            two += g2
        }
        println("$name, 1 date : " + stats(one))
        if (june.isNotEmpty()) println("$name, 1 date, en juin : " + stats(june))
        println("$name, 2 dates : " + stats(two))
        return one to two
    }

    @Test
    fun `Niort, calendrier reel - une date suffit, la deuxieme affine`() {
        val r = References.read("niort-mawaqit-acmds.json")
        val place = Place(r["latitude"]!!.jsonPrimitive.double, r["longitude"]!!.jsonPrimitive.double, ZoneId.of("Europe/Paris"), "Niort", "FR")
        val calendar = buildMap {
            r["calendar"]!!.jsonArray.forEachIndexed { m, month ->
                month.jsonObject.forEach { (d, times) ->
                    if (m == 1 && d == "29") return@forEach
                    val date = LocalDate.of(2026, m + 1, d.toInt())
                    put(date, MosqueDay(date, times.jsonArray.mapIndexed { k, t -> order[k] to LocalTime.parse(t.jsonPrimitive.content) }.toMap()))
                }
            }
        }
        val (one, two) = measure("Niort", place, calendar.toSortedMap(), CalcSettings())
        // Mesure du 16/12 : 0,7 min en moyenne et 6 au plus avec une date, 0,6 et 6 avec deux (13,3 et 72 sans calage).
        assertTrue(one.average() < 0.8 && one.max() <= 6 && one.count { it <= 2 } >= one.size * 0.96)
        assertTrue(two.average() < 0.65 && two.max() <= 6 && two.count { it <= 2 } >= two.size * 0.98)
    }

    @Test
    fun `Casablanca, calendrier officiel - une date suffit`() {
        val r = References.read("casablanca-habous.json")
        val place = Place(r["latitude"]!!.jsonPrimitive.double, r["longitude"]!!.jsonPrimitive.double, ZoneId.of("Africa/Casablanca"), "Casablanca", "MA")
        val calendar = r["days"]!!.jsonObject.entries.associate { (d, times) ->
            val date = LocalDate.parse(d)
            date to MosqueDay(date, times.jsonArray.mapIndexed { k, t -> order[k] to LocalTime.parse(t.jsonPrimitive.content) }.toMap())
        }
        val (one, two) = measure("Casablanca", place, calendar.toSortedMap(), CalcSettings())
        assertTrue(one.average() < 0.5 && one.max() <= 7 && one.count { it <= 2 } >= one.size * 0.99)
        assertTrue(two.average() < 0.5 && two.max() <= 2)
    }

    @Test
    fun `mosquee a intervalles fixes - la deuxieme date les retrouve`() {
        // Mosquée fictive : Fajr 90 min avant le Chourouq et Icha 90 min après le Maghrib toute l'année, à Bruxelles.
        val brussels = Place(50.8414, 4.3905, ZoneId.of("Europe/Brussels"), "Bruxelles", "BE")
        val fixed = CalcSettings(method = Method.MWL, fajrBeforeSunrise = 90, ishaAfterMaghrib = 90)
        val calendar = (0L until 365L).map { december.plusDays(it) }.associateWith { day(it, fixed, brussels) }
        val (one, two) = measure("Intervalles fixes", brussels, calendar, CalcSettings())
        assertTrue(two.average() < one.average() / 4, "${one.average()} → ${two.average()}")
    }
}
