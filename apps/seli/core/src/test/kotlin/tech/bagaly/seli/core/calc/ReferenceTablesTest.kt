package tech.bagaly.seli.core.calc

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import tech.bagaly.seli.core.PrayerKind
import java.time.LocalTime
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Comparaison avec des tables publiées, tolérance ±2 min (cahier, section 14).
 *
 * Sources :
 * - Tables officielles reprises dans les tests de la bibliothèque Adhan
 *   (github.com/batoulapps/adhan-kotlin, dossier Shared/Times, licence MIT) :
 *   La Mecque — calendrier Umm al-Qura, http://www.ummulqura.org.sa ;
 *   Londres — Moonsighting Committee, hanafite, http://www.moonsighting.com/pray.php ;
 *   Ankara — Diyanet (yenisafak.com) ; Doha — http://www.islam.gov.qa ;
 *   Dubaï — https://www.awqaf.gov.ae ; Koweït ; Singapour — MUIS.
 * - Aladhan Prayer Times API (https://aladhan.com/prayer-times-api), implémentation indépendante,
 *   consultée le 29/11/2026 : Paris, Bamako, Dakar, La Mecque, Oslo, aux équinoxes et solstices 2026
 *   et aux changements d'heure (Paris), pour chaque méthode de Seli et pour l'école hanafite.
 *   Les URL exactes sont dans aladhan-2026.json.
 */
class ReferenceTablesTest {

    private val tolerance = 2

    /**
     * Sur l'Asr, Aladhan s'écarte de 2 à 3 min du calcul astronomique précis (NOAA) aux équinoxes et
     * en hautes latitudes, alors qu'Adhan reste à 1 min : voir AsrPrecisionTest et tools/seli/asr_noaa.py.
     * On accepte donc 3 min sur l'Asr face à Aladhan uniquement, plus 1 depuis l'Asr à la minute supérieure
     * (décision du 05/12, recette point 3 : jamais avant l'heure officielle ; Oslo, 20/03 : 15:33 pour 15:29).
     */
    private val aladhanAsrTolerance = 4

    @TestFactory
    fun `tables officielles reprises par Adhan`() = listOf(
        "makkah-ummalqura.json",
        "london-moonsighting-hanafi.json",
        "ankara-turkey.json",
        "doha-qatar.json",
        "dubai-gulf.json",
        "kuwait-kuwait.json",
        "singapore-singapore.json",
    ).map { name ->
        DynamicTest.dynamicTest(name) {
            val f = References.fixture(name)
            val settings = CalcSettings(
                method = f.method,
                asr = f.asr,
                highLatitude = HighLatitudeMode.MIDDLE_OF_NIGHT,
            )
            val errors = mutableListOf<String>()
            for ((date, expected) in f.days) {
                val day = PrayerCalculator.compute(date, f.place, settings)
                    ?: fail("$name $date : aucun horaire")
                for (kind in PrayerKind.entries) {
                    val got = LocalTime.ofInstant(day[kind].instant, f.place.zoneId)
                    val diff = References.minutesApart(got, expected.getValue(kind))
                    if (diff > tolerance) errors += "$date $kind : calculé $got, publié ${expected[kind]} (${diff} min)"
                }
            }
            assertTrue(errors.isEmpty(), "Source ${f.source}\n" + errors.joinToString("\n"))
        }
    }

    @TestFactory
    fun `Aladhan - Paris Bamako Dakar La Mecque Oslo, chaque methode`() =
        References.aladhanEntries().groupBy { it.city }.map { (city, entries) ->
            DynamicTest.dynamicTest(city) {
                val place = References.aladhanCity(city)
                // Même règle explicite que la requête Aladhan (voir fetch_references.py).
                val rule = if (HighLatitude.recommendedFor(place.latitude) ==
                    com.batoulapps.adhan2.HighLatitudeRule.SEVENTH_OF_THE_NIGHT
                ) HighLatitudeMode.SEVENTH_OF_NIGHT else HighLatitudeMode.MIDDLE_OF_NIGHT
                val errors = mutableListOf<String>()
                for (e in entries) {
                    val settings = CalcSettings(method = e.method, asr = e.asr, highLatitude = rule)
                    val day = PrayerCalculator.compute(e.date, place, settings)
                        ?: fail("$city ${e.date} : aucun horaire")
                    for (kind in PrayerKind.entries) {
                        val got = LocalTime.ofInstant(day[kind].instant, place.zoneId)
                        val diff = References.minutesApart(got, e.times.getValue(kind))
                        val allowed = if (kind == PrayerKind.ASR) aladhanAsrTolerance else tolerance
                        if (diff > allowed) {
                            errors += "${e.date} ${e.method.id}/${e.asr} $kind : calculé $got, " +
                                "Aladhan ${e.times[kind]} (${diff} min) ${e.url}"
                        }
                    }
                }
                assertTrue(errors.isEmpty(), errors.joinToString("\n"))
            }
        }
}
