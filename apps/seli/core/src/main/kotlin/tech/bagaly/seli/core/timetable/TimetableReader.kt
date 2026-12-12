package tech.bagaly.seli.core.timetable

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import kotlin.math.abs

/** Un morceau de texte lu sur la photo (ou dans un fichier), avec sa place : gauche, haut, droite, bas, en pixels. */
data class TextBox(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

/**
 * Un mois lu : heures par jour du mois, cases douteuses (à vérifier par l'utilisateur), et le mois trouvé dans le texte
 * s'il y en a un (proposé, jamais imposé).
 */
data class TimetableScan(
    val month: YearMonth,
    val days: Map<Int, Map<PrayerKind, LocalTime>>,
    val doubtful: Set<Pair<Int, PrayerKind>>,
    val monthHint: Month?,
) {
    /** Jours du mois dont les cinq prières ont été lues. */
    val completeDays: Int get() = days.count { (_, t) -> PrayerKind.entries.filter { it.isPrayer }.all { it in t } }
}

/**
 * Lecture d'un calendrier de mosquée (photo de l'affiche, PDF, tableur), mois par mois (décision du 12/12).
 *
 * Le texte est rangé en lignes (par hauteur) et en colonnes (par position). Chaque colonne d'heures est reconnue en la
 * comparant aux heures calculées par Seli pour le lieu : les colonnes en trop (imsak, iqama, Joumou'a) sont écartées,
 * l'ordre des colonnes (gauche → droite ou droite → gauche) et les heures sur 12 h (« 5:42 » pour 17:42) sont
 * compris. **Rien n'est inventé** : une case illisible reste vide, une case qui s'écarte de ses voisines est marquée
 * douteuse, et l'utilisateur vérifie chaque mois avant l'envoi à la montre.
 */
object TimetableReader {

    private val TIME = Regex("""(?<![\d:])([01]?\d|2[0-3])\s*[:hH.]\s*([0-5]\d)(?![\d:])""")
    private val DAY = Regex("""^\D{0,4}?(0?[1-9]|[12]\d|3[01])\D{0,4}$""")
    private val ORDER = PrayerKind.entries

    /** Au-delà, une colonne ne ressemble pas à cette prière (heures de la mosquée et du calcul, en minutes). */
    private const val MAX_COST = 45

    /** Écart à ses voisines (en minutes, après leur décalage habituel) au-delà duquel une case est douteuse. */
    private const val DOUBT = 4

    fun read(boxes: List<TextBox>, month: YearMonth, place: Place, calc: CalcSettings): TimetableScan? {
        val tokens = tokens(boxes)
        val allRows = rows(tokens)
        val rows = allRows.filter { r -> r.count { it.time != null } >= 4 }
        if (rows.size < 3) return null

        // Jour de chaque ligne : le nombre seul à gauche (ou à droite) des heures ; sinon, lignes dans l'ordre si leur
        // nombre est celui des jours du mois.
        val dayOf = HashMap<Int, Int>()
        rows.forEachIndexed { i, r -> dayNumber(r)?.let { if (it <= month.lengthOfMonth()) dayOf[i] = it } }
        if (dayOf.size < rows.size / 2 && rows.size == month.lengthOfMonth()) rows.indices.forEach { dayOf[it] = it + 1 }
        if (dayOf.isEmpty()) return null

        // Colonnes : positions des heures, regroupées.
        val times = rows.flatMapIndexed { i, r -> r.filter { it.time != null }.map { i to it } }
        val width = times.map { it.second.box.right - it.second.box.left }.sorted().let { it[it.size / 2] }.coerceAtLeast(1)
        val columns = mutableListOf<MutableList<Int>>() // centres x
        for (x in times.map { it.second.box.centerX }.sorted()) {
            val last = columns.lastOrNull()
            if (last != null && x - last.last() <= width * 0.6) last += x else columns += mutableListOf(x)
        }
        val centers = columns.map { it.average() }
        fun columnOf(x: Int) = centers.indices.minBy { abs(centers[it] - x) }

        // Heures attendues (calcul de Seli) pour chaque jour lu.
        val expected = dayOf.values.toSet().associateWith { d -> PrayerCalculator.compute(month.atDay(d), place, calc) }
        fun minutesOf(d: Int, k: PrayerKind): Int? = expected[d]?.let { day ->
            day[k].instant.atZone(place.zoneId).toLocalTime().let { it.hour * 60 + it.minute }
        }

        // Valeur lue par (ligne, colonne), en minutes, ramenée à l'heure de 24 h la plus proche du calcul pour [k].
        val cells = HashMap<Pair<Int, Int>, Int>()
        for ((i, t) in times) cells[i to columnOf(t.box.centerX)] = t.time!!
        fun value(i: Int, c: Int, k: PrayerKind): Int? {
            val raw = cells[i to c] ?: return null
            val d = dayOf[i] ?: return null
            val e = minutesOf(d, k) ?: return raw
            return listOf(raw, raw + 720).filter { it < 1440 }.minBy { abs(it - e) }
        }
        fun cost(c: Int, k: PrayerKind): Double {
            val gaps = dayOf.keys.mapNotNull { i -> value(i, c, k)?.let { v -> minutesOf(dayOf.getValue(i), k)?.let { abs(v - it) } } }
            if (gaps.size < rows.size / 3 || gaps.isEmpty()) return Double.MAX_VALUE
            return gaps.sorted()[gaps.size / 2].toDouble()
        }

        // En-têtes de colonnes (« Fajr », « Imsak », « Iqama »…), s'il y en a : ils décident. Sans eux, une colonne
        // d'imsak ou d'iqama peut ressembler plus au calcul de l'utilisateur que l'heure d'adhan de la mosquée.
        val spacing = centers.zipWithNext { a, b -> b - a }.minOrNull() ?: width.toDouble()
        val labels = HashMap<Int, PrayerKind?>() // colonne → prière, ou null pour une colonne écartée
        allRows.filter { r -> r.count { it.time != null } == 0 }.maxByOrNull { r -> r.count { label(it.box.text) != null } }
            ?.takeIf { r -> r.count { label(it.box.text) != null } >= 3 }
            ?.forEach { t ->
                val l = label(t.box.text) ?: return@forEach
                val c = columnOf(t.box.centerX)
                if (abs(centers[c] - t.box.centerX) <= spacing * 0.6) labels[c] = l.kind
            }

        // Prière → colonne, dans l'ordre des colonnes (de gauche à droite, ou l'inverse), colonnes en trop sautées.
        val costs = centers.indices.map { c ->
            ORDER.map { k ->
                when {
                    c !in labels -> cost(c, k)
                    labels[c] == k -> 0.0
                    else -> Double.MAX_VALUE
                }
            }
        }
        val mapping = listOf(centers.indices.toList(), centers.indices.reversed().toList()).mapNotNull { order -> assign(order, costs) }
            .minByOrNull { it.second }?.first ?: return null

        val days = HashMap<Int, Map<PrayerKind, LocalTime>>()
        for ((i, d) in dayOf) {
            val t = mapping.mapNotNull { (k, c) -> value(i, c, k)?.let { m -> k to LocalTime.of(m / 60, m % 60) } }.toMap()
            if (t.isNotEmpty()) days[d] = (days[d].orEmpty() + t)
        }

        // Cases douteuses : loin de leurs voisines, après le décalage habituel de la mosquée sur le calcul.
        val doubtful = HashSet<Pair<Int, PrayerKind>>()
        for (k in mapping.keys) {
            val offsets = days.mapNotNull { (d, t) -> t[k]?.let { v -> minutesOf(d, k)?.let { e -> d to (v.hour * 60 + v.minute - e) } } }.toMap()
            for ((d, o) in offsets) {
                val near = (d - 3..d + 3).filter { it != d }.mapNotNull { offsets[it] }.sorted()
                if (near.size >= 2 && abs(o - near[near.size / 2]) > DOUBT) doubtful += d to k
            }
        }
        return TimetableScan(month, days, doubtful, monthHint(boxes))
    }

    /**
     * Prière → colonne pour les colonnes prises dans [order] : les cinq prières obligatoires, le Chourouq s'il colle,
     * dans l'ordre de la journée ; null si une prière ne trouve aucune colonne qui lui ressemble.
     */
    private fun assign(order: List<Int>, costs: List<List<Double>>): Pair<Map<PrayerKind, Int>, Double>? {
        // best[j][p] : meilleur coût en ayant placé les p premières prières parmi les j premières colonnes de [order].
        val n = order.size
        val inf = Double.MAX_VALUE / 4
        val best = Array(n + 1) { DoubleArray(ORDER.size + 1) { inf } }
        val choice = Array(n + 1) { arrayOfNulls<Pair<Int, Int>>(ORDER.size + 1) }
        for (j in 0..n) best[j][0] = 0.0
        for (j in 1..n) for (p in 1..ORDER.size) {
            val kind = ORDER[p - 1]
            // Colonne j sautée.
            if (best[j - 1][p] < best[j][p]) { best[j][p] = best[j - 1][p]; choice[j][p] = j - 1 to p }
            // Colonne j pour la prière p.
            val c = costs[order[j - 1]][p - 1]
            if (c <= MAX_COST && best[j - 1][p - 1] + c < best[j][p]) { best[j][p] = best[j - 1][p - 1] + c; choice[j][p] = j - 1 to (p - 1) }
            // Chourouq sauté (absent de l'affiche) : pénalité, pour le préférer quand il est là.
            if (kind == PrayerKind.SUNRISE && best[j][p - 1] + 15 < best[j][p]) { best[j][p] = best[j][p - 1] + 15; choice[j][p] = j to (p - 1) }
        }
        if (best[n][ORDER.size] >= inf) return null
        val mapping = HashMap<PrayerKind, Int>()
        var j = n
        var p = ORDER.size
        while (p > 0) {
            val (pj, pp) = choice[j][p] ?: return null
            if (pp == p - 1 && pj == j - 1) mapping[ORDER[p - 1]] = order[j - 1]
            j = pj; p = pp
        }
        if (PrayerKind.entries.any { it.isPrayer && it !in mapping }) return null
        return mapping to best[n][ORDER.size]
    }

    private class Token(val box: TextBox, val time: Int?, val number: Int?)

    /** Ce que dit un en-tête : une prière, ou une colonne à écarter ([kind] null : imsak, iqama, jama'a). */
    private class Label(val kind: PrayerKind?)

    private val EXCLUDED = listOf("imsak", "iqama", "iqamah", "ikama", "iqamat", "jamaa", "jamaah", "jamaat")
    private val NAMES = mapOf(
        PrayerKind.FAJR to listOf("fajr", "fadjr", "sobh", "subh", "sobhi", "aube", "dawn"),
        PrayerKind.SUNRISE to listOf("chourouq", "chorouq", "chourouk", "shourouq", "shuruq", "shurooq", "sunrise", "lever", "shorouk"),
        PrayerKind.DHUHR to listOf("dhohr", "dhuhr", "zuhr", "zohr", "dohr", "duhr", "dhur", "thohr"),
        PrayerKind.ASR to listOf("asr", "aasr"),
        PrayerKind.MAGHRIB to listOf("maghrib", "maghreb", "magrib"),
        PrayerKind.ISHA to listOf("icha", "isha", "ishaa", "ichaa"),
    )

    /** Lecture d'un en-tête, accents, apostrophes et casse ignorés ; null si ce n'est pas un en-tête connu. */
    private fun label(text: String): Label? {
        val words = java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "").replace("'", "").replace("’", "").split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (words.any { it in EXCLUDED }) return Label(null)
        val kinds = NAMES.filterValues { names -> words.any { it in names } }.keys
        return kinds.singleOrNull()?.let(::Label)
    }

    private fun tokens(boxes: List<TextBox>): List<Token> = boxes.flatMap { b ->
        val found = TIME.findAll(b.text).toList()
        if (found.isEmpty()) {
            val n = DAY.matchEntire(b.text.trim())?.groupValues?.get(1)?.toIntOrNull()
            listOf(Token(b, null, n))
        } else {
            // Plusieurs heures dans un même morceau (une ligne entière) : chacune à sa place, au prorata des caractères.
            val len = b.text.length.coerceAtLeast(1)
            found.map { m ->
                val x0 = b.left + (b.right - b.left) * m.range.first / len
                val x1 = b.left + (b.right - b.left) * (m.range.last + 1) / len
                Token(TextBox(m.value, x0, b.top, x1, b.bottom), m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt(), null)
            }
        }
    }

    private fun rows(tokens: List<Token>): List<List<Token>> {
        if (tokens.isEmpty()) return emptyList()
        val h = tokens.map { it.box.height }.sorted().let { it[it.size / 2] }
        val rows = mutableListOf<MutableList<Token>>()
        for (t in tokens.sortedBy { it.box.centerY }) {
            val row = rows.lastOrNull()
            if (row != null && abs(t.box.centerY - row.map { it.box.centerY }.average()) <= h * 0.5) row += t else rows += mutableListOf(t)
        }
        return rows.map { r -> r.sortedBy { it.box.centerX } }
    }

    /** Le numéro du jour : le premier nombre seul avant les heures, sinon le dernier après. */
    private fun dayNumber(row: List<Token>): Int? {
        val firstTime = row.indexOfFirst { it.time != null }
        val lastTime = row.indexOfLast { it.time != null }
        return row.take(firstTime).lastOrNull { it.number != null }?.number
            ?: row.drop(lastTime + 1).firstOrNull { it.number != null }?.number
    }

    private val MONTHS = mapOf(
        Month.JANUARY to listOf("janvier", "january", "janv", "jan"), Month.FEBRUARY to listOf("février", "fevrier", "february", "fév", "feb"),
        Month.MARCH to listOf("mars", "march"), Month.APRIL to listOf("avril", "april"), Month.MAY to listOf("mai", "may"),
        Month.JUNE to listOf("juin", "june"), Month.JULY to listOf("juillet", "july"), Month.AUGUST to listOf("août", "aout", "august"),
        Month.SEPTEMBER to listOf("septembre", "september"), Month.OCTOBER to listOf("octobre", "october"),
        Month.NOVEMBER to listOf("novembre", "november"), Month.DECEMBER to listOf("décembre", "decembre", "december"),
    )

    /** Le mois écrit le plus souvent sur la page (titre de l'affiche), mots entiers seulement. */
    fun monthHint(boxes: List<TextBox>): Month? {
        val words = boxes.flatMap { it.text.lowercase().split(Regex("[^\\p{L}]+")) }.filter { it.length >= 3 }
        return MONTHS.mapValues { (_, names) -> words.count { it in names } }.filterValues { it > 0 }.maxByOrNull { it.value }?.key
    }

    /**
     * Un tableur ou un texte (CSV, copie d'un PDF) en morceaux placés : une ligne de texte par ligne, une colonne par
     * séparateur (point-virgule, virgule, tabulation, espaces).
     */
    fun boxesFromText(text: String): List<TextBox> = text.lines().flatMapIndexed { row, line ->
        line.split(Regex("""[;,\t|]|\s{2,}|\s(?=\d{1,2}[:hH.]\d{2})""")).map { it.trim() }.withIndex()
            .filter { it.value.isNotEmpty() }
            .map { (col, cell) -> TextBox(cell, col * 100, row * 40, col * 100 + 60, row * 40 + 20) }
    }
}
