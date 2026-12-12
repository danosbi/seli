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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * « Caler sur ma mosquée » (étude du 12/12/2026). Référence réelle : le calendrier 2026 de la mosquée ACMDS de Niort
 * publié sur Mawaqit (`reference/niort-mawaqit-acmds.json`, voir `NiortMawaqitTest` : France 12° avec Fajr −4,
 * Dhohr +5, Maghrib +3, Icha +5).
 */
class MosqueFitTest {

    private val order = listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)
    private val brussels = Place(50.8414, 4.3905, ZoneId.of("Europe/Brussels"), "Bruxelles", "BE")

    /** Le calendrier de Niort : date → six heures. */
    private fun niort(): Pair<Place, Map<LocalDate, Map<PrayerKind, LocalTime>>> {
        val r = References.read("niort-mawaqit-acmds.json")
        val place = Place(r["latitude"]!!.jsonPrimitive.double, r["longitude"]!!.jsonPrimitive.double, ZoneId.of("Europe/Paris"), "Niort", "FR")
        val days = mutableMapOf<LocalDate, Map<PrayerKind, LocalTime>>()
        r["calendar"]!!.jsonArray.forEachIndexed { m, month ->
            month.jsonObject.forEach { (d, times) ->
                if (m == 1 && d == "29") return@forEach
                days[LocalDate.of(2026, m + 1, d.toInt())] =
                    times.jsonArray.mapIndexed { k, t -> order[k] to LocalTime.parse(t.jsonPrimitive.content) }.toMap()
            }
        }
        return place to days
    }

    /** Part des heures de l'année à [tolerance] minutes près, avec les réglages trouvés. */
    private fun share(place: Place, calendar: Map<LocalDate, Map<PrayerKind, LocalTime>>, settings: CalcSettings, tolerance: Int): Double {
        var ok = 0
        var all = 0
        for ((date, times) in calendar) {
            val day = PrayerCalculator.compute(date, place, settings) ?: continue
            for ((kind, expected) in times) {
                val actual = day[kind].instant.atZone(place.zoneId).toLocalTime()
                all++
                if (abs(actual.toSecondOfDay() / 60 - expected.toSecondOfDay() / 60) <= tolerance) ok++
            }
        }
        return ok.toDouble() / all
    }

    @Test
    fun `Niort - un jour d'hiver suffit a retrouver France 12 degres et les minutes de la mosquee`() {
        val (place, calendar) = niort()
        val day = LocalDate.of(2026, 1, 15)
        val result = MosqueFit.fit(place, listOf(MosqueDay(day, calendar.getValue(day))), CalcSettings(method = Method.MWL))!!
        assertEquals(Method.MF12, result.settings.method)
        // Arrondis de la mosquée : +5 et +3 selon le jour, à une minute près.
        assertTrue(result.settings.adjustments[PrayerKind.DHUHR] in 4..5, "${result.settings}")
        assertTrue(result.settings.adjustments[PrayerKind.MAGHRIB] in 2..3, "${result.settings}")
        // Jusqu'à 2 min : l'Asr de la mosquée, arrondi à ±2 min, n'est pas recopié (Seli est plus juste).
        assertTrue(result.maxGap <= 2, "écart le jour saisi : ${result.maxGap}")
        assertTrue(result.warnings.isEmpty(), "${result.warnings}")
        val s = share(place, calendar, result.settings, 2)
        assertTrue(s >= 0.95, "à 2 min près sur l'année : $s")
    }

    @Test
    fun `Niort - deux jours, l'annee a 2 min pres`() {
        val (place, calendar) = niort()
        val days = listOf(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 6, 21)).map { MosqueDay(it, calendar.getValue(it)) }
        val result = MosqueFit.fit(place, days, CalcSettings())!!
        assertEquals(Method.MF12, result.settings.method)
        assertTrue(share(place, calendar, result.settings, 2) >= 0.97)
    }

    @Test
    fun `intervalles fixes - deux jours les retrouvent, un seul ne les devine pas`() {
        // Une mosquée « Bruxelles » : MWL, Fajr 92 min avant le lever, Icha 90 min après le Maghrib, Dhohr +2.
        val mosqueSettings = CalcSettings(method = Method.MWL, fajrBeforeSunrise = 92, ishaAfterMaghrib = 90, adjustments = mapOf(PrayerKind.DHUHR to 2))
        fun mosqueDay(date: LocalDate): MosqueDay {
            val d = PrayerCalculator.compute(date, brussels, mosqueSettings)!!
            return MosqueDay(date, order.associateWith { d[it].instant.atZone(brussels.zoneId).toLocalTime() })
        }
        val two = MosqueFit.fit(brussels, listOf(mosqueDay(LocalDate.of(2026, 1, 15)), mosqueDay(LocalDate.of(2026, 6, 21))), CalcSettings())!!
        assertEquals(92, two.settings.fajrBeforeSunrise)
        assertEquals(90, two.settings.ishaAfterMaghrib)
        assertTrue(two.maxGap <= 1)
        // Toute l'année, à la minute près.
        val calendar = (0 until 365).map { LocalDate.of(2026, 1, 1).plusDays(it.toLong()) }.associateWith { mosqueDay(it).times }
        assertTrue(share(brussels, calendar, two.settings, 1) >= 0.99)
    }

    @Test
    fun `intervalles avec Maghrib et Chourouq ajustes - l'ajustement n'est pas compte deux fois`() {
        // La mosquée compte ses intervalles depuis son Chourouq et son Maghrib affichés, eux-mêmes décalés (revue du 12/12).
        val mosqueSettings = CalcSettings(
            method = Method.MWL, fajrBeforeSunrise = 92, ishaAfterMaghrib = 90,
            adjustments = mapOf(PrayerKind.SUNRISE to 3, PrayerKind.MAGHRIB to 4),
        )
        fun mosqueDay(date: LocalDate): MosqueDay {
            val d = PrayerCalculator.compute(date, brussels, mosqueSettings)!!
            return MosqueDay(date, order.associateWith { d[it].instant.atZone(brussels.zoneId).toLocalTime() })
        }
        val fit = MosqueFit.fit(brussels, listOf(mosqueDay(LocalDate.of(2026, 1, 15)), mosqueDay(LocalDate.of(2026, 6, 21))), CalcSettings())!!
        assertEquals(92, fit.settings.fajrBeforeSunrise)
        assertEquals(90, fit.settings.ishaAfterMaghrib)
        assertEquals(4, fit.settings.adjustments[PrayerKind.MAGHRIB])
        assertTrue(fit.maxGap <= 1, "écart ${fit.maxGap}")
        val calendar = (0 until 365).map { LocalDate.of(2026, 1, 1).plusDays(it.toLong()) }.associateWith { mosqueDay(it).times }
        assertTrue(share(brussels, calendar, fit.settings, 1) >= 0.99)
    }

    @Test
    fun `iqama saisie a la place de l'adhan - le Maghrib 25 min apres le coucher est signale`() {
        val date = LocalDate.of(2026, 1, 15)
        val d = PrayerCalculator.compute(date, brussels, CalcSettings(method = Method.MWL))!!
        val times = order.associateWith { d[it].instant.atZone(brussels.zoneId).toLocalTime() }.toMutableMap()
        times[PrayerKind.MAGHRIB] = times.getValue(PrayerKind.MAGHRIB).plusMinutes(25)
        val result = MosqueFit.fit(brussels, listOf(MosqueDay(date, times)), CalcSettings(method = Method.MWL))!!
        assertTrue(result.warnings.any { it is FitWarning.LikelyIqama && it.prayer == PrayerKind.MAGHRIB }, "${result.warnings}")
    }

    @Test
    fun `Chourouq d'une autre ville - signale`() {
        val date = LocalDate.of(2026, 3, 15)
        val d = PrayerCalculator.compute(date, brussels, CalcSettings(method = Method.MWL))!!
        val times = order.associateWith { d[it].instant.atZone(brussels.zoneId).toLocalTime() }.toMutableMap()
        times[PrayerKind.SUNRISE] = times.getValue(PrayerKind.SUNRISE).plusMinutes(20)
        val result = MosqueFit.fit(brussels, listOf(MosqueDay(date, times)), CalcSettings(method = Method.MWL))!!
        assertTrue(result.warnings.any { it is FitWarning.SunriseGap }, "${result.warnings}")
    }

    /** Les heures affichées par Seli pour [settings], comme la saisie pré-remplie de la montre (à la minute). */
    private fun seliDay(date: LocalDate, settings: CalcSettings): MosqueDay {
        val d = PrayerCalculator.compute(date, brussels, settings)!!
        return MosqueDay(date, order.associateWith { d[it].instant.atZone(brussels.zoneId).toLocalTime().withSecond(0).withNano(0) })
    }

    @Test
    fun `saisie pre-remplie laissee telle quelle - les reglages actuels reviennent`() {
        // Essai du 12/12 sur 5554 : France 12° avec Fajr −4 devenait « Personnalisée 12,5° · 13° ».
        val current = CalcSettings(method = Method.MF12, adjustments = mapOf(PrayerKind.FAJR to -4, PrayerKind.DHUHR to 4, PrayerKind.MAGHRIB to 3, PrayerKind.ISHA to 2))
        for (date in listOf(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 6, 21))) {
            val result = MosqueFit.fit(brussels, listOf(seliDay(date, current)), current)!!
            assertEquals(current, result.settings, "$date")
            assertEquals(0, result.maxGap)
            assertEquals(emptyList(), result.warnings)
        }
    }

    @Test
    fun `seul le Maghrib change - seul son ajustement change`() {
        val current = CalcSettings(method = Method.MF12, adjustments = mapOf(PrayerKind.FAJR to -4, PrayerKind.DHUHR to 4))
        val date = LocalDate.of(2026, 12, 12)
        val day = seliDay(date, current)
        val edited = day.copy(times = day.times + (PrayerKind.MAGHRIB to day.times.getValue(PrayerKind.MAGHRIB).plusMinutes(2)))
        val result = MosqueFit.fit(brussels, listOf(edited), current)!!
        assertEquals(current.copy(adjustments = current.adjustments + (PrayerKind.MAGHRIB to 2)), result.settings)
        assertEquals(0, result.maxGap)
    }

    @Test
    fun `deuxieme jour - la saison opposee`() {
        assertEquals(LocalDate.of(2026, 6, 21), MosqueFit.secondDay(LocalDate.of(2026, 12, 12)))
        assertEquals(LocalDate.of(2026, 6, 21), MosqueFit.secondDay(LocalDate.of(2026, 2, 1)))
        assertEquals(LocalDate.of(2026, 12, 21), MosqueFit.secondDay(LocalDate.of(2026, 7, 1)))
    }

    @Test
    fun `calcul - Fajr et Icha a intervalle, sans « environ », meme en juin a Bruxelles`() {
        val s = CalcSettings(method = Method.MWL, fajrBeforeSunrise = 90, ishaAfterMaghrib = 90)
        val d = PrayerCalculator.compute(LocalDate.of(2026, 6, 21), brussels, s)!!
        fun min(k: PrayerKind) = d[k].instant.atZone(brussels.zoneId).toLocalTime().toSecondOfDay() / 60
        // Depuis le Chourouq affiché : l'écart est exactement l'intervalle (revue du 12/12).
        assertEquals(90, min(PrayerKind.SUNRISE) - min(PrayerKind.FAJR))
        assertEquals(90, min(PrayerKind.ISHA) - min(PrayerKind.MAGHRIB))
        assertTrue(!d[PrayerKind.FAJR].approximate && !d[PrayerKind.ISHA].approximate)
        // Ajustement du Fajr par-dessus l'intervalle.
        val later = PrayerCalculator.compute(LocalDate.of(2026, 6, 21), brussels, s.copy(adjustments = mapOf(PrayerKind.FAJR to 5)))!!
        assertEquals(5, later[PrayerKind.FAJR].instant.atZone(brussels.zoneId).toLocalTime().toSecondOfDay() / 60 - min(PrayerKind.FAJR))
    }
}
