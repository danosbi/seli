package tech.bagaly.seli.core.timetable

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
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

    // Imsak de l'affiche (décision de Daouda du 14/12) : proposé seulement quand on est sûr de la colonne.

    @Test
    fun `imsak - colonne nommee, ecart constant au Fajr`() {
        val scan = TimetableReader.read(poster(mosqueTimes()), jan, niort, user)!!
        assertEquals(10, scan.imsak)
    }

    @Test
    fun `imsak - sans en-tetes, entre l'imsak et l'iqama autour du Fajr`() {
        val scan = TimetableReader.read(poster(mosqueTimes(), withHeaders = false), jan, niort, mosque)!!
        assertEquals(10, scan.imsak)
    }

    @Test
    fun `imsak - une seule colonne voisine sans nom, pas propose`() {
        val expected = mosqueTimesOf((1..31).map { jan.atDay(it) })
        val boxes = rowsOf(expected, { _, d -> listOf("${d.dayOfMonth}") }, before = { t -> listOf(hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(10))) })
        assertNull(TimetableReader.read(boxes, jan, niort, CalcSettings(method = Method.MF12))!!.imsak)
    }

    @Test
    fun `imsak - pas de colonne, ou ecart qui change (imsak a angle), pas propose`() {
        val expected = mosqueTimesOf((1..31).map { jan.atDay(it) })
        assertNull(TimetableReader.read(grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t -> PrayerKind.entries.map { hhmm(t.getValue(it)) } }, headers = names), jan, niort, user)!!.imsak)
        // Écart de 8 à 18 min selon le jour.
        val drifting = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
            val d = expected.entries.first { it.value === t }.key.dayOfMonth
            listOf(hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(8L + d / 3))) + PrayerKind.entries.map { hhmm(t.getValue(it)) }
        }, headers = listOf("Imsak") + names)
        assertNull(TimetableReader.read(drifting, jan, niort, user)!!.imsak)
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

    // Revue du 12/12 (5e tour) : affiches lues mot à mot (comme ML Kit), perspective, deux niveaux d'en-têtes.

    private val birmingham = Place(52.4862, -1.8904, ZoneId.of("Europe/London"), "Birmingham", "GB")
    private val abidjan = Place(5.36, -4.0083, ZoneId.of("Africa/Abidjan"), "Abidjan", "CI")
    private val hanafi = CalcSettings(method = Method.MOONSIGHTING, asr = AsrSchool.HANAFI)

    /** Un morceau par mot, comme la lecture d'une photo (« Fajr Jamaat », « 1 Mar » en deux morceaux). */
    private fun words(boxes: List<TextBox>): List<TextBox> = boxes.flatMap { b ->
        val per = (b.right - b.left).toDouble() / b.text.length.coerceAtLeast(1)
        Regex("\\S+").findAll(b.text).map { m -> TextBox(m.value, b.left + (per * m.range.first).toInt(), b.top, b.left + (per * (m.range.last + 1)).toInt(), b.bottom) }.toList()
    }

    /** Photo prise d'en bas : largeur multipliée par 1 − [k] en haut et 1 + [k] en bas. */
    private fun keystone(boxes: List<TextBox>, k: Double): List<TextBox> {
        val ys = boxes.map { it.centerY }
        val mid = (ys.min() + ys.max()) / 2.0
        val half = (ys.max() - ys.min()) / 2.0
        val xc = boxes.map { it.centerX }.let { (it.min() + it.max()) / 2.0 }
        return boxes.map { b ->
            val f = 1 + k * (b.centerY - mid) / half
            val cx = xc + (b.centerX - xc) * f
            val hw = (b.right - b.left) / 2.0 * f
            TextBox(b.text, (cx - hw).toInt(), b.top, (cx + hw).toInt(), b.bottom)
        }
    }

    /** Jama'a arrondie au quart d'heure suivant, au moins [plus] minutes après l'adhan. */
    private fun jamaat(t: LocalTime, plus: Long) = t.plusMinutes(plus).let { it.withMinute(0).plusMinutes(((it.minute + 14) / 15 * 15).toLong()) }

    @Test
    fun `deux colonnes Asr nommees, utilisateur hanafite - la premiere n'est pas prise d'office`() {
        val june = monthDates(YearMonth.of(2027, 6))
        val expected = timesAt(birmingham, june, hanafi)
        val shafi = timesAt(birmingham, june, CalcSettings(method = Method.MOONSIGHTING))
        for ((first, second) in listOf("Asr Mithl 1" to "Asr Mithl 2", "Asr (Shafi)" to "Asr (Hanafi)", "Asr" to "Asr")) {
            val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
                val d = expected.entries.first { it.value === t }.key
                listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR).map { hhmm(t.getValue(it)) } + hhmm(shafi.getValue(d).getValue(PrayerKind.ASR)) +
                    listOf(PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA).map { hhmm(t.getValue(it)) }
            }, headers = listOf("Fajr", "Sunrise", "Zuhr", first, second, "Maghrib", "Isha"))
            // Avant : 30 Asr de Mithl 1 (17:36 pour 18:50) sans doute.
            assertNoSilentError(TimetableReader.readAll(words(boxes), YearMonth.of(2027, 6), birmingham, hanafi), expected)
        }
    }

    @Test
    fun `en-tetes sur deux niveaux, Begins et Jamaat - la jama'a de l'Asr n'est pas prise en silence`() {
        for (ym in listOf(YearMonth.of(2027, 6), YearMonth.of(2027, 1))) {
            val expected = timesAt(birmingham, monthDates(ym), CalcSettings(method = Method.MOONSIGHTING))
            val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
                listOf(hhmm(t.getValue(PrayerKind.FAJR)), hhmm(jamaat(t.getValue(PrayerKind.FAJR), 20)), hhmm(t.getValue(PrayerKind.SUNRISE)),
                    hhmm(t.getValue(PrayerKind.DHUHR)), hhmm(jamaat(t.getValue(PrayerKind.DHUHR), 15)), hhmm(t.getValue(PrayerKind.ASR)), hhmm(jamaat(t.getValue(PrayerKind.ASR), 45)),
                    hhmm(t.getValue(PrayerKind.MAGHRIB)), hhmm(t.getValue(PrayerKind.ISHA)), hhmm(jamaat(t.getValue(PrayerKind.ISHA), 15)))
            }, headers = listOf("Begins", "Jamaat", "Sunrise", "Begins", "Jamaat", "Begins", "Jamaat", "Maghrib", "Begins", "Jamaat"))
            // Noms centrés au-dessus de deux colonnes (« Fajr » au-dessus de « Begins | Jamaat »).
            val top = listOf("Fajr" to 0, "Zuhr" to 3, "Asr" to 5, "Isha" to 8).map { (n, i) -> TextBox(n, 20 + (1 + i) * 80 + 40, 50, 20 + (1 + i) * 80 + 90, 68) }
            for (page in listOf(boxes + top, boxes.filter { it.top > 100 })) {
                // Avant : 29 Asr de la jama'a (18:30 pour 17:36) sans doute, avec ou sans en-têtes.
                assertNoSilentError(TimetableReader.readAll(words(page), ym, birmingham, hanafi), expected)
            }
        }
    }

    @Test
    fun `colonne hegirienne jj_mm a cote du jour du mois - l'affiche de mars n'est pas lue comme septembre`() {
        val march = YearMonth.of(2027, 3)
        val expected = mosqueTimesOf(monthDates(march))
        val hijri = { d: LocalDate -> java.time.chrono.HijrahDate.from(d).let { "%02d/%02d".format(it.get(java.time.temporal.ChronoField.DAY_OF_MONTH), it.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)) } }
        val scans = TimetableReader.readAll(grid(expected, { _, d -> listOf("${d.dayOfMonth}", hijri(d)) }, headers = names), march, niort, user)
        // Avant : septembre et octobre 2026, 96 heures fausses sans doute.
        assertEquals(listOf(march), scans.map { it.month })
        assertEquals(31 * 6, assertNoSilentError(scans, expected))
        // Ramadan : « 1/9/1448 » n'est pas l'an 1448.
        val ramadanBoxes = grid(mosqueTimesOf(ramadan), { row, d -> listOf("${d.dayOfMonth}", "${row + 1}/9/1448") }, headers = names)
        assertMonths(TimetableReader.readAll(ramadanBoxes, YearMonth.of(2027, 2), niort, user), mosqueTimesOf(ramadan))
    }

    @Test
    fun `jours de la semaine pareils en fevrier et en mars - un mois faux n'est pas confirme`() {
        // Février et mars 2027 commencent un lundi : une affiche de mars proposée en janvier se lisait février, sans doute.
        val expected = mosqueTimesOf(monthDates(YearMonth.of(2027, 3)))
        val boxes = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, headers = names)
        assertNoSilentError(TimetableReader.readAll(words(boxes), YearMonth.of(2027, 1), niort, user), expected)
        val feb = mosqueTimesOf(monthDates(YearMonth.of(2027, 2)))
        assertNoSilentError(TimetableReader.readAll(words(grid(feb, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, headers = names)), YearMonth.of(2027, 4), niort, user), feb)
    }

    @Test
    fun `Ichraq a la place du Chourouq - pas pris pour le lever du soleil en silence`() {
        val expected = mosqueTimesOf(january).mapValues { (_, t) -> t - PrayerKind.SUNRISE }
        val boxes = grid(mosqueTimesOf(january), { _, d -> listOf("${d.dayOfMonth}") }, { t ->
            listOf(hhmm(t.getValue(PrayerKind.FAJR)), hhmm(t.getValue(PrayerKind.SUNRISE).plusMinutes(10))) +
                listOf(PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA).map { hhmm(t.getValue(it)) }
        }, headers = listOf("Fajr", "Ichraq", "Dhohr", "Asr", "Maghrib", "Icha"))
        // Avant : Chourouq lu 10 min trop tard, 31 jours sans doute, avec ou sans en-têtes.
        for (page in listOf(boxes, boxes.filter { it.top > 100 })) assertNoSilentError(TimetableReader.readAll(page, jan, niort, user), expected)
    }

    @Test
    fun `chiffres mal lus de 5 min (2 et 7, 3 et 8, 4 et 9), page penchee - a verifier`() {
        val swap = mapOf('2' to '7', '7' to '2', '3' to '8', '8' to '3', '4' to '9', '9' to '4', '5' to '6', '6' to '5')
        val dakar = Place(14.7167, -17.4677, ZoneId.of("Africa/Dakar"), "Dakar", "SN")
        for ((place, ym) in listOf(niort to jan, lille to YearMonth.of(2027, 6), dakar to YearMonth.of(2027, 3))) {
            val expected = timesAt(place, monthDates(ym), mosque)
            for (seed in 1..4) {
                val rnd = Random(seed * 31 + ym.monthValue)
                val read = expected.mapValues { (_, t) -> t.mapValues { (_, v) -> hhmm(v).let { s -> if (rnd.nextDouble() < 0.06) s.dropLast(1) + (swap[s.last()] ?: s.last()) else s } } }
                val boxes = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, { t ->
                    val d = expected.entries.first { it.value === t }.key
                    PrayerKind.entries.map { read.getValue(d).getValue(it) }
                }, headers = names, degrees = listOf(0.0, 1.5, -2.5, 2.0)[seed - 1])
                // Une erreur d'une minute (5 et 6) ne se voit pas : elle n'est pas comptée.
                for (scan in TimetableReader.readAll(words(boxes), ym, place, user)) for ((d, t) in scan.days) for ((k, v) in t) {
                    val e = expected.getValue(ym.atDay(d)).getValue(k)
                    val gap = Math.abs(v.toSecondOfDay() - e.toSecondOfDay()) / 60
                    assertTrue(gap <= 1 || (d to k) in scan.doubtful, "${place.name} $ym graine $seed : ${ym.atDay(d)} $k lu $v, attendu $e, sans doute")
                }
            }
        }
    }

    @Test
    fun `Abidjan - deux mois voisins presque pareils, l'affiche ordinaire n'est pas toute a verifier`() {
        val calc = CalcSettings(method = Method.MWL)
        val mosque = calc.copy(adjustments = mapOf(PrayerKind.DHUHR to 10, PrayerKind.ASR to 5, PrayerKind.MAGHRIB to 3))
        for ((ym, title) in listOf(YearMonth.of(2027, 4) to null, YearMonth.of(2027, 11) to "Horaires de prière Novembre 2027")) {
            val expected = timesAt(abidjan, monthDates(ym), mosque)
            val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, headers = names) + listOfNotNull(title?.let { TextBox(it, 100, 0, 500, 20) })
            val scan = TimetableReader.readAll(words(boxes), ym, abidjan, calc).single()
            assertEquals(30 * 6, assertNoSilentError(listOf(scan), expected))
            // Avant : 180 cases à vérifier sur 180.
            assertTrue(scan.doubtful.size <= 3, "$ym : ${scan.doubtful.size} doutes")
        }
    }

    @Test
    fun `affiche anglaise 1 Mar puis Mon, lue mot a mot - Mar n'est pas un mardi`() {
        val march = YearMonth.of(2027, 3)
        val calc = CalcSettings(method = Method.MOONSIGHTING)
        val expected = timesAt(birmingham, monthDates(march), calc)
        val en = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth} Mar", en[d.dayOfWeek.ordinal]) }, headers = listOf("Fajr", "Sunrise", "Zuhr", "Asr", "Maghrib", "Isha"))
        val scan = TimetableReader.readAll(words(boxes), march, birmingham, calc).single()
        assertEquals(31 * 6, assertNoSilentError(listOf(scan), expected))
        // Avant : 186 cases à vérifier sur 186 (« Mar » lu mardi sur chaque ligne).
        assertTrue(scan.doubtful.size <= 3, "${scan.doubtful.size} doutes")
    }

    @Test
    fun `tableur avec les secondes, dates ISO ou 1-Mar-27 - lus`() {
        val march = YearMonth.of(2027, 3)
        val expected = mosqueTimesOf(monthDates(march))
        val formats = listOf<Pair<(LocalDate) -> String, (LocalTime) -> String>>(
            { d: LocalDate -> "%02d/%02d/%d".format(d.dayOfMonth, d.monthValue, d.year) } to { t: LocalTime -> hhmm(t) + ":00" },
            { d: LocalDate -> d.toString() } to { t: LocalTime -> hhmm(t) },
            { d: LocalDate -> "${d.dayOfMonth}-Mar-27" } to { t: LocalTime -> hhmm(t) },
        )
        for ((date, time) in formats) {
            val csv = buildString {
                appendLine("Date,Fajr,Sunrise,Dhuhr,Asr,Maghrib,Isha")
                for ((d, t) in expected) appendLine(date(d) + "," + PrayerKind.entries.joinToString(",") { time(t.getValue(it)) })
            }
            // Avant : rien lu (secondes), ou les 186 cases à vérifier (ISO, « 1-Mar-27 »).
            val scan = TimetableReader.readAll(TimetableReader.boxesFromText(csv), march, niort, user).single()
            assertEquals(31 * 6, assertNoSilentError(listOf(scan), expected), date(march.atDay(1)))
            assertEquals(emptySet(), scan.doubtful, date(march.atDay(1)))
        }
    }

    @Test
    fun `photo prise d'en bas - perspective de 10 a 15 pour cent, page lue`() {
        val expected = mosqueTimesOf(january)
        for (k in listOf(0.10, 0.15, -0.12)) {
            val boxes = keystone(grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, { t ->
                listOf(hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(10))) + PrayerKind.entries.map { hhmm(t.getValue(it)) } + hhmm(t.getValue(PrayerKind.ISHA).plusMinutes(10))
            }, headers = listOf("Imsak") + names + "Iqama"), k)
            // Avant : rien lu au-delà de 10 %.
            val right = assertNoSilentError(TimetableReader.readAll(words(boxes), jan, niort, user), expected)
            assertTrue(right >= 31 * 6 * 0.9, "perspective $k : $right cases justes")
        }
    }

    // ===== Revue 6e tour (sondes) =====

    private val dakar6 = Place(14.7167, -17.4677, ZoneId.of("Africa/Dakar"), "Dakar", "SN")
    private val bamako6 = Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako"), "Bamako", "ML")
    private val frMonths = listOf("Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre")

    /** Cases lues fausses et pas douteuses (liste lisible). */
    private fun silent(scans: List<TimetableScan>, expected: Map<LocalDate, Map<PrayerKind, LocalTime>>): List<String> {
        val out = ArrayList<String>()
        for (scan in scans) for ((d, t) in scan.days) for ((k, v) in t) {
            val date = scan.month.atDay(d)
            if (expected[date]?.get(k) != v && (d to k) !in scan.doubtful) out += "$date $k lu $v attendu ${expected[date]?.get(k)}"
        }
        return out
    }

    private fun hijriDm(d: LocalDate) = java.time.chrono.HijrahDate.from(d).let { "%02d/%02d".format(it.get(java.time.temporal.ChronoField.DAY_OF_MONTH), it.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)) }

    @Test
    fun `R6 colonne hegirienne jj_mm sous les tropiques`() {
        val report = ArrayList<String>()
        for (place in listOf(abidjan, dakar6, bamako6, niort)) for (year in listOf(2027, 2028)) for (m in 1..12) {
            val ym = YearMonth.of(year, m)
            val calc = CalcSettings(method = Method.MWL)
            val mosq = calc.copy(adjustments = mapOf(PrayerKind.DHUHR to 5, PrayerKind.MAGHRIB to 3))
            val expected = timesAt(place, monthDates(ym), mosq)
            for (layout in 0..1) {
                val boxes = grid(expected, { _, d -> if (layout == 0) listOf("${d.dayOfMonth}", hijriDm(d)) else listOf(hijriDm(d), "${d.dayOfMonth}") }, headers = names)
                val scans = TimetableReader.readAll(words(boxes), ym, place, calc)
                val s = silent(scans, expected)
                if (s.isNotEmpty() || scans.map { it.month } != listOf(ym)) report += "${place.name} $ym layout$layout : mois ${scans.map { it.month }}, ${s.size} muettes ${s.take(2)}, doutes ${scans.sumOf { it.doubtful.size }}"
            }
        }
        println("R6-HIJRI\n" + report.joinToString("\n"))
        assertTrue(report.all { "0 muettes" in it }, report.joinToString("\n"))
    }

    @Test
    fun `R6 fevrier et mars memes jours de la semaine sous les tropiques`() {
        val report = ArrayList<String>()
        val adjs = listOf(
            mapOf(PrayerKind.DHUHR to 5, PrayerKind.MAGHRIB to 3),
            mapOf(PrayerKind.SUNRISE to -3, PrayerKind.DHUHR to 5, PrayerKind.MAGHRIB to 3),
            mapOf(PrayerKind.SUNRISE to -5, PrayerKind.DHUHR to 10, PrayerKind.MAGHRIB to 5),
            mapOf(PrayerKind.SUNRISE to -2, PrayerKind.MAGHRIB to 2),
            emptyMap(),
        )
        for (place in listOf(abidjan, dakar6, bamako6)) for (year in listOf(2027, 2029)) for ((ai, adj) in adjs.withIndex()) for (posterM in listOf(2, 3)) for (proposedM in listOf(2, 3)) {
            val poster = YearMonth.of(year, posterM)
            val calc = CalcSettings(method = Method.MWL)
            val expected = timesAt(place, monthDates(poster), calc.copy(adjustments = adj))
            val boxes = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, headers = names)
            val scans = TimetableReader.readAll(words(boxes), YearMonth.of(year, proposedM), place, calc)
            val s = silent(scans, expected)
            if (s.isNotEmpty()) report += "${place.name} affiche $poster proposee $year-$proposedM adj$ai : lu ${scans.map { it.month }}, ${s.size} muettes ${s.take(2)}"
        }
        println("R6-FEVMARS\n" + report.joinToString("\n"))
        assertTrue(report.isEmpty(), report.joinToString("\n"))
    }

    @Test
    fun `R6 note au-dessus des en-tetes avec Iqama`() {
        val report = ArrayList<String>()
        val expected = mosqueTimesOf(january)
        for (x in listOf(60, 100, 140, 180, 220, 260, 300, 340)) for (text in listOf("Iqama : 15 min après l'adhan", "Imsak 10 min avant le Fajr")) {
            val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, headers = names) + TextBox(text, x, 50, x + 300, 68)
            val scans = TimetableReader.readAll(words(boxes), jan, niort, user)
            val s = silent(scans, expected)
            val cells = scans.sumOf { sc -> sc.days.values.sumOf { it.size } }
            if (s.isNotEmpty() || cells < 31 * 6) report += "x=$x '$text' : ${scans.map { it.month }} $cells cases, ${s.size} muettes ${s.take(2)}"
        }
        println("R6-NOTE\n" + report.joinToString("\n"))
        assertTrue(report.isEmpty(), report.joinToString("\n"))
    }

    @Test
    fun `R6 deux blocs nommes Begins et Jamaat`() {
        val report = ArrayList<String>()
        for (ym in listOf(YearMonth.of(2027, 1), YearMonth.of(2027, 6), YearMonth.of(2027, 10))) {
            val mosq = CalcSettings(method = Method.MOONSIGHTING)
            val expected = timesAt(birmingham, monthDates(ym), mosq)
            val jam = mapOf(PrayerKind.FAJR to 20L, PrayerKind.DHUHR to 30L, PrayerKind.ASR to 30L, PrayerKind.MAGHRIB to 5L, PrayerKind.ISHA to 20L)
            val names2 = listOf("Fajr", "Sunrise", "Zuhr", "Asr", "Maghrib", "Isha", "Fajr", "Zuhr", "Asr", "Maghrib", "Isha")
            for (superAt in listOf(-1, 6, 7, 8, 9, 10)) for ((ui, u) in listOf(mosq, hanafi, CalcSettings(method = Method.MWL), CalcSettings(method = Method.MF12, asr = AsrSchool.HANAFI)).withIndex()) {
                val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
                    PrayerKind.entries.map { hhmm(t.getValue(it)) } + jam.map { (k, m) -> hhmm(jamaat(t.getValue(k), m)) }
                }, headers = names2).toMutableList()
                boxes += TextBox("Begins", 300, 50, 350, 68)
                if (superAt >= 0) boxes += TextBox("Jamaat", 20 + (1 + superAt) * 80, 50, 70 + (1 + superAt) * 80, 68)
                val scans = TimetableReader.readAll(words(boxes), ym, birmingham, u)
                val s = silent(scans, expected)
                if (s.isNotEmpty()) report += "$ym super=$superAt user$ui : ${s.size} muettes ${s.groupBy { it.split(" ")[1] }.mapValues { it.value.size }} ${s.take(1)}"
            }
        }
        println("R6-BLOCS\n" + report.joinToString("\n"))
        assertTrue(report.isEmpty(), report.joinToString("\n"))
    }

    @Test
    fun `R6 jour du Ramadan decale et jour de la semaine sous les tropiques`() {
        val report = ArrayList<String>()
        for (place in listOf(abidjan, dakar6, bamako6, niort)) for (start in listOf(LocalDate.of(2027, 2, 8), LocalDate.of(2028, 1, 29), LocalDate.of(2026, 2, 18))) {
            val calc = CalcSettings(method = Method.MWL)
            for (adj in listOf(mapOf(PrayerKind.DHUHR to 5, PrayerKind.MAGHRIB to 3), mapOf(PrayerKind.SUNRISE to -4, PrayerKind.MAGHRIB to 4))) {
                val ym = YearMonth.from(start)
                val expected = timesAt(place, monthDates(ym), calc.copy(adjustments = adj))
                val boxes = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}", if (d >= start) "${java.time.temporal.ChronoUnit.DAYS.between(start, d) + 1}" else "-") }, headers = names)
                val scans = TimetableReader.readAll(words(boxes), ym, place, calc)
                val s = silent(scans, expected)
                if (s.isNotEmpty()) report += "${place.name} $start $adj : lu ${scans.map { it.month }}, ${s.size} muettes ${s.take(2)}"
            }
        }
        println("R6-RAMA\n" + report.joinToString("\n"))
        assertTrue(report.isEmpty(), report.joinToString("\n"))
    }

    @Test
    fun `R6 doutes a tort sur des affiches ordinaires`() {
        val report = ArrayList<String>()
        val casablanca = Place(33.5731, -7.5898, ZoneId.of("Africa/Casablanca"), "Casablanca", "MA")
        val cases = listOf(
            Triple(birmingham, CalcSettings(method = Method.MOONSIGHTING), CalcSettings(method = Method.MOONSIGHTING)),
            Triple(birmingham, CalcSettings(method = Method.MOONSIGHTING, asr = AsrSchool.HANAFI), CalcSettings(method = Method.MWL)),
            Triple(casablanca, CalcSettings(method = Method.MAROC), CalcSettings(method = Method.MAROC)),
            Triple(casablanca, CalcSettings(method = Method.MAROC), CalcSettings(method = Method.MWL)),
            Triple(lille, mosque, user),
            Triple(niort, CalcSettings(method = Method.FR15), CalcSettings(method = Method.MWL)),
            Triple(dakar6, CalcSettings(method = Method.MWL, adjustments = mapOf(PrayerKind.DHUHR to 10, PrayerKind.MAGHRIB to 3)), CalcSettings(method = Method.MWL)),
            Triple(bamako6, CalcSettings(method = Method.MWL), CalcSettings(method = Method.MWL)),
            Triple(abidjan, CalcSettings(method = Method.MWL), CalcSettings(method = Method.MWL)),
        )
        for ((place, mosq, u) in cases) for (m in 1..12) {
            val ym = YearMonth.of(2027, m)
            val expected = timesAt(place, monthDates(ym), mosq)
            for (hdr in listOf(true, false)) {
                val boxes = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, headers = if (hdr) names else emptyList()) +
                    TextBox("Horaires ${frMonths[m - 1]} 2027", 100, 0, 500, 20)
                val scans = TimetableReader.readAll(words(boxes), ym, place, u)
                val s = silent(scans, expected)
                val doubts = scans.sumOf { it.doubtful.size }
                if (s.isNotEmpty() || doubts > 3) report += "${place.name} $ym hdr=$hdr user=${u.method}/${u.asr}: ${s.size} muettes, $doubts doutes ${scans.flatMap { it.doubtful }.groupBy { it.second }.mapValues { it.value.size }}"
            }
        }
        println("R6-ORD\n" + report.joinToString("\n"))
        assertTrue(report.all { ": 0 muettes" in it }, report.joinToString("\n"))
    }

    @Test
    fun `R6 perspective sur affiches droites`() {
        val report = ArrayList<String>()
        val expected = mosqueTimesOf(january)
        fun dayOf(t: Map<PrayerKind, LocalTime>) = expected.entries.first { it.value === t }.key
        val fri = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, { t ->
            PrayerKind.entries.map { hhmm(t.getValue(it)) } + (if (dayOf(t).dayOfWeek == java.time.DayOfWeek.FRIDAY) listOf("13:30") else emptyList())
        }, headers = names)
        val steps = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, { t ->
            val d = dayOf(t)
            listOf(if (d.dayOfMonth % 7 == 1 || d.dayOfMonth > 16) hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(10)) else "") + PrayerKind.entries.map { hhmm(t.getValue(it)) }
        }, headers = listOf("Imsak") + names).filter { it.text.isNotEmpty() }
        val shifted = grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, { t ->
            val late = dayOf(t).dayOfMonth > 15
            listOf(if (late) hhmm(t.getValue(PrayerKind.FAJR).minusMinutes(10)) else "") + PrayerKind.entries.map { hhmm(t.getValue(it)) } +
                (if (!late) hhmm(t.getValue(PrayerKind.ISHA).plusMinutes(15)) else "")
        }, headers = listOf("Imsak") + names + "Iqama").filter { it.text.isNotEmpty() }
        val csv = buildString {
            appendLine("Date;Fajr;Chourouq;Dhohr;Asr;Maghrib;Icha;Notes")
            for ((d, t) in expected) appendLine("%02d/%02d/%d;".format(d.dayOfMonth, d.monthValue, d.year) + PrayerKind.entries.joinToString(";") { hhmm(t.getValue(it)) } + if (d.dayOfMonth % 3 == 0) ";Cours 20:30" else ";")
        }
        val feb = mosqueTimesOf(monthDates(YearMonth.of(2027, 2)))
        val two = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, headers = names) +
            grid(feb, { _, d -> listOf("${d.dayOfMonth}") }, headers = names).map { TextBox(it.text, 100 + (it.left - 100) * 85 / 100, it.top + 1100, 100 + (it.left - 100) * 85 / 100 + (it.right - it.left), it.bottom + 1100) }
        for ((name, boxes) in listOf("vendredi" to fri, "imsak partiel" to steps, "etendue variable" to shifted, "csv notes" to TimetableReader.boxesFromText(csv), "deux mois" to two)) {
            val scans = TimetableReader.readAll(words(boxes), jan, niort, user)
            val exp = expected + if (name == "deux mois") feb else emptyMap()
            val s = silent(scans, exp)
            val cells = scans.sumOf { sc -> sc.days.values.sumOf { it.size } }
            report += "$name : ${scans.map { it.month }} $cells cases, ${s.size} muettes ${s.take(2)}, ${scans.sumOf { it.doubtful.size }} doutes"
        }
        println("R6-PERSP\n" + report.joinToString("\n"))
    }

    @Test
    fun `R6 deux mois l'un sous l'autre`() {
        val report = ArrayList<String>()
        val expected = mosqueTimesOf(january)
        val feb = mosqueTimesOf(monthDates(YearMonth.of(2027, 2)))
        for (scale in listOf(100, 97, 92, 85)) for (hdr2 in listOf(true, false)) {
            val two = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, headers = names) +
                grid(feb, { _, d -> listOf("${d.dayOfMonth}") }, headers = if (hdr2) names else emptyList()).map { TextBox(it.text, 100 + (it.left - 100) * scale / 100, it.top + 1100, 100 + (it.left - 100) * scale / 100 + (it.right - it.left), it.bottom + 1100) }
            val scans = TimetableReader.readAll(words(two), jan, niort, user)
            val s = silent(scans, expected + feb)
            report += "scale $scale hdr2=$hdr2 : ${scans.map { it.month }} ${scans.sumOf { sc -> sc.days.values.sumOf { it.size } }} cases, ${s.size} muettes, ${scans.sumOf { it.doubtful.size }} doutes"
        }
        println("R6-TWO\n" + report.joinToString("\n"))
    }

    @Test
    fun `R6 Chourouq et methodes qui avancent le lever`() {
        val report = ArrayList<String>()
        for (u in listOf(CalcSettings(method = Method.TURKEY), CalcSettings(method = Method.DUBAI), CalcSettings(method = Method.MAROC), CalcSettings(method = Method.MWL, adjustments = mapOf(PrayerKind.SUNRISE to -7)))) {
            val expected = mosqueTimesOf(january)
            val scan = TimetableReader.readAll(words(grid(expected, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, headers = names)), jan, niort, u).single()
            report += "${u.method} ${u.adjustments} : ${silent(listOf(scan), expected).size} muettes, ${scan.doubtful.size} doutes ${scan.doubtful.groupBy { it.second }.mapValues { it.value.size }}"
        }
        println("R6-SUN\n" + report.joinToString("\n"))
    }

    @Test
    fun `R6 heures arrondies ou paliers`() {
        val report = ArrayList<String>()
        for ((place, ym) in listOf(niort to YearMonth.of(2027, 1), lille to YearMonth.of(2027, 6), birmingham to YearMonth.of(2027, 7), dakar6 to YearMonth.of(2027, 3))) {
            val base = timesAt(place, monthDates(ym), mosque)
            // Affiche arrondie aux 5 min supérieures ; Fajr fixé en été (palier de 10 min au milieu du mois).
            val r5 = base.mapValues { (_, t) -> t.mapValues { (_, v) -> v.plusMinutes(((5 - v.minute % 5) % 5).toLong()) } }
            val step = base.mapValues { (d, t) -> t + (PrayerKind.FAJR to (if (d.dayOfMonth >= 16) t.getValue(PrayerKind.FAJR).plusMinutes(8) else t.getValue(PrayerKind.FAJR))) }
            val ceil = base // déjà à la minute
            for ((name, exp) in listOf("arrondi5" to r5, "palier8" to step, "minute" to ceil)) {
                val scan = TimetableReader.readAll(words(grid(exp, { _, d -> listOf("${weekday(d)} ${d.dayOfMonth}") }, headers = names)), ym, place, user).singleOrNull()
                if (scan == null) { report += "${place.name} $ym $name : rien"; continue }
                report += "${place.name} $ym $name : ${silent(listOf(scan), exp).size} muettes, ${scan.doubtful.size} doutes ${scan.doubtful.groupBy { it.second }.mapValues { it.value.size }}"
            }
        }
        println("R6-ROUND\n" + report.joinToString("\n"))
    }

    @Test
    fun `R6 Asr Mithl 1 et 2 puis bloc des jamaats, iqama au-dessus de chaque colonne`() {
        val report = ArrayList<String>()
        for (ym in listOf(YearMonth.of(2027, 1), YearMonth.of(2027, 6))) {
            val shafiCalc = CalcSettings(method = Method.MOONSIGHTING)
            for ((ui, u) in listOf(shafiCalc, hanafi, CalcSettings(method = Method.MWL)).withIndex()) {
                val expected = timesAt(birmingham, monthDates(ym), u.copy(method = Method.MOONSIGHTING))
                val shafi = timesAt(birmingham, monthDates(ym), shafiCalc)
                val hanaf = timesAt(birmingham, monthDates(ym), hanafi)
                val jam = mapOf(PrayerKind.FAJR to 20L, PrayerKind.DHUHR to 30L, PrayerKind.ASR to 30L, PrayerKind.MAGHRIB to 5L, PrayerKind.ISHA to 20L)
                for (layout in 0..1) {
                    val boxes = grid(expected, { _, d -> listOf("${d.dayOfMonth}") }, { t ->
                        val d = expected.entries.first { it.value === t }.key
                        listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR).map { hhmm(t.getValue(it)) } +
                            hhmm(shafi.getValue(d).getValue(PrayerKind.ASR)) + hhmm(hanaf.getValue(d).getValue(PrayerKind.ASR)) +
                            listOf(PrayerKind.MAGHRIB, PrayerKind.ISHA).map { hhmm(t.getValue(it)) } + jam.map { (k, m) -> hhmm(jamaat(t.getValue(k), m)) }
                    }, headers = if (layout == 0) listOf("Fajr", "Sunrise", "Zuhr", "Asr Mithl 1", "Asr Mithl 2", "Maghrib", "Isha", "Fajr", "Zuhr", "Asr", "Maghrib", "Isha")
                    else listOf("Fajr", "Sunrise", "Zuhr", "Asr", "Asr", "Maghrib", "Isha", "Fajr", "Zuhr", "Asr", "Maghrib", "Isha")).toMutableList()
                    // Ligne au-dessus : « Iqama » au-dessus de chaque colonne de jama'a (layout 1).
                    if (layout == 1) for (i in 7..11) boxes += TextBox("Iqama", 20 + (1 + i) * 80, 50, 70 + (1 + i) * 80, 68)
                    val scans = TimetableReader.readAll(words(boxes), ym, birmingham, u)
                    val s = silent(scans, expected)
                    report += "$ym user$ui layout$layout : ${s.size} muettes ${s.take(1)}, ${scans.sumOf { it.doubtful.size }} doutes ${scans.flatMap { it.doubtful }.groupBy { it.second }.mapValues { it.value.size }}"
                }
            }
        }
        println("R6-MIX\n" + report.joinToString("\n"))
        assertTrue(report.all { ": 0 muettes" in it }, report.joinToString("\n"))
    }

    // Revue du 12/12 (7e tour) : regroupement des lignes, rang des lignes, pente variable, colonnes de dates.

    /**
     * Une affiche ligne par ligne : chaque morceau (texte, x du centre, décalage vertical) de la ligne i, lignes espacées
     * de [pitch] px, texte de 18 px, page tournée de [degrees], bruit vertical de ±[jitter] px.
     */
    private fun sheet(
        rows: Int,
        cells: (Int) -> List<Triple<String, Double, Double>>,
        pitch: Int = 30,
        degrees: Double = 0.0,
        jitter: Int = 0,
        seed: Int = 1,
    ): List<TextBox> {
        val a = Math.toRadians(degrees)
        val rnd = Random(seed)
        val out = ArrayList<TextBox>()
        names.forEachIndexed { i, n -> out += TextBox(n, 120 + i * 80, 120 - 2 * pitch - 9, 170 + i * 80, 120 - 2 * pitch + 9) }
        for (i in 0 until rows) for ((text, cx, dy) in cells(i)) {
            val cy = 120.0 + i * pitch + dy
            val x = cx * Math.cos(a) - cy * Math.sin(a)
            val y = cx * Math.sin(a) + cy * Math.cos(a) + (if (jitter > 0) rnd.nextInt(-jitter, jitter + 1) else 0)
            val half = 3 + 4 * text.length
            out += TextBox(text, (x - half).toInt(), (y - 9).toInt(), (x + half).toInt(), (y + 9).toInt())
        }
        return out.shuffled(Random(seed + 1))
    }

    private fun hours(t: Map<PrayerKind, LocalTime>, dy: (Int) -> Double = { 0.0 }) =
        PrayerKind.entries.mapIndexed { c, k -> Triple(hhmm(t.getValue(k)), 145.0 + c * 80, dy(c)) }

    @Test
    fun `colonnes jour du Ramadan et jour du mois serrees - pas melees`() {
        val expected = mosqueTimesOf(ramadan)
        val dates = expected.keys.sorted()
        for (gap in listOf(22, 30, 38)) for (degrees in listOf(0.0, 1.5)) {
            val boxes = sheet(dates.size, { i -> listOf(Triple("${i + 1}", 40.0, 0.0), Triple("${dates[i].dayOfMonth}", 40.0 + gap, 0.0)) + hours(expected.getValue(dates[i])) }, degrees = degrees)
            // Avant : les deux colonnes de nombres dans un même groupe, 173 cases sur 180 à vérifier.
            val scans = TimetableReader.readAll(boxes, YearMonth.of(2027, 2), niort, user)
            assertMonths(scans, expected)
            assertEquals(0, scans.sumOf { it.doubtful.size }, "écart $gap, $degrees°")
        }
    }

    @Test
    fun `tableau serre penche, colonnes un peu decalees en hauteur - pas de jour voisin sans doute`() {
        val expected = mosqueTimesOf(january)
        val dates = expected.keys.sorted()
        val cases = listOf(3.0, 4.5).flatMap { d -> (1..6).map { Triple(d, 2, it) } } + listOf(1, 5, 6).map { Triple(4.5, 3, it) }
        for ((degrees, jitter, seed) in cases) {
            val rnd = Random(seed * 7 + 3)
            val lift = (0..5).map { rnd.nextInt(-3, 4).toDouble() }
            val boxes = sheet(31, { i -> listOf(Triple("${weekday(dates[i])} ${dates[i].dayOfMonth}", 50.0, 0.0)) + hours(expected.getValue(dates[i])) { lift[it] } },
                pitch = 22, degrees = degrees, jitter = jitter, seed = seed)
            // Avant : pente des tiers de page faussée par le décalage des colonnes (médiane d'une voisine à l'autre),
            // jusqu'à 47 heures du jour voisin sans doute.
            val scans = TimetableReader.readAll(words(boxes), jan, niort, user)
            val right = assertNoSilentError(scans, expected)
            assertTrue(right >= 31 * 6 - 6, "$degrees°, ±$jitter px, graine $seed : $right cases justes")
        }
    }

    @Test
    fun `colonne des jours decalee d'une demi-ligne - pas le numero du jour voisin`() {
        val expected = mosqueTimesOf(january)
        val dates = expected.keys.sorted()
        for (pitch in listOf(22, 30)) {
            val boxes = sheet(31, { i -> listOf(Triple("${dates[i].dayOfMonth}", 50.0, 0.55 * pitch)) + hours(expected.getValue(dates[i])) }, pitch = pitch)
            // Avant : chaque ligne prenait le numéro de la ligne du dessus, 132 heures du lendemain sans doute.
            assertNoSilentError(TimetableReader.readAll(boxes, jan, niort, user), expected)
        }
    }

    @Test
    fun `une ligne sur deux illisible au milieu du mois - les autres lignes gardees`() {
        val expected = mosqueTimesOf(january)
        val dates = expected.keys.sorted()
        val gone = { d: LocalDate -> d.dayOfMonth in 6..17 && d.dayOfMonth % 2 == 0 }
        val boxes = sheet(31, { i -> listOf(Triple("${dates[i].dayOfMonth}", 50.0, 0.0)) + if (gone(dates[i])) emptyList() else hours(expected.getValue(dates[i])) })
        val scan = TimetableReader.readAll(boxes, jan, niort, user).single()
        // Avant : l'écart habituel pris sur deux lignes, cinq jours lisibles perdus.
        assertEquals(dates.filterNot(gone).map { it.dayOfMonth }.toSet(), scan.days.keys)
        assertEquals(25 * 6, assertNoSilentError(listOf(scan), expected))
    }

    @Test
    fun `tableur sans dates avec une ligne vide chaque semaine - lu, tout a verifier`() {
        val expected = mosqueTimesOf(january)
        val csv = buildString {
            appendLine("Fajr;Chourouq;Dhohr;Asr;Maghrib;Icha")
            for ((d, t) in expected) {
                appendLine(PrayerKind.entries.joinToString(";") { hhmm(t.getValue(it)) })
                if (d.dayOfWeek == java.time.DayOfWeek.SUNDAY) appendLine()
            }
        }
        val scan = TimetableReader.readAll(TimetableReader.boxesFromText(csv), jan, niort, user).single()
        // Avant : rien lu (la ligne vide comptait comme un jour manquant).
        assertEquals(31 * 6, assertNoSilentError(listOf(scan), expected))
        assertEquals(31 * 6, scan.doubtful.size)
    }

    @Test
    fun `mois en titre - a egalite, le premier ecrit`() {
        val table = grid(mosqueTimesOf(january), { _, d -> listOf("${d.dayOfMonth}") }, headers = names)
        // Avant : janvier, le premier mois de l'année, à égalité.
        assertEquals(Month.DECEMBER, TimetableReader.monthHint(table + TextBox("Ramadan : Décembre – Janvier", 150, 20, 600, 40)))
        assertEquals(Month.DECEMBER, TimetableReader.monthHint(table + TextBox("DÉCEMBRE 2026", 200, 0, 400, 20) + TextBox("Prochaine affiche : janvier", 150, 40, 600, 58)))
        assertEquals(Month.JANUARY, TimetableReader.monthHint(table + TextBox("JANVIER 2027", 200, 0, 400, 20) + TextBox("Ramadan : début vers le 8 février", 150, 40, 600, 58)))
    }
}
