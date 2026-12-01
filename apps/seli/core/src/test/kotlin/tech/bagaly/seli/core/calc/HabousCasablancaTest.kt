package tech.bagaly.seli.core.calc

import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Calendrier officiel du ministère des Habous et des Affaires islamiques (Maroc), Casablanca (code 58), récupéré le
 * 01/12/2026 (`reference/casablanca-habous.json`, sources dans le fichier) :
 * - https://www.habous.gov.ma/data/horaires-2026-10.js et horaires-2026-11.js (site en ligne, GMT) ;
 * - pages officielles horaire_hijri_2.php?ville=58 et horaire-api.php?ville=58, copies de la Wayback Machine
 *   (juin, juillet-août 2022, août 2024, janvier et mai 2025, GMT+1).
 * 155 jours en tout, été comme hiver.
 *
 * BC28 (décision de Daouda du 01/12 : comparer au calendrier officiel, comme pour Niort) : la méthode « Maroc »
 * (19° / 17°) ne le redonnait qu'avec Chourouq −3 min, Dhohr +5 et Maghrib +5 (écarts constants sur les 155 jours) ;
 * ces décalages sont maintenant ceux de la méthode. Tolérance : 1 minute (arrondi, coordonnées du centre-ville),
 * 2 pour l'Asr (comme pour Niort).
 *
 * Arrondis prudents (décision du 01/12, Q11 : Maghrib à la minute supérieure, Fajr à la minute inférieure) : le
 * Maghrib de Seli est égal à celui des Habous ou 1 min plus tard (109 jours sur 155), le Fajr égal ou 1 min plus tôt
 * (40 jours). Les ajustements ne sont pas réduits d'une minute : l'iftar tomberait alors 1 min avant l'heure
 * officielle sur 46 jours.
 */
class HabousCasablancaTest {

    private val r = References.read("casablanca-habous.json")
    private val place = Place(
        r["latitude"]!!.jsonPrimitive.double, r["longitude"]!!.jsonPrimitive.double,
        ZoneId.of("Africa/Casablanca"), "Casablanca", "MA",
    )
    private val order = listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)

    @Test
    fun `methode Maroc - le calendrier officiel des Habous a 1 minute pres`() {
        // Heure légale du Maroc = GMT depuis le 20/09/2026 (décret 2.26.530) : base des fuseaux 2026e ou plus récente.
        assertEquals(
            ZoneOffset.UTC, place.zoneId.rules.getOffset(Instant.parse("2026-10-15T12:00:00Z")),
            "base des fuseaux horaires trop ancienne pour le Maroc (2026e ou plus récente requise)",
        )
        var days = 0
        r["days"]!!.jsonObject.forEach { (d, times) ->
            val date = LocalDate.parse(d)
            val day = PrayerCalculator.compute(date, place, CalcSettings(method = Method.MAROC))!!
            times.jsonArray.forEachIndexed { k, t ->
                val kind = order[k]
                val expected = LocalTime.parse(t.jsonPrimitive.content)
                val actual = day[kind].instant.atZone(place.zoneId).toLocalTime()
                val signed = actual.toSecondOfDay() / 60 - expected.toSecondOfDay() / 60
                val diff = abs(signed)
                assertTrue(diff <= if (kind == PrayerKind.ASR) 2 else 1, "$date $kind : Seli $actual, Habous $expected")
                // Arrondis prudents (décision du 01/12, Q11) : l'iftar jamais avant l'heure officielle, le Fajr (fin du
                // suhoor) jamais après.
                if (kind == PrayerKind.MAGHRIB) assertTrue(signed in 0..1, "$date Maghrib : Seli $actual avant Habous $expected")
                if (kind == PrayerKind.FAJR) assertTrue(signed in -1..0, "$date Fajr : Seli $actual après Habous $expected")
            }
            days++
        }
        assertEquals(155, days)
    }

    @Test
    fun `les ajustements de l'utilisateur s'ajoutent a ceux de la methode`() {
        val date = LocalDate.of(2026, 11, 30)
        val plain = PrayerCalculator.compute(date, place, CalcSettings(method = Method.MAROC))!!
        val adjusted = PrayerCalculator.compute(date, place, CalcSettings(method = Method.MAROC, adjustments = mapOf(PrayerKind.MAGHRIB to 2)))!!
        assertEquals(plain[PrayerKind.MAGHRIB].instant.plusSeconds(120), adjusted[PrayerKind.MAGHRIB].instant)
        // 30/11/2026, Habous : Maghrib 17:27 ; Seli 17:28 depuis l'arrondi du Maghrib à la minute supérieure (Q11).
        assertEquals(LocalTime.of(17, 28), plain[PrayerKind.MAGHRIB].instant.atZone(place.zoneId).toLocalTime())
    }
}
