package tech.bagaly.seli.core.calc

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertTrue

/**
 * Arbitrage Adhan / Aladhan sur l'Asr : valeurs de référence calculées par tools/seli/asr_noaa.py
 * (algorithme du NOAA Solar Calculator, https://gml.noaa.gov/grad/solcalc/, position du soleil
 * évaluée à l'instant même). Adhan doit rester à 1 min au plus.
 */
class AsrPrecisionTest {

    private val cases = listOf(
        Triple("paris", "2026-10-25", "15:13:14"),
        Triple("paris", "2026-09-23", "17:02:11"),
        Triple("oslo", "2026-03-20", "15:31:03"),
        Triple("oslo", "2026-09-23", "16:14:28"),
        Triple("oslo", "2026-06-21", "18:00:27"),
    )

    @Test
    fun `Asr a 1 min au plus du calcul NOAA`() {
        for ((city, date, noaa) in cases) {
            val place = References.aladhanCity(city)
            val day = PrayerCalculator.compute(LocalDate.parse(date), place, CalcSettings())!!
            val got = LocalTime.ofInstant(day[PrayerKind.ASR].instant, place.zoneId)
            val expected = LocalTime.parse(noaa)
            val diffSeconds = kotlin.math.abs(got.toSecondOfDay() - expected.toSecondOfDay())
            assertTrue(diffSeconds <= 90, "$city $date : Adhan $got, NOAA $noaa")
        }
    }
}
