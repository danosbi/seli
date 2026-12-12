package tech.bagaly.seli.core.timetable

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lecture d'un calendrier de mosquée (12/12). Les affiches sont simulées : un calendrier « mosquée » (France 12° avec
 * des décalages) écrit en morceaux de texte placés comme les rendrait la lecture d'une photo, avec ses pièges.
 */
class TimetableReaderTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val jan = YearMonth.of(2027, 1)
    private val mosque = CalcSettings(method = Method.MF12, adjustments = mapOf(PrayerKind.FAJR to -4, PrayerKind.DHUHR to 5, PrayerKind.MAGHRIB to 3))
    /** Ce que Seli calcule par défaut pour l'utilisateur (MWL) : la lecture doit quand même reconnaître les colonnes. */
    private val user = CalcSettings(method = Method.MWL)

    private fun mosqueTimes(month: YearMonth = jan): Map<Int, Map<PrayerKind, LocalTime>> = (1..month.lengthOfMonth()).associateWith { d ->
        val day = PrayerCalculator.compute(month.atDay(d), niort, mosque)!!
        PrayerKind.entries.associateWith { day[it].instant.atZone(niort.zoneId).toLocalTime().withSecond(0).withNano(0) }
    }

    private fun hhmm(t: LocalTime, twelve: Boolean = false): String {
        val h = if (twelve && t.hour > 12) t.hour - 12 else t.hour
        return "%02d:%02d".format(h, t.minute)
    }

    /**
     * Une affiche : titre, en-têtes, puis une ligne par jour (« Ven 1 », imsak, Fajr, iqama du Fajr, Chourouq, Dhohr,
     * Asr, Maghrib, Icha, iqama de l'Icha), petit flou de position, morceaux mélangés.
     */
    private fun poster(
        times: Map<Int, Map<PrayerKind, LocalTime>>,
        twelveHour: Boolean = false,
        rightToLeft: Boolean = false,
        withSunrise: Boolean = true,
        withHeaders: Boolean = true,
        damage: (Int, PrayerKind, String) -> String? = { _, _, s -> s },
    ): List<TextBox> {
        val rnd = Random(7)
        val boxes = mutableListOf(TextBox("Horaires de prière — Janvier 2027", 100, 10, 700, 40), TextBox("Mosquée", 300, 50, 420, 70))
        val headers = listOf("Jour", "Imsak", "Fajr", "Iqama", "Chourouq", "Dhohr", "Asr", "Maghrib", "Icha", "Iqama")
            .filter { withSunrise || it != "Chourouq" }.let { if (rightToLeft) it.reversed() else it }
        if (withHeaders) headers.forEachIndexed { i, h -> boxes += TextBox(h, 20 + i * 80, 90, 80 + i * 80, 110) }
        for ((d, t) in times) {
            val y = 120 + d * 30 + rnd.nextInt(-3, 4)
            val cells = mutableListOf<String?>("Ven $d")
            cells += hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(10))
            cells += damage(d, PrayerKind.FAJR, hhmm(t.getValue(PrayerKind.FAJR)))
            cells += hhmm(t.getValue(PrayerKind.FAJR).plusMinutes(20))
            if (withSunrise) cells += damage(d, PrayerKind.SUNRISE, hhmm(t.getValue(PrayerKind.SUNRISE)))
            for (k in listOf(PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)) cells += damage(d, k, hhmm(t.getValue(k), twelveHour))
            cells += hhmm(t.getValue(PrayerKind.ISHA).plusMinutes(10), twelveHour)
            val ordered = if (rightToLeft) cells.reversed() else cells
            ordered.forEachIndexed { i, c -> if (c != null) boxes += TextBox(c, 20 + i * 80 + rnd.nextInt(-4, 5), y, 70 + i * 80, y + 18) }
        }
        return boxes.shuffled(rnd)
    }

    private fun assertAllRead(scan: TimetableScan, expected: Map<Int, Map<PrayerKind, LocalTime>>, kinds: List<PrayerKind> = PrayerKind.entries) {
        for ((d, t) in expected) for (k in kinds) assertEquals(t[k], scan.days[d]?.get(k), "jour $d, $k")
    }

    @Test
    fun `affiche ordinaire - colonnes en trop ecartees, toutes les heures lues`() {
        val expected = mosqueTimes()
        val scan = TimetableReader.read(poster(expected), jan, niort, user)
        assertNotNull(scan)
        assertAllRead(scan, expected)
        assertEquals(31, scan.completeDays)
        assertEquals(emptySet(), scan.doubtful)
        assertEquals(Month.JANUARY, scan.monthHint)
    }

    @Test
    fun `heures de l'apres-midi sur 12 h`() {
        val expected = mosqueTimes()
        assertAllRead(TimetableReader.read(poster(expected, twelveHour = true), jan, niort, user)!!, expected)
    }

    @Test
    fun `affiche de droite a gauche`() {
        val expected = mosqueTimes()
        assertAllRead(TimetableReader.read(poster(expected, rightToLeft = true), jan, niort, user)!!, expected)
    }

    @Test
    fun `sans Chourouq - les cinq prieres lues, le Chourouq laisse vide`() {
        val expected = mosqueTimes()
        val scan = TimetableReader.read(poster(expected, withSunrise = false), jan, niort, user)!!
        assertAllRead(scan, expected, PrayerKind.entries.filter { it.isPrayer })
        assertTrue(scan.days.values.none { PrayerKind.SUNRISE in it })
    }

    @Test
    fun `case illisible laissee vide, case aberrante marquee douteuse - rien d'invente`() {
        val expected = mosqueTimes()
        val scan = TimetableReader.read(poster(expected, damage = { d, k, s ->
            when {
                d == 12 && k == PrayerKind.ASR -> null // illisible
                d == 7 && k == PrayerKind.ISHA -> "19:13" // mal lu (les voisins vers 19:00)
                else -> s
            }
        }), jan, niort, user)!!
        assertNull(scan.days[12]?.get(PrayerKind.ASR))
        assertEquals(LocalTime.of(19, 13), scan.days[7]?.get(PrayerKind.ISHA))
        assertTrue((7 to PrayerKind.ISHA) in scan.doubtful, "${scan.doubtful}")
        assertEquals(30, scan.completeDays)
    }

    @Test
    fun `sans en-tetes - colonnes reconnues par le calcul quand il est proche de la mosquee`() {
        val expected = mosqueTimes()
        // L'utilisateur a déjà la méthode de sa mosquée : l'adhan colle mieux que l'imsak et l'iqama.
        val scan = TimetableReader.read(poster(expected, withHeaders = false), jan, niort, CalcSettings(method = Method.MF12))!!
        assertAllRead(scan, expected)
    }

    @Test
    fun `tableur CSV - meme lecture`() {
        val expected = mosqueTimes()
        val csv = buildString {
            appendLine("Date;Fajr;Chourouq;Dhohr;Asr;Maghrib;Icha")
            for ((d, t) in expected) appendLine("$d/01/2027;" + PrayerKind.entries.joinToString(";") { hhmm(t.getValue(it)) })
        }
        // « 1/01/2027 » n'est pas un numéro de jour seul : les lignes sont prises dans l'ordre (31 lignes, 31 jours).
        val scan = TimetableReader.read(TimetableReader.boxesFromText(csv), jan, niort, user)!!
        assertAllRead(scan, expected)
    }

    @Test
    fun `page sans tableau - rien`() {
        assertNull(TimetableReader.read(listOf(TextBox("Bienvenue à la mosquée", 0, 0, 300, 20), TextBox("12:30", 0, 40, 50, 60)), jan, niort, user))
    }
}
