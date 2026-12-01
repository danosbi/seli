package tech.bagaly.seli.core.hijri

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.calc.References
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HijriCalendarTest {

    /**
     * Calendrier officiel Umm al-Qura (http://www.ummulqura.org.sa), dates relevées dans le fichier
     * Makkah-UmmAlQura.json des tests d'Adhan (Shared/Times, champ « source »).
     */
    @Test
    fun `calendrier officiel Umm al-Qura 1437-1438`() {
        val official = listOf(
            "2016-01-05" to HijriDate(1437, 3, 25),
            "2016-02-04" to HijriDate(1437, 4, 25),
            "2016-03-05" to HijriDate(1437, 5, 25),
            "2016-04-03" to HijriDate(1437, 6, 25),
            "2016-05-02" to HijriDate(1437, 7, 25),
            "2016-06-04" to HijriDate(1437, 8, 28),
            "2016-07-08" to HijriDate(1437, 10, 3),
            "2016-08-02" to HijriDate(1437, 10, 28),
            "2016-09-04" to HijriDate(1437, 12, 3),
            "2016-10-06" to HijriDate(1438, 1, 5),
            "2016-11-05" to HijriDate(1438, 2, 5),
            "2016-12-04" to HijriDate(1438, 3, 5),
        )
        for ((g, h) in official) assertEquals(h, HijriCalendar.of(LocalDate.parse(g)), g)
    }

    /** Aladhan, calendarMethod=UAQ (Umm al-Qura), consulté le 29/11/2026 — voir aladhan-2026.json. */
    @Test
    fun `Aladhan Umm al-Qura 1447-1448 - debuts et fins du Ramadan, Aid, Achoura`() {
        val list = References.aladhan["hijri"]!!.jsonArray
        for (e in list) {
            val o = e.jsonObject
            val expected = HijriDate(o["year"]!!.jsonPrimitive.int, o["month"]!!.jsonPrimitive.int, o["day"]!!.jsonPrimitive.int)
            val g = o["gregorian"]!!.jsonPrimitive.content
            assertEquals(expected, HijriCalendar.of(LocalDate.parse(g)), g)
        }
        // Repères du projet : 1er Ramadan 1448 le 8 février 2027, Aïd al-Fitr le 9 mars 2027.
        assertEquals(HijriDate(1448, 9, 1), HijriCalendar.of(LocalDate.of(2027, 2, 8)))
        assertEquals(HijriDate(1448, 10, 1), HijriCalendar.of(LocalDate.of(2027, 3, 9)))
        assertEquals(HijriDate(1448, 6, 19), HijriCalendar.of(LocalDate.of(2026, 11, 29)))
    }

    @Test
    fun `decalage de -2 a +2 jours, borne au-dela`() {
        val d = LocalDate.of(2027, 2, 8) // 1 Ramadan 1448
        assertEquals(HijriDate(1448, 8, 29), HijriCalendar.of(d, -2))
        assertEquals(HijriDate(1448, 8, 30), HijriCalendar.of(d, -1))
        assertEquals(HijriDate(1448, 9, 2), HijriCalendar.of(d, +1))
        assertEquals(HijriDate(1448, 9, 3), HijriCalendar.of(d, +2))
        assertEquals(HijriCalendar.of(d, 2), HijriCalendar.of(d, 5))
        assertEquals(HijriCalendar.of(d, -2), HijriCalendar.of(d, -9))
    }

    @Test
    fun `le jour hegirien bascule au Maghrib`() {
        val lastShaban = LocalDate.of(2027, 2, 7) // 30 Cha'bane 1448
        assertEquals(HijriDate(1448, 8, 30), HijriCalendar.at(lastShaban, afterMaghrib = false))
        assertEquals(HijriDate(1448, 9, 1), HijriCalendar.at(lastShaban, afterMaghrib = true))
        val lastRamadan = LocalDate.of(2027, 3, 8) // 29 Ramadan 1448
        assertEquals(HijriDate(1448, 10, 1), HijriCalendar.at(lastRamadan, afterMaghrib = true))
    }

    @Test
    fun `hors de la table Umm al-Qura - null au lieu d'une exception`() {
        assertNull(HijriCalendar.of(LocalDate.of(1850, 1, 1)))
        assertNull(HijriCalendar.of(LocalDate.of(2200, 1, 1)))
        assertNull(HijriCalendar.toGregorian(HijriDate(1700, 1, 1)))
    }

    /** Revue du 01/12, BC4 : débuts observés tous illisibles → le calcul, sans exception. */
    @Test
    fun `debuts observes illisibles - le calcul, sans plantage`() {
        val date = java.time.LocalDate.of(2027, 2, 20)
        assertEquals(HijriCalendar.of(date, 0), HijriCalendar.of(date, 0, mapOf("abc" to date, "1448" to date)))
    }

    @Test
    fun `conversion inverse`() {
        assertEquals(LocalDate.of(2027, 2, 8), HijriCalendar.toGregorian(HijriDate(1448, 9, 1)))
    }
}
