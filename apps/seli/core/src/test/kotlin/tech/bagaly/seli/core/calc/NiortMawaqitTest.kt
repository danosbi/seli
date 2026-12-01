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
 * Fajr −4 min, Dhohr +5, Maghrib +3, Icha +5. Toute l'année, à 1 minute près (arrondi) ; l'Asr à 2 minutes près
 * (écart saisonnier, de +2 en février à −2 en octobre : formule du calendrier de la mosquée).
 *
 * Arrondis prudents (décision du 01/12, Q11) : Maghrib de Seli égal à celui de la mosquée ou 1 min plus tard (176 jours
 * sur 365), Fajr égal ou 1 min plus tôt (186 jours) ; dérive d'une demi-minute en moyenne, ajustements inchangés
 * (les réduire d'une minute déplacerait l'écart de l'autre côté).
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
                    val tolerance = if (kind == PrayerKind.ASR) 2 else 1
                    assertTrue(diff <= tolerance, "$date $kind : Seli $actual, mosquée $expected")
                    // Arrondis prudents (Q11) : Maghrib jamais avant la mosquée, Fajr jamais après.
                    if (kind == PrayerKind.MAGHRIB) assertTrue(signed in 0..1, "$date Maghrib : Seli $actual, mosquée $expected")
                    if (kind == PrayerKind.FAJR) assertTrue(signed in -1..0, "$date Fajr : Seli $actual, mosquée $expected")
                }
                days++
            }
        }
        assertTrue(days == 365)
    }
}
