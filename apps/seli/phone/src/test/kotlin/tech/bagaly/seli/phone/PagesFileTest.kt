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
        // Jour complet sur l'affiche de mars, incomplet sur celle du Ramadan : le jour complet est gardé, sans mélange.
        val full = PrayerKind.entries.filter { it.isPrayer }.associateWith { LocalTime.of(12, 0) }
        val both = ScanViewModel.days(listOf(march.copy(days = march.days + (9 to full)), ramadan))
        assertEquals(full, both.getValue(java.time.LocalDate.of(2027, 3, 9)))
        // Les deux complets : la dernière lecture.
        val later = full + (PrayerKind.FAJR to LocalTime.of(5, 0))
        assertEquals(later, ScanViewModel.days(listOf(march.copy(days = march.days + (9 to full)), ramadan.copy(days = mapOf(9 to later)))).getValue(java.time.LocalDate.of(2027, 3, 9)))
    }

    @Test
    fun `imsak de l'affiche garde, et fichiers d'avant le 14-12 relus sans lui`() {
        val page = MonthPage(emptyList(), YearMonth.of(2027, 2), emptyMap(), emptySet(), verified = true, part = 1, imsak = 10)
        assertEquals(listOf(page), PagesFile.read(PagesFile.write(listOf(page))))
        assertEquals(null, PagesFile.read("P\t2027-02\t1\t0\n").single().imsak)
    }

    @Test
    fun `iqamas gardees, de la meme affiche que les adhans`() {
        val prayers = PrayerKind.entries.filter { it.isPrayer }.associateWith { LocalTime.of(12, 0) }
        val iqama = mapOf(PrayerKind.FAJR to LocalTime.of(12, 20))
        val march = MonthPage(emptyList(), YearMonth.of(2027, 3), mapOf(1 to prayers, 2 to prayers), emptySet(), iqamas = mapOf(1 to iqama, 2 to iqama))
        assertEquals(listOf(march), PagesFile.read(PagesFile.write(listOf(march))))
        // Le 2 mars est relu sur une affiche sans iqama : celle de la première affiche ne s'y mêle pas.
        val ramadan = MonthPage(emptyList(), YearMonth.of(2027, 3), mapOf(2 to prayers), emptySet())
        assertEquals(mapOf(java.time.LocalDate.of(2027, 3, 1) to iqama), ScanViewModel.iqamas(listOf(march, ramadan)))
    }

    @Test
    fun `pages enregistrees avec leur lieu`() {
        val niort = tech.bagaly.seli.core.geo.Place(46.3237, -0.4588, java.time.ZoneId.of("Europe/Paris"), "Niort", "FR")
        val text = PagesFile.write(listOf(MonthPage(emptyList(), YearMonth.of(2027, 3), emptyMap(), emptySet())), niort)
        assertEquals(niort, PagesFile.place(text))
        assertEquals(1, PagesFile.read(text).size)
        assertEquals(null, PagesFile.place(PagesFile.write(emptyList())))
    }

    @Test
    fun `fichier abime - jour hors du mois ecarte, pas de plantage`() {
        val back = PagesFile.read("P\t2027-02\t1\t0\nD\t0\t0=05:00\nD\t30\t0=05:00\nD\t3\t0=05:00\nQ\t31\t0\n")
        assertEquals(setOf(3), back.single().days.keys)
        assertEquals(emptySet(), back.single().doubtful)
    }
}
