package tech.bagaly.seli.core.timetable

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import java.time.LocalDate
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

    /** Jour de la semaine abrégé, comme sur les affiches (« Ven »). */
    private fun weekday(d: LocalDate) = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")[d.dayOfWeek.ordinal]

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
            val cells = mutableListOf<String?>("${weekday(jan.atDay(d))} $d")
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
        // « 1/01/2027 » est une date complète, année comprise.
        val scan = TimetableReader.read(TimetableReader.boxesFromText(csv), jan, niort, user)!!
        assertAllRead(scan, expected)
    }

    @Test
    fun `page sans tableau - rien`() {
        assertNull(TimetableReader.read(listOf(TextBox("Bienvenue à la mosquée", 0, 0, 300, 20), TextBox("12:30", 0, 40, 50, 60)), jan, niort, user))
    }

    /** Heures « mosquée » de dates quelconques. */
    private fun mosqueTimesOf(dates: List<LocalDate>, calc: CalcSettings = mosque): Map<LocalDate, Map<PrayerKind, LocalTime>> = dates.associateWith { d ->
        val day = PrayerCalculator.compute(d, niort, calc)!!
        PrayerKind.entries.associateWith { day[it].instant.atZone(niort.zoneId).toLocalTime().withSecond(0).withNano(0) }
    }

    /** Une ligne par date : [first] colonnes de texte, puis les six heures. */
    private fun rowsOf(times: Map<LocalDate, Map<PrayerKind, LocalTime>>, first: (Int, LocalDate) -> List<String>, before: (Map<PrayerKind, LocalTime>) -> List<String> = { emptyList() }): List<TextBox> {
        val boxes = mutableListOf<TextBox>()
        times.toSortedMap().entries.forEachIndexed { row, (date, t) ->
            val y = 120 + row * 30
            val cells = first(row, date) + before(t) + PrayerKind.entries.map { hhmm(t.getValue(it)) }
            cells.forEachIndexed { i, c -> boxes += TextBox(c, 20 + i * 80, y, 70 + i * 80, y + 18) }
        }
        return boxes.shuffled(Random(3))
    }

    private val ramadan = (0L until 30L).map { LocalDate.of(2027, 2, 8).plusDays(it) } // 8 février → 9 mars 2027

    private fun assertMonths(scans: List<TimetableScan>, expected: Map<LocalDate, Map<PrayerKind, LocalTime>>) {
        assertEquals(listOf(YearMonth.of(2027, 2), YearMonth.of(2027, 3)), scans.map { it.month })
        for ((date, t) in expected) {
            val scan = scans.single { it.month == YearMonth.from(date) }
            for (k in PrayerKind.entries) assertEquals(t[k], scan.days[date.dayOfMonth]?.get(k), "$date, $k")
        }
        assertEquals(30, scans.sumOf { it.days.size })
    }

    @Test
    fun `affiche de Ramadan a cheval sur deux mois - jour du Ramadan et jour du mois, le bon est choisi`() {
        val expected = mosqueTimesOf(ramadan)
        // « 1 | 8 | heures… » : le jour du Ramadan d'abord, puis le jour du mois (revue du 12/12 : le jour du Ramadan
        // était pris pour le jour du mois, et mars écrasait février).
        val boxes = rowsOf(expected, { row, date -> listOf("${row + 1}", "${date.dayOfMonth}") })
        assertMonths(TimetableReader.readAll(boxes, YearMonth.of(2027, 2), niort, user), expected)
    }

    @Test
    fun `dates completes - jour et mois lus`() {
        val expected = mosqueTimesOf(ramadan)
        val boxes = rowsOf(expected, { row, date -> listOf("${row + 1}", "%02d/%02d".format(date.dayOfMonth, date.monthValue)) })
        assertMonths(TimetableReader.readAll(boxes, YearMonth.of(2027, 2), niort, user), expected)
    }

    @Test
    fun `Icha apres minuit - lue comme telle, pas prise pour 12 h`() {
        val june = (1..30).map { LocalDate.of(2027, 6, it) }
        val calc = CalcSettings(method = Method.MF12)
        val late = calc.copy(adjustments = mapOf(PrayerKind.ISHA to 30))
        val expected = mosqueTimesOf(june, late)
        assertTrue(expected.values.any { it.getValue(PrayerKind.ISHA) < LocalTime.of(3, 0) }, "au moins une Icha après minuit")
        assertTrue(mosqueTimesOf(june, calc).values.any { it.getValue(PrayerKind.ISHA) > LocalTime.of(23, 0) }, "calcul juste avant minuit")
        val scan = TimetableReader.read(rowsOf(expected, { _, d -> listOf("${d.dayOfMonth}") }), YearMonth.of(2027, 6), niort, calc)!!
        for ((date, t) in expected) assertEquals(t[PrayerKind.ISHA], scan.days[date.dayOfMonth]?.get(PrayerKind.ISHA), "$date")
        assertTrue(scan.doubtful.none { it.second == PrayerKind.ISHA }, "${scan.doubtful}")
    }

    @Test
    fun `sans en-tetes - iqama plus proche du calcul ecartee, l'adhan garde`() {
        val expected = mosqueTimes()
        // La mosquée appelle 10 min avant le calcul de l'utilisateur ; son iqama (+10) tombe pile sur le calcul.
        val user = mosque.copy(adjustments = mosque.adjustments + (PrayerKind.ISHA to 10))
        val scan = TimetableReader.read(poster(expected, withHeaders = false), jan, niort, user)!!
        assertAllRead(scan, expected, listOf(PrayerKind.ISHA))
        assertTrue(scan.doubtful.none { it.second == PrayerKind.FAJR }, "Fajr entre imsak et iqama : pas de doute")
    }

    @Test
    fun `sans en-tetes - Fajr avec une seule colonne voisine a ecart constant - a verifier`() {
        val expected = mosqueTimesOf((1..31).map { jan.atDay(it) })
        // « jour | imsak | Fajr | … » : l'imsak (Fajr − 10) seul à côté du Fajr.
        val boxes = rowsOf(expected, { _, d -> listOf("${d.dayOfMonth}") }, before = { t -> listOf(hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(10))) })
        val scan = TimetableReader.read(boxes, jan, niort, CalcSettings(method = Method.MF12))!!
        assertTrue(scan.doubtful.count { it.second == PrayerKind.FAJR } >= 28, "${scan.doubtful}")
    }

    // Revue du 12/12 (2e tour) : une seule date mal lue ne doit ni décaler ni perdre d'autres jours.

    private val january = (1..31).map { jan.atDay(it) }

    /** Toutes les heures justes, sauf les jours de [missing] (laissés vides) ; aucun autre mois. */
    private fun assertJanuary(scans: List<TimetableScan>, expected: Map<LocalDate, Map<PrayerKind, LocalTime>>, missing: Set<Int> = emptySet()) {
        assertEquals(listOf(jan), scans.map { it.month }, "aucun mois fantôme")
        for ((date, t) in expected) {
            if (date.dayOfMonth in missing) continue
            for (k in PrayerKind.entries) assertEquals(t[k], scans[0].days[date.dayOfMonth]?.get(k), "$date, $k")
        }
        for (d in missing) assertNull(scans[0].days[d], "jour $d")
    }

    @Test
    fun `jour mal lu - 3O, 31 ou 18 pour 13 - ligne datee par ses voisines, rien de perdu ni de decale`() {
        val expected = mosqueTimesOf(january)
        for ((day, misread) in listOf(30 to "3O", 13 to "31", 13 to "18", 1 to "7")) {
            val boxes = rowsOf(expected, { _, d -> listOf(weekday(d), if (d.dayOfMonth == day) misread else "${d.dayOfMonth}") })
            // Le 1er n'a pas de voisine avant lui : il reste vide plutôt que d'être deviné.
            assertJanuary(TimetableReader.readAll(boxes, jan, niort, user), expected, if (day == 1) setOf(1) else emptySet())
        }
    }

    @Test
    fun `affiche de deux mois sans les dernieres lignes du premier - le second mois est lu`() {
        val gone = setOf(LocalDate.of(2027, 2, 27), LocalDate.of(2027, 2, 28))
        val expected = mosqueTimesOf(ramadan).filterKeys { it !in gone }
        val scans = TimetableReader.readAll(rowsOf(expected, { _, d -> listOf("${d.dayOfMonth}") }), YearMonth.of(2027, 2), niort, user)
        assertEquals(listOf(YearMonth.of(2027, 2), YearMonth.of(2027, 3)), scans.map { it.month })
        for ((date, t) in expected) assertEquals(t[PrayerKind.FAJR], scans.single { it.month == YearMonth.from(date) }.days[date.dayOfMonth]?.get(PrayerKind.FAJR), "$date")
    }

    @Test
    fun `date complete mal lue - pas de mois fantome, le jour est garde`() {
        val expected = mosqueTimesOf(ramadan)
        val boxes = rowsOf(expected, { _, d -> listOf(if (d == LocalDate.of(2027, 2, 18)) "18/07" else "%02d/%02d".format(d.dayOfMonth, d.monthValue)) })
        assertMonths(TimetableReader.readAll(boxes, YearMonth.of(2027, 2), niort, user), expected)
    }

    @Test
    fun `dates avec des points, ou date hegirienne ecrite avant la date gregorienne`() {
        val expected = mosqueTimesOf(ramadan)
        assertMonths(TimetableReader.readAll(rowsOf(expected, { _, d -> listOf("%02d.%02d.2027".format(d.dayOfMonth, d.monthValue)) }), YearMonth.of(2027, 2), niort, user), expected)
        val hijriFirst = rowsOf(expected, { row, d -> listOf("%02d/09".format(row + 1), "%02d/%02d".format(d.dayOfMonth, d.monthValue)) })
        assertMonths(TimetableReader.readAll(hijriFirst, YearMonth.of(2027, 2), niort, user), expected)
    }

    @Test
    fun `sans en-tetes - coucher du soleil juste avant le Maghrib - cases a verifier`() {
        val expected = mosqueTimesOf(january)
        val boxes = rowsOf(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
            listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR).map { hhmm(t.getValue(it)) } +
                hhmm(t.getValue(PrayerKind.MAGHRIB).minusMinutes(4)) + listOf(PrayerKind.MAGHRIB, PrayerKind.ISHA).map { hhmm(t.getValue(it)) }
        })
        val scan = TimetableReader.readAll(boxes, jan, niort, mosque).single()
        assertTrue(scan.doubtful.count { it.second == PrayerKind.MAGHRIB } >= 28, "${scan.doubtful}")
    }

    @Test
    fun `nom centre sur deux colonnes - n'etiquette ni l'heure ni la jama'a`() {
        val expected = mosqueTimesOf(january)
        val boxes = rowsOf(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t -> listOf(hhmm(t.getValue(PrayerKind.FAJR).plusMinutes(20))) }).toMutableList()
        // Centres des colonnes : jour 45, Jamaat du Fajr 125, Fajr 205, Chourouq 285… « Fajr » centré sur les deux
        // premières colonnes d'heures, « Jamaat » au-dessus de la sienne.
        boxes += TextBox("Fajr", 140, 60, 190, 78)
        boxes += listOf("Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha").mapIndexed { i, h -> TextBox(h, 260 + i * 80, 60, 310 + i * 80, 78) }
        boxes += TextBox("Jamaat", 100, 90, 150, 108)
        val scan = TimetableReader.readAll(boxes, jan, niort, user).single()
        for ((date, t) in expected) assertEquals(t[PrayerKind.FAJR], scan.days[date.dayOfMonth]?.get(PrayerKind.FAJR), "$date")
    }

    // Revue du 12/12 (3e tour) : aucune heure fausse sans doute signalé, dans des cas difficiles.

    /** Toute case lue est juste, ou marquée douteuse ; renvoie le nombre de cases justes. */
    private fun assertNoSilentError(scans: List<TimetableScan>, expected: Map<LocalDate, Map<PrayerKind, LocalTime>>): Int {
        var right = 0
        for (scan in scans) for ((d, t) in scan.days) for ((k, v) in t) {
            val date = scan.month.atDay(d)
            if (expected[date]?.get(k) == v) right++
            else assertTrue((d to k) in scan.doubtful, "$date $k lu $v, attendu ${expected[date]?.get(k)}, sans doute")
        }
        return right
    }

    /**
     * Une affiche en grille : [first] colonnes de texte, puis [cells] heures par jour ; lignes espacées de [pitch] px,
     * page tournée de [degrees] (photo penchée), en-têtes [headers] au-dessus des heures.
     */
    private fun grid(
        times: Map<LocalDate, Map<PrayerKind, LocalTime>>,
        first: (Int, LocalDate) -> List<String>,
        cells: (Map<PrayerKind, LocalTime>) -> List<String> = { t -> PrayerKind.entries.map { hhmm(t.getValue(it)) } },
        headers: List<String> = emptyList(),
        pitch: Int = 30,
        degrees: Double = 0.0,
        skip: (LocalDate) -> Boolean = { false },
    ): List<TextBox> {
        val a = Math.toRadians(degrees)
        fun box(text: String, x: Int, y: Int): TextBox {
            val cx = x + 25.0
            val cy = y + 9.0
            val rx = (cx * Math.cos(a) - cy * Math.sin(a)).toInt()
            val ry = (cx * Math.sin(a) + cy * Math.cos(a)).toInt()
            return TextBox(text, rx - 25, ry - 9, rx + 25, ry + 9)
        }
        val boxes = mutableListOf<TextBox>()
        val lead = first(0, times.keys.first()).size
        headers.forEachIndexed { i, h -> boxes += box(h, 20 + (lead + i) * 80, 80) }
        times.toSortedMap().entries.forEachIndexed { row, (date, t) ->
            val y = 120 + row * pitch
            val line = first(row, date) + cells(t)
            line.forEachIndexed { i, c -> if (!(skip(date) && i >= lead + 3)) boxes += box(c, 20 + i * 80, y) }
        }
        return boxes.shuffled(Random(5))
    }

    private val names = listOf("Fajr", "Chourouq", "Dhohr", "Asr", "Maghrib", "Icha")

    @Test
    fun `photo penchee sur un tableau serre - aucune heure du jour voisin sans doute`() {
        val expected = mosqueTimesOf(january)
        for (deg in listOf(1.0, 1.8, 2.4, 2.8, -2.0)) {
            val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, headers = names, pitch = 22, degrees = deg), jan, niort, user)
            val right = assertNoSilentError(scans, expected)
            assertTrue(right >= 31 * 6 * 0.9, "$deg° : $right cases justes")
        }
    }

    @Test
    fun `colonne du jour hegirien a cote du jour du mois, en ete - pas de dates fausses sans doute`() {
        for ((ym, calc) in listOf(YearMonth.of(2027, 7) to user, YearMonth.of(2027, 6) to CalcSettings(method = Method.MF12), YearMonth.of(2027, 12) to user)) {
            val dates = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
            val expected = mosqueTimesOf(dates)
            val boxes = grid(expected, { _, d -> listOf("${(d.dayOfMonth + 24) % 30 + 1}", "${d.dayOfMonth}") })
            assertNoSilentError(TimetableReader.readAll(boxes, ym, niort, calc), expected)
        }
    }

    @Test
    fun `mois propose decale d'un mois - le bon mois est lu, ou tout est a verifier`() {
        val expected = mosqueTimesOf(january)
        val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth}") }), YearMonth.of(2026, 12), niort, user)
        assertNoSilentError(scans, expected)
        assertEquals(listOf(jan), scans.map { it.month })
        // Mois choisi par l'utilisateur : il est gardé (relecture après correction du mois).
        assertEquals(listOf(YearMonth.of(2026, 12)), TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth}") }), YearMonth.of(2026, 12), niort, user, nearby = false).map { it.month })
    }

    @Test
    fun `sans numeros de jour, une ligne illisible - rien n'est decale en silence`() {
        val expected = mosqueTimesOf(january)
        val boxes = grid(expected, { _, _ -> emptyList() }, skip = { it.dayOfMonth == 12 }) +
            listOf("Iqama", "06:45", "13:30", "15:30", "17:50", "19:30").mapIndexed { i, c -> TextBox(c, 20 + i * 80, 1200, 70 + i * 80, 1218) }
        assertNoSilentError(TimetableReader.readAll(boxes, jan, niort, user), expected)
    }

    @Test
    fun `bloc des adhans puis bloc des iqamas, sans en-tetes - l'iqama n'est pas prise en silence`() {
        for (ym in listOf(jan, YearMonth.of(2027, 12))) {
            val expected = mosqueTimesOf((1..ym.lengthOfMonth()).map { ym.atDay(it) })
            val iqama = mapOf(PrayerKind.FAJR to 20L, PrayerKind.DHUHR to 10L, PrayerKind.ASR to 10L, PrayerKind.MAGHRIB to 5L, PrayerKind.ISHA to 10L)
            val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
                PrayerKind.entries.map { hhmm(t.getValue(it)) } + iqama.map { (k, m) -> hhmm(t.getValue(k).plusMinutes(m)) }
            })
            assertNoSilentError(TimetableReader.readAll(boxes, ym, niort, user), expected)
        }
    }

    @Test
    fun `CSV d'une annee - l'annee ecrite est lue, tous les mois`() {
        val dates = (0L until 400L).map { LocalDate.of(2027, 1, 1).plusDays(it) }
        val expected = mosqueTimesOf(dates)
        val csv = buildString {
            appendLine("Date;Fajr;Chourouq;Dhohr;Asr;Maghrib;Icha")
            for ((d, t) in expected) appendLine("%02d/%02d/%d;".format(d.dayOfMonth, d.monthValue, d.year) + PrayerKind.entries.joinToString(";") { hhmm(t.getValue(it)) })
        }
        val scans = TimetableReader.readAll(TimetableReader.boxesFromText(csv), jan, niort, user)
        assertNoSilentError(scans, expected)
        assertEquals(14, scans.size)
        assertEquals(400, scans.sumOf { it.days.size })
    }

    @Test
    fun `dates 18_02_ et 18_02_27, jour ecrit en entier - lus`() {
        val expected = mosqueTimesOf(ramadan)
        for (format in listOf("%02d.%02d.", "%02d.%02d.27")) {
            val boxes = rowsOf(expected, { _, d -> listOf(format.format(d.dayOfMonth, d.monthValue)) })
            assertMonths(TimetableReader.readAll(boxes, YearMonth.of(2027, 2), niort, user), expected)
        }
        val days = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
        val scan = TimetableReader.readAll(rowsOf(mosqueTimesOf(january), { _, d -> listOf("${days[d.dayOfWeek.ordinal]} ${d.dayOfMonth}") }), jan, niort, user).single()
        assertEquals(31, scan.days.size)
    }

    @Test
    fun `Icha fixee a 20 h toute l'annee, sans en-tetes - lue`() {
        val expected = mosqueTimesOf(january).mapValues { (_, t) -> t + (PrayerKind.ISHA to LocalTime.of(20, 0)) }
        val scan = TimetableReader.readAll(rowsOf(expected, { _, d -> listOf("${d.dayOfMonth}") }), jan, niort, CalcSettings(method = Method.MF12)).single()
        assertNoSilentError(listOf(scan), expected)
        assertEquals(31, scan.days.count { it.value[PrayerKind.ISHA] == LocalTime.of(20, 0) })
    }

    @Test
    fun `affiche ordinaire de Lille en ete - pas de doutes a tort dus aux sauts du calcul`() {
        val lille = Place(50.6292, 3.0573, ZoneId.of("Europe/Paris"), "Lille", "FR")
        for (ym in listOf(YearMonth.of(2027, 5), YearMonth.of(2027, 7))) {
            val expected = (1..ym.lengthOfMonth()).associate { d ->
                val day = PrayerCalculator.compute(ym.atDay(d), lille, mosque)!!
                ym.atDay(d) to PrayerKind.entries.associateWith { day[it].instant.atZone(lille.zoneId).toLocalTime().withSecond(0).withNano(0) }
            }
            val scan = TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, headers = names), ym, lille, user).single()
            assertEquals(31 * 6, assertNoSilentError(listOf(scan), expected))
            assertTrue(scan.doubtful.size <= 3, "$ym : ${scan.doubtful.size} doutes ${scan.doubtful.sortedBy { it.first }}")
        }
    }

    // Revue du 12/12 (4e tour) : régressions du 3e tour et cas d'affiches réelles.

    private fun timesAt(place: Place, dates: List<LocalDate>, calc: CalcSettings = mosque): Map<LocalDate, Map<PrayerKind, LocalTime>> = dates.associateWith { d ->
        val day = PrayerCalculator.compute(d, place, calc)!!
        PrayerKind.entries.associateWith { day[it].instant.atZone(place.zoneId).toLocalTime().withSecond(0).withNano(0) }
    }

    private fun monthDates(ym: YearMonth) = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
    private val lille = Place(50.6292, 3.0573, ZoneId.of("Europe/Paris"), "Lille", "FR")

    @Test
    fun `affiche de juin sans en-tetes - pas lue comme juillet sans doute`() {
        for (ym in listOf(YearMonth.of(2027, 6), YearMonth.of(2027, 5), YearMonth.of(2027, 7))) {
            val expected = mosqueTimesOf(monthDates(ym))
            val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth}") }), ym, niort, user)
            assertNoSilentError(scans, expected)
        }
    }

    @Test
    fun `colonne du jour hegirien decalee d'un ou deux jours - ecartee, les dates sont justes`() {
        for (ym in listOf(YearMonth.of(2027, 12), YearMonth.of(2027, 7), YearMonth.of(2028, 3))) for (shift in listOf(-1L, 0L, 1L, 2L)) {
            val expected = mosqueTimesOf(monthDates(ym))
            val hijri = { d: LocalDate -> java.time.chrono.HijrahDate.from(d.plusDays(shift)).get(java.time.temporal.ChronoField.DAY_OF_MONTH) }
            val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf("${hijri(d)}", "${d.dayOfMonth}") }), ym, niort, user)
            val right = assertNoSilentError(scans, expected)
            assertTrue(right >= expected.size * 6 * 0.9, "$ym, décalage $shift : $right cases justes")
        }
    }

    @Test
    fun `Ramadan a Bamako a cheval sur deux mois - jour du Ramadan puis jj_mm`() {
        val bamako = Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako"), "Bamako", "ML")
        val calc = CalcSettings(method = Method.MWL)
        for (start in listOf(LocalDate.of(2030, 12, 26), LocalDate.of(2028, 1, 28))) {
            val expected = timesAt(bamako, (0L until 30L).map { start.plusDays(it) }, calc)
            val boxes = grid(expected, { row, d -> listOf("${row + 1}", "%02d/%02d".format(d.dayOfMonth, d.monthValue)) }, headers = names)
            val scans = TimetableReader.readAll(boxes, YearMonth.from(start), bamako, calc)
            assertEquals(30 * 6, assertNoSilentError(scans, expected), "$start")
            assertEquals(listOf(YearMonth.from(start), YearMonth.from(start).plusMonths(1)), scans.map { it.month })
        }
    }

    @Test
    fun `Lille en ete sans en-tetes - iqama par paliers ou imsak a 18 degres pas pris pour le Fajr en silence`() {
        for (ym in listOf(YearMonth.of(2027, 6), YearMonth.of(2027, 7))) {
            val expected = timesAt(lille, monthDates(ym))
            val strict = timesAt(lille, monthDates(ym), CalcSettings(method = Method.MWL))
            // Iqama du Fajr par semaine : la plus tardive de la semaine + 15 min, arrondie au quart d'heure.
            val steps = expected.mapValues { (d, _) ->
                val week = expected.filterKeys { (it.dayOfMonth - 1) / 7 == (d.dayOfMonth - 1) / 7 }.values.maxOf { it.getValue(PrayerKind.FAJR) }.plusMinutes(15)
                week.withMinute(0).plusMinutes(((week.minute + 14) / 15 * 15).toLong())
            }
            val withSteps = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
                val d = expected.entries.first { it.value === t }.key
                listOf(hhmm(t.getValue(PrayerKind.FAJR)), hhmm(steps.getValue(d))) + PrayerKind.entries.drop(1).map { hhmm(t.getValue(it)) }
            })
            assertNoSilentError(TimetableReader.readAll(withSteps, ym, lille, user), expected)
            val withImsak = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
                val d = expected.entries.first { it.value === t }.key
                listOf(hhmm(strict.getValue(d).getValue(PrayerKind.FAJR))) + PrayerKind.entries.map { hhmm(t.getValue(it)) }
            })
            assertNoSilentError(TimetableReader.readAll(withImsak, ym, lille, user), expected)
        }
    }

    @Test
    fun `photo penchee d'une page haute - colonnes pas melangees en bas`() {
        val expected = mosqueTimesOf(january)
        for ((deg, pitch) in listOf(3.0 to 30, 4.0 to 30, 5.0 to 30, -3.0 to 30, 2.5 to 36)) {
            val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, headers = names, pitch = pitch, degrees = deg), jan, niort, user)
            val right = assertNoSilentError(scans, expected)
            assertTrue(right >= 31 * 6 * 0.9, "$deg°, $pitch px : $right cases justes")
        }
    }

    @Test
    fun `dates avec le nom du mois - 1 mars, 1 Mar, Wed 3 Mar - lues`() {
        val march = YearMonth.of(2027, 3)
        val expected = mosqueTimesOf(monthDates(march))
        val en = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        for (format in listOf<(LocalDate) -> String>({ "${it.dayOfMonth} mars" }, { "${it.dayOfMonth} Mar" }, { "${en[it.dayOfWeek.ordinal]} ${it.dayOfMonth} Mar" }, { "${it.dayOfMonth} mars 2027" })) {
            val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf(format(d)) }), march, niort, user)
            assertEquals(31 * 6, assertNoSilentError(scans, expected), format(march.atDay(1)))
            assertEquals(listOf(march), scans.map { it.month })
        }
        // Affiché sur une page de février : le mois écrit l'emporte.
        val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth} mars") }), YearMonth.of(2027, 2), niort, user)
        assertEquals(listOf(march), scans.map { it.month })
    }

    @Test
    fun `colonne de notes - Mon cours n'est pas un lundi`() {
        val expected = mosqueTimesOf(january)
        val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t -> PrayerKind.entries.map { hhmm(t.getValue(it)) } + "Mon cours" }, headers = names)
        val scan = TimetableReader.readAll(boxes, jan, niort, user).single()
        assertEquals(31 * 6, assertNoSilentError(listOf(scan), expected))
        assertTrue(scan.doubtful.size <= 3, "${scan.doubtful}")
    }

    @Test
    fun `Dakar en decembre - imsak, Fajr, iqama, puis les autres, sans en-tetes`() {
        val dakar = Place(14.7167, -17.4677, ZoneId.of("Africa/Dakar"), "Dakar", "SN")
        val dec = YearMonth.of(2027, 12)
        val expected = timesAt(dakar, monthDates(dec), CalcSettings(method = Method.MWL))
        val boxes = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, { t ->
            listOf(hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(10)), hhmm(t.getValue(PrayerKind.FAJR)), hhmm(t.getValue(PrayerKind.FAJR).plusMinutes(30))) +
                PrayerKind.entries.drop(1).map { hhmm(t.getValue(it)) } + hhmm(t.getValue(PrayerKind.ISHA).plusMinutes(15))
        })
        assertNoSilentError(TimetableReader.readAll(boxes, dec, dakar, user), expected)
    }

    @Test
    fun `erreurs de 5 min sur l'affiche, isolees ou deux jours de suite - a verifier`() {
        val expected = mosqueTimesOf(january)
        val wrong = mapOf((10 to PrayerKind.ASR) to 5L, (20 to PrayerKind.FAJR) to -5L, (14 to PrayerKind.MAGHRIB) to 5L, (15 to PrayerKind.MAGHRIB) to 5L, (25 to PrayerKind.DHUHR) to -5L)
        val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
            val d = expected.entries.first { it.value === t }.key.dayOfMonth
            PrayerKind.entries.map { k -> hhmm(t.getValue(k).plusMinutes(wrong[d to k] ?: 0L)) }
        }, headers = names)
        val scan = TimetableReader.readAll(boxes, jan, niort, user).single()
        for ((cell, _) in wrong) assertTrue(cell in scan.doubtful, "$cell pas à vérifier : ${scan.doubtful}")
    }

    @Test
    fun `CSV d'une annee scolaire sans l'annee - les mois de part et d'autre de janvier`() {
        val dates = (0L until 365L).map { LocalDate.of(2026, 9, 1).plusDays(it) }
        val expected = mosqueTimesOf(dates)
        val csv = buildString {
            appendLine("Date;Fajr;Chourouq;Dhohr;Asr;Maghrib;Icha")
            for ((d, t) in expected) appendLine("%02d/%02d;".format(d.dayOfMonth, d.monthValue) + PrayerKind.entries.joinToString(";") { hhmm(t.getValue(it)) })
        }
        val scans = TimetableReader.readAll(TimetableReader.boxesFromText(csv), jan, niort, user)
        assertNoSilentError(scans, expected)
        assertEquals((0L until 12L).map { YearMonth.of(2026, 9).plusMonths(it) }, scans.map { it.month })
        assertEquals(365, scans.sumOf { it.days.size })
    }
}
