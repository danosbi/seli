package tech.bagaly.seli.phone

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.timetable.TextBox
import tech.bagaly.seli.phone.scan.MonthPage
import tech.bagaly.seli.phone.scan.PageReader
import tech.bagaly.seli.phone.scan.PagesFile
import tech.bagaly.seli.phone.scan.ScanViewModel
import java.time.LocalTime
import java.time.YearMonth
import kotlin.test.assertEquals

/** Pages en cours gardées si Android arrête l'appli (revue du 12/12), et CSV d'Excel lus. */
class PagesFileTest {

    @Test
    fun `pages enregistrees puis relues a l'identique`() {
        val pages = listOf(
            MonthPage(
                listOf(TextBox("06:47", 10, 20, 60, 40), TextBox("Fajr\tdu 1", 0, 0, 50, 10)),
                YearMonth.of(2027, 2),
                mapOf(1 to mapOf(PrayerKind.FAJR to LocalTime.of(6, 47), PrayerKind.ISHA to LocalTime.of(0, 20))),
                setOf(1 to PrayerKind.ISHA),
                verified = true,
            ),
            MonthPage(emptyList(), YearMonth.of(2027, 3), emptyMap(), emptySet(), part = 1),
        )
        val back = PagesFile.read(PagesFile.write(pages))
        assertEquals(pages.map { it.copy(boxes = emptyList()) }, back.map { it.copy(boxes = emptyList()) })
        assertEquals("Fajr du 1", back[0].boxes[1].text, "tabulation remplacée")
        assertEquals(pages[0].boxes[0], back[0].boxes[0])
    }

    @Test
    fun `CSV en Windows-1252 ou avec marque d'ordre des octets`() {
        assertEquals("Février;Août", PageReader.decode("Février;Août".toByteArray(charset("windows-1252"))))
        assertEquals("Mars", PageReader.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Mars".toByteArray()))
        assertEquals("Décembre", PageReader.decode("Décembre".toByteArray()))
    }

    @Test
    fun `mois lu deux fois - chaque jour garde sa derniere lecture, le reste du mois est garde`() {
        val fajr = { h: Int -> mapOf(PrayerKind.FAJR to LocalTime.of(h, 0)) }
        val march = MonthPage(emptyList(), YearMonth.of(2027, 3), (1..31).associateWith { fajr(6) }, emptySet())
        val ramadan = MonthPage(emptyList(), YearMonth.of(2027, 3), (1..9).associateWith { fajr(5) }, emptySet(), part = 1)
        val days = ScanViewModel.days(listOf(march, ramadan))
        assertEquals(31, days.size)
        assertEquals(LocalTime.of(5, 0), days.getValue(java.time.LocalDate.of(2027, 3, 9))[PrayerKind.FAJR])
        assertEquals(LocalTime.of(6, 0), days.getValue(java.time.LocalDate.of(2027, 3, 10))[PrayerKind.FAJR])
        // Le 9 mars de l'affiche du Ramadan n'a pas le Dhohr : celui de l'affiche de mars reste.
        val withDhuhr = march.copy(days = march.days + (9 to fajr(6) + (PrayerKind.DHUHR to LocalTime.of(13, 0))))
        assertEquals(LocalTime.of(13, 0), ScanViewModel.days(listOf(withDhuhr, ramadan)).getValue(java.time.LocalDate.of(2027, 3, 9))[PrayerKind.DHUHR])
    }

    @Test
    fun `fichier abime - jour hors du mois ecarte, pas de plantage`() {
        val back = PagesFile.read("P\t2027-02\t1\t0\nD\t0\t0=05:00\nD\t30\t0=05:00\nD\t3\t0=05:00\nQ\t31\t0\n")
        assertEquals(setOf(3), back.single().days.keys)
        assertEquals(emptySet(), back.single().doubtful)
    }
}
