package tech.bagaly.seli.core.timetable

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Iqamas d'une affiche de mosquée (24/12) : lues dans les colonnes nommées, gardées, jamais inventées. */
class IqamaColumnsTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val january = YearMonth.of(2027, 1)
    private val calc = CalcSettings(method = Method.MF12)

    private fun adhan(day: Int, kind: PrayerKind): LocalTime =
        PrayerCalculator.compute(january.atDay(day), niort, calc)!![kind].instant.atZone(niort.zoneId).toLocalTime().withSecond(0).withNano(0)

    /** Iqama du Fajr : 20 min après l'adhan, elle change un peu chaque jour. */
    private fun fajrIqama(day: Int) = adhan(day, PrayerKind.FAJR).plusMinutes(20)

    /** Iqama de l'Icha : la même toute la quinzaine, puis un quart d'heure plus tard. */
    private fun ishaIqama(day: Int) = if (day <= 15) LocalTime.of(19, 15) else LocalTime.of(19, 30)

    private fun text(time: LocalTime) = "%02d:%02d".format(time.hour, time.minute)

    /** Un tableau en texte, comme un fichier CSV : une ligne d'en-têtes, puis une ligne par jour. */
    private fun table(headers: List<String>, row: (day: Int) -> List<String>): List<TextBox> {
        val lines = listOf(headers) + (1..january.lengthOfMonth()).map { listOf("$it") + row(it) }
        return TimetableReader.boxesFromText(lines.joinToString("\n") { it.joinToString(";") })
    }

    private fun read(boxes: List<TextBox>) = TimetableReader.read(boxes, january, niort, calc)!!

    private val ordinaryHeaders = listOf("Jour", "Fajr", "Iqama", "Chourouq", "Dhohr", "Iqama", "Asr", "Maghrib", "Icha", "Iqama")

    private fun ordinaryRow(day: Int, fajrIqama: String = text(fajrIqama(day))) = listOf(
        text(adhan(day, PrayerKind.FAJR)), fajrIqama, text(adhan(day, PrayerKind.SUNRISE)),
        text(adhan(day, PrayerKind.DHUHR)), "13:30",
        text(adhan(day, PrayerKind.ASR)), text(adhan(day, PrayerKind.MAGHRIB)),
        text(adhan(day, PrayerKind.ISHA)), text(ishaIqama(day)),
    )

    @Test
    fun `iqama a cote de son adhan`() {
        val scan = read(table(ordinaryHeaders) { ordinaryRow(it) })
        for (day in 1..31) {
            assertEquals(fajrIqama(day), scan.iqamas[day]?.get(PrayerKind.FAJR), "Fajr du $day")
            assertEquals(ishaIqama(day), scan.iqamas[day]?.get(PrayerKind.ISHA), "Icha du $day")
            val friday = january.atDay(day).dayOfWeek == DayOfWeek.FRIDAY
            assertEquals(if (friday) null else LocalTime.of(13, 30), scan.iqamas[day]?.get(PrayerKind.DHUHR), "Dhohr du $day")
            assertNull(scan.iqamas[day]?.get(PrayerKind.ASR), "pas de colonne pour l'Asr")
        }
        assertEquals(31, scan.completeDays, "les adhans restent lus")
    }

    @Test
    fun `affiche de droite a gauche`() {
        val lines = listOf(ordinaryHeaders) + (1..31).map { day -> listOf("$day") + ordinaryRow(day) }
        val scan = read(TimetableReader.boxesFromText(lines.joinToString("\n") { it.reversed().joinToString(";") }))
        assertEquals(fajrIqama(4), scan.iqamas[4]?.get(PrayerKind.FAJR))
        assertEquals(ishaIqama(20), scan.iqamas[20]?.get(PrayerKind.ISHA))
    }

    @Test
    fun `bloc d'iqamas a part - le nom de la colonne dit la priere`() {
        val headers = listOf("Jour", "Fajr", "Chourouq", "Dhohr", "Asr", "Maghrib", "Icha", "Iqama Fajr", "Iqama Icha")
        val scan = read(table(headers) { day -> PrayerKind.entries.map { text(adhan(day, it)) } + text(fajrIqama(day)) + text(ishaIqama(day)) })
        assertEquals(fajrIqama(10), scan.iqamas[10]?.get(PrayerKind.FAJR))
        assertEquals(ishaIqama(10), scan.iqamas[10]?.get(PrayerKind.ISHA))
        assertEquals(setOf(PrayerKind.FAJR, PrayerKind.ISHA), scan.iqamas.getValue(10).keys)
    }

    @Test
    fun `chiffre mal lu - case laissee vide, les autres gardees`() {
        val scan = read(table(ordinaryHeaders) { day ->
            ordinaryRow(day, fajrIqama = text(if (day == 12) fajrIqama(day).plusMinutes(5) else fajrIqama(day)))
        })
        assertNull(scan.iqamas[12]?.get(PrayerKind.FAJR))
        assertEquals(fajrIqama(11), scan.iqamas[11]?.get(PrayerKind.FAJR))
        assertEquals(fajrIqama(13), scan.iqamas[13]?.get(PrayerKind.FAJR))
    }

    @Test
    fun `colonne sans nom, ou qui ne suit pas l'adhan - aucune iqama`() {
        val unnamed = ordinaryHeaders.map { if (it == "Iqama") "" else it }
        assertTrue(read(table(unnamed) { ordinaryRow(it) }).iqamas.isEmpty())
        val beforeAdhan = read(table(ordinaryHeaders) { day -> ordinaryRow(day, fajrIqama = text(adhan(day, PrayerKind.FAJR).minusMinutes(10))) })
        assertTrue(beforeAdhan.iqamas.values.none { PrayerKind.FAJR in it })
    }

    // Du calendrier importé à l'iqama affichée.

    private val sunday = LocalDate.of(2027, 1, 3)
    private val prayers = PrayerKind.entries.associateWith { adhan(sunday.dayOfMonth, it) }

    private fun settings(iqamas: Map<PrayerKind, LocalTime>, delays: Map<PrayerKind, Int> = emptyMap(), date: LocalDate = sunday) = SeliSettings(
        place = niort,
        iqama = delays,
        timetable = MosqueTimetable("Mosquée", niort.latitude, niort.longitude, mapOf(date to prayers), mapOf(date to iqamas)),
    )

    private fun shown(kind: PrayerKind, settings: SeliSettings, date: LocalDate = sunday): LocalTime? =
        Iqama.of(SeliDay.times(date, niort, settings)!!, kind, settings)?.instant?.atZone(niort.zoneId)?.toLocalTime()

    @Test
    fun `l'heure de l'affiche passe avant le delai regle, qui sert pour le reste`() {
        val settings = settings(mapOf(PrayerKind.ASR to prayers.getValue(PrayerKind.ASR).plusMinutes(12)), delays = mapOf(PrayerKind.ASR to 30, PrayerKind.MAGHRIB to 5))
        assertEquals(prayers.getValue(PrayerKind.ASR).plusMinutes(12), shown(PrayerKind.ASR, settings))
        assertEquals(prayers.getValue(PrayerKind.MAGHRIB).plusMinutes(5), shown(PrayerKind.MAGHRIB, settings))
        assertNull(shown(PrayerKind.ISHA, settings), "ni affiche ni délai")
    }

    @Test
    fun `ni Joumou'a, ni iqama avant l'adhan ou apres la priere suivante`() {
        val friday = LocalDate.of(2027, 1, 1)
        assertNull(shown(PrayerKind.DHUHR, settings(mapOf(PrayerKind.DHUHR to LocalTime.of(13, 30)), date = friday), friday))
        assertNull(shown(PrayerKind.ASR, settings(mapOf(PrayerKind.ASR to prayers.getValue(PrayerKind.ASR).minusMinutes(3)))))
        assertNull(shown(PrayerKind.ASR, settings(mapOf(PrayerKind.ASR to prayers.getValue(PrayerKind.MAGHRIB).plusMinutes(1)))))
    }

    @Test
    fun `calendrier d'une autre ville - iqama ignoree`() {
        val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
        val travelling = settings(mapOf(PrayerKind.ASR to LocalTime.of(15, 30))).copy(place = paris)
        assertNull(Iqama.of(SeliDay.times(sunday, paris, travelling)!!, PrayerKind.ASR, travelling))
    }

    @Test
    fun `texte enregistre - aller-retour, et lignes d'iqama inconnues d'une montre plus ancienne`() {
        val original = settings(mapOf(PrayerKind.FAJR to LocalTime.of(7, 18), PrayerKind.ISHA to LocalTime.of(19, 15))).timetable!!
        assertEquals(original, MosqueTimetable.decode(original.encode()))
        // Avant le 24/12, seule une ligne d'une date et six heures (sept cases) était lue ; les autres étaient ignorées.
        val (dayLines, otherLines) = original.encode().lines().drop(1).partition { it.split(';').size == 7 }
        assertEquals(1, dayLines.size)
        assertTrue(otherLines.all { it.startsWith("iqama;") })
    }
}
