package tech.bagaly.seli.core.calc

import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.assertTrue

/**
 * Calendrier 2026 de la mosquée ACMDS de Niort, publié sur Mawaqit
 * (https://mawaqit.net/fr/m/mosquee-acmds-niort-79000-france, récupéré le 30/11/2026,
 * `reference/niort-mawaqit-acmds.json`). C'est la mosquée de Daouda.
 *
 * Il se retrouve avec « Musulmans de France » (12° / 12°) et les ajustements de la mosquée :
 * Fajr −4 min, Dhohr +5, Maghrib +3, Icha +5. Toute l'année, à 1 minute près (arrondi).
 *
 * Arrondis prudents (décisions du 01/12, Q11, et du 05/12, recette point 3 : jamais une prière avant l'heure
 * officielle) : Fajr à la minute inférieure ; Dhohr, Asr, Maghrib, Icha à la minute supérieure. Sur 365 jours : Fajr
 * égal (179) ou 1 min plus tôt (186) ; Dhohr égal (183) ou +1 (182) ; Maghrib égal (189) ou +1 (176) ; Icha égal
 * (192) ou +1 (173).
 *
 * L'Asr de la mosquée suit une autre formule : l'écart est saisonnier, de +3 min en février-mars à −2 en
 * septembre-novembre (−1 les 1er, 2 et 3 décembre, puis égal ou +1). Aucun arrondi ne le rattrape : la question est
 * posée à Daouda (ajouter Asr +2 aux ajustements de la mosquée le mettrait 4 à 5 min après elle en hiver). Le test
 * borne l'écart (−2 à +3) en attendant sa décision.
 */
class NiortMawaqitTest {

    @Test
    fun `12 degres et les ajustements de la mosquee redonnent son calendrier`() {
        val r = References.read("niort-mawaqit-acmds.json")
        val place = Place(r["latitude"]!!.jsonPrimitive.double, r["longitude"]!!.jsonPrimitive.double, ZoneId.of("Europe/Paris"), "Niort", "FR")
        val settings = CalcSettings(
            method = Method.MF12,
            adjustments = mapOf(PrayerKind.FAJR to -4, PrayerKind.DHUHR to 5, PrayerKind.MAGHRIB to 3, PrayerKind.ISHA to 5),
        )
        val order = listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)
        var days = 0
        val bad = mutableListOf<String>()
        r["calendar"]!!.jsonArray.forEachIndexed { m, month ->
            month.jsonObject.forEach { (d, times) ->
                if (m == 1 && d == "29") return@forEach // 2026 n'est pas bissextile
                val date = LocalDate.of(2026, m + 1, d.toInt())
                val day = PrayerCalculator.compute(date, place, settings)!!
                times.jsonArray.forEachIndexed { k, t ->
                    val kind = order[k]
                    val expected = LocalTime.parse(t.jsonPrimitive.content)
                    val actual = day[kind].instant.atZone(place.zoneId).toLocalTime()
                    val signed = actual.toSecondOfDay() / 60 - expected.toSecondOfDay() / 60
                    val diff = abs(signed)
                    val tolerance = if (kind == PrayerKind.ASR) 3 else 1
                    if (diff > tolerance) bad += "$date $kind : Seli $actual, mosquée $expected (tolérance)"
                    // Arrondis prudents : aucune prière avant la mosquée (sauf l'Asr, voir plus haut), Fajr jamais après.
                    if (kind == PrayerKind.ASR && signed < -2) bad += "$date Asr : Seli $actual, plus de 2 min avant la mosquée $expected"
                    if (kind in LATER - PrayerKind.ASR && signed < 0) bad += "$date $kind : Seli $actual avant mosquée $expected"
                    if (kind == PrayerKind.FAJR && signed > 0) bad += "$date Fajr : Seli $actual après mosquée $expected"
                }
                days++
            }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
        assertTrue(days == 365)
    }
}
