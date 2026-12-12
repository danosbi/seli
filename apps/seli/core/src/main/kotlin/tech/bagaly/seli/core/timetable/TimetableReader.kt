package tech.bagaly.seli.core.timetable

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit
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

    // « 18.02.2027 » est une date, pas 18:02 (revue du 12/12).
    private val TIME = Regex("""(?<![\d:])([01]?\d|2[0-3])\s*[:hH.]\s*([0-5]\d)(?![\d:]|\.\d)""")
    private val DATE = Regex("""^\D{0,4}?(0?[1-9]|[12]\d|3[01])\s*[/.-]\s*(0?[1-9]|1[0-2])(?:\s*[/.-]\s*\d{2,4})?\D{0,2}$""")
    private val DAY = Regex("""^\D{0,4}?(0?[1-9]|[12]\d|3[01])\D{0,4}$""")
    private val ORDER = PrayerKind.entries

    /** Au-delà, une colonne ne ressemble pas à cette prière (heures de la mosquée et du calcul, en minutes). */
    private const val MAX_COST = 45

    /** Écart à ses voisines (en minutes, après leur décalage habituel) au-delà duquel une case est douteuse. */
    private const val DOUBT = 4

    /** Écart au décalage habituel de tout le mois (en minutes) au-delà duquel une case est douteuse. */
    private const val FAR = 20

    /** Le premier mois lu sur la page ([readAll]) ; null s'il n'y a pas de tableau d'horaires. */
    fun read(boxes: List<TextBox>, month: YearMonth, place: Place, calc: CalcSettings): TimetableScan? =
        readAll(boxes, month, place, calc).firstOrNull()

    /**
     * Les mois lus sur la page, dans l'ordre : un seul le plus souvent, deux pour une affiche à cheval sur deux mois
     * (Ramadan du 18 février au 19 mars). [month] est le mois de la première ligne.
     */
    fun readAll(boxes: List<TextBox>, month: YearMonth, place: Place, calc: CalcSettings): List<TimetableScan> {
        val tokens = tokens(boxes)
        val allRows = rows(tokens)
        val kept = allRows.withIndex().filter { (_, r) -> r.count { it.time != null } >= 4 }
        val rows = kept.map { it.value }
        // Place de chaque ligne dans la page (lignes peu lisibles comprises) : deux lignes de jours qui se suivent
        // sont à un jour d'écart.
        val slots = kept.map { it.index }
        if (rows.size < 3) return emptyList()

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
        val cells = HashMap<Pair<Int, Int>, Int>()
        for ((i, t) in times) cells[i to columnOf(t.box.centerX)] = t.time!!

        // En-têtes de colonnes (« Fajr », « Imsak », « Iqama »…), s'il y en a : ils décident. Sans eux, une colonne
        // d'imsak ou d'iqama peut ressembler plus au calcul de l'utilisateur que l'heure d'adhan de la mosquée.
        val spacing = centers.zipWithNext { a, b -> b - a }.minOrNull() ?: width.toDouble()
        val labels = HashMap<Int, PrayerKind?>() // colonne → prière, ou null pour une colonne écartée
        allRows.filter { r -> r.count { it.time != null } == 0 }.maxByOrNull { r -> r.count { label(it.box.text) != null } }
            ?.takeIf { r -> r.count { label(it.box.text) != null } >= 3 }
            ?.forEach { t ->
                val l = label(t.box.text) ?: return@forEach
                val c = columnOf(t.box.centerX)
                // Nom bien au-dessus d'une colonne : un nom centré sur deux colonnes (« Fajr » au-dessus de « Begins |
                // Jamaat ») n'étiquette aucune des deux (revue du 12/12).
                if (abs(centers[c] - t.box.centerX) <= spacing * 0.4) labels[c] = l.kind
            }

        // Date de chaque ligne : plusieurs lectures possibles (date complète, colonne du jour du mois, du jour du
        // Ramadan…) ; celle dont les heures collent le mieux au calcul l'emporte (revue du 12/12).
        return dayCandidates(rows, slots, month).mapNotNull { dates -> scan(rows, dates, centers, cells, labels, place, calc) }
            .minByOrNull { it.second }?.first?.map { (ym, days, doubtful) -> TimetableScan(ym, days, doubtful, monthHint(boxes)) }
            .orEmpty()
    }

    /** Écart signé ramené entre −12 h et +12 h, en minutes : 00:10 est à 20 min de 23:50. */
    private fun wrap(m: Int): Int = Math.floorMod(m + 720, 1440) - 720

    /**
     * Lecture des heures avec une date par ligne : par mois, les heures de chaque jour et les cases douteuses, et le
     * coût de la lecture (écart au calcul, plus petit = meilleur) ; null si les colonnes ne ressemblent pas aux prières.
     */
    private fun scan(
        rows: List<List<Token>>,
        dayOf: Map<Int, LocalDate>,
        centers: List<Double>,
        cells: Map<Pair<Int, Int>, Int>,
        labels: Map<Int, PrayerKind?>,
        place: Place,
        calc: CalcSettings,
    ): Pair<List<Triple<YearMonth, Map<Int, Map<PrayerKind, LocalTime>>, Set<Pair<Int, PrayerKind>>>>, Double>? {
        if (dayOf.isEmpty()) return null
        // Heures attendues (calcul de Seli) pour chaque jour lu.
        val expected = dayOf.values.toSet().associateWith { d -> PrayerCalculator.compute(d, place, calc) }
        fun minutesOf(d: LocalDate, k: PrayerKind): Int? = expected[d]?.let { day ->
            day[k].instant.atZone(place.zoneId).toLocalTime().let { it.hour * 60 + it.minute }
        }

        // Valeur lue par (ligne, colonne), en minutes, ramenée à l'heure de 24 h la plus proche du calcul pour [k]
        // (Icha après minuit comprise : 00:10 reste 00:10 près d'un calcul à 23:50).
        fun value(i: Int, c: Int, k: PrayerKind): Int? {
            val raw = cells[i to c] ?: return null
            val d = dayOf[i] ?: return null
            val e = minutesOf(d, k) ?: return raw
            return listOf(raw, (raw + 720) % 1440).minBy { abs(wrap(it - e)) }
        }
        fun cost(c: Int, k: PrayerKind): Double {
            val gaps = dayOf.keys.mapNotNull { i -> value(i, c, k)?.let { v -> minutesOf(dayOf.getValue(i), k)?.let { abs(wrap(v - it)) } } }
            if (gaps.size < rows.size / 3 || gaps.isEmpty()) return Double.MAX_VALUE
            return gaps.sorted()[gaps.size / 2].toDouble()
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
        val (found, total) = listOf(centers.indices.toList(), centers.indices.reversed().toList()).mapNotNull { order -> assign(order, costs) }
            .minByOrNull { it.second } ?: return null
        val mapping = found.toMutableMap()

        // Sans en-tête, une colonne voisine à écart constant est une iqama (après l'adhan) ou un imsak (avant le
        // Fajr). Dhohr, Asr, Maghrib, Icha : l'adhan est la plus tôt des deux. Fajr : entre un imsak et une iqama,
        // c'est celle du milieu ; avec une seule voisine, on ne peut pas trancher et ses cases sont à vérifier
        // (revue du 12/12).
        val doubtful = HashSet<Pair<LocalDate, PrayerKind>>()
        val pos = centers.indices.sortedBy { centers[it] }
        for (k in ORDER.filter { it.isPrayer }) {
            val c = mapping[k] ?: continue
            if (c in labels) continue
            val at = pos.indexOf(c)
            // Voisines à écart constant : colonne → écart (minutes, négatif si elle est plus tôt).
            val linked = listOfNotNull(pos.getOrNull(at - 1), pos.getOrNull(at + 1)).mapNotNull { n ->
                if (n in labels || n in mapping.values) return@mapNotNull null
                val diffs = dayOf.keys.mapNotNull { i -> value(i, n, k)?.let { a -> value(i, c, k)?.let { b -> wrap(a - b) } } }
                if (diffs.size < 5) return@mapNotNull null
                val median = diffs.sorted()[diffs.size / 2]
                if (abs(median) !in 3..45 || diffs.count { abs(it - median) <= 1 } < diffs.size * 0.9) return@mapNotNull null
                n to median
            }
            if (k == PrayerKind.FAJR) {
                val middle = linked.any { it.second < 0 } && linked.any { it.second > 0 }
                if (linked.isNotEmpty() && !middle) dayOf.values.forEach { doubtful += it to k }
            } else {
                val earlier = linked.filter { it.second < 0 }.minByOrNull { it.second }
                earlier?.let { mapping[k] = it.first }
                // Colonne changée, ou voisine proche : l'adhan, ou le coucher du soleil (« Coucher | Maghrib »), le
                // zawal (« Zawal | Dhohr ») ? Cases à vérifier (revue du 12/12).
                if (earlier != null || linked.any { abs(it.second) <= 10 }) dayOf.values.forEach { doubtful += it to k }
            }
        }

        val days = HashMap<LocalDate, Map<PrayerKind, LocalTime>>()
        for ((i, d) in dayOf) {
            val t = mapping.mapNotNull { (k, c) -> value(i, c, k)?.let { m -> k to LocalTime.of(m / 60, m % 60) } }.toMap()
            if (t.isNotEmpty()) days[d] = (days[d].orEmpty() + t)
        }

        // Cases douteuses : loin de leurs voisines, après le décalage habituel de la mosquée sur le calcul ; un jour sans
        // voisine, ou loin du décalage de tout le mois, l'est aussi (revue du 12/12).
        for (k in mapping.keys) {
            val offsets = days.mapNotNull { (d, t) -> t[k]?.let { v -> minutesOf(d, k)?.let { e -> d to wrap(v.hour * 60 + v.minute - e) } } }.toMap()
            val all = offsets.values.sorted()
            for ((d, o) in offsets) {
                val near = (-3L..3L).filter { it != 0L }.mapNotNull { offsets[d.plusDays(it)] }.sorted()
                val odd = near.isEmpty() || abs(o - near[near.size / 2]) > DOUBT ||
                    (all.size >= 5 && abs(o - all[all.size / 2]) > FAR)
                if (odd) doubtful += d to k
            }
        }

        val months = days.keys.map(YearMonth::from).toSortedSet().map { ym ->
            Triple(
                ym,
                days.filterKeys { YearMonth.from(it) == ym }.mapKeys { it.key.dayOfMonth },
                doubtful.filter { YearMonth.from(it.first) == ym }.map { it.first.dayOfMonth to it.second }.toSet(),
            )
        }
        return months to total
    }

    /**
     * Dates possibles des lignes : une par colonne de dates ou de nombres (date complète « 18/02 », jour du mois, jour
     * du Ramadan, date hégirienne…), sinon les lignes dans l'ordre si leur nombre est celui des jours du mois. La
     * lecture qui colle le mieux au calcul l'emporte.
     */
    private fun dayCandidates(rows: List<List<Token>>, slots: List<Int>, month: YearMonth): List<Map<Int, LocalDate>> {
        // Colonnes repérées par leur rang depuis les heures : 0 juste avant la première heure, 1 avant…, −1 juste après
        // la dernière heure. Chaque case donne ses dates possibles : un jour seul peut être de ce mois ou du suivant.
        val byRank = HashMap<Int, MutableList<Pair<Int, List<LocalDate>>>>()
        fun datesOf(t: Token): List<LocalDate> = t.date?.let { (d, m) -> listOfNotNull(dateNear(month, d, m)) }
            ?: listOf(month, month.plusMonths(1)).mapNotNull { ym -> t.number?.takeIf { it <= ym.lengthOfMonth() }?.let(ym::atDay) }
        rows.forEachIndexed { i, r ->
            val first = r.indexOfFirst { it.time != null }
            val last = r.indexOfLast { it.time != null }
            fun dated(t: Token) = t.number != null || t.date != null
            r.take(first).filter(::dated).reversed().forEachIndexed { rank, t -> byRank.getOrPut(rank) { mutableListOf() } += i to datesOf(t) }
            r.drop(last + 1).filter(::dated).forEachIndexed { rank, t -> byRank.getOrPut(-1 - rank) { mutableListOf() } += i to datesOf(t) }
        }
        val enough = maxOf(3, rows.size / 2)
        val out = byRank.toSortedMap().values.filter { it.size >= enough }
            .map { follow(it, slots) }.filter { it.size >= enough }
        if (out.isNotEmpty()) return out
        if (rows.size == month.lengthOfMonth()) return listOf(rows.indices.associateWith { month.atDay(it + 1) })
        return emptyList()
    }

    /**
     * Dates des lignes d'une colonne. Une date lue n'est gardée que si au moins deux lignes proches la confirment (leurs
     * dates à autant de jours d'écart que de lignes) et si elle suit les dates d'avant ; une erreur de lecture (« 3O »
     * pour 30, « 31 » pour 13, « 18/07 » pour 18/02) ne décale ni ne perd les autres jours. Une ligne sans date gardée
     * prend celle que donnent ses deux voisines, si elles s'accordent (revue du 12/12).
     */
    private fun follow(column: List<Pair<Int, List<LocalDate>>>, slots: List<Int>): Map<Int, LocalDate> {
        val out = HashMap<Int, LocalDate>()
        var last: LocalDate? = null
        for ((e, cell) in column.withIndex()) {
            val (i, options) = cell
            val near = (maxOf(0, e - 3)..minOf(column.lastIndex, e + 3)).filter { it != e }.map { column[it] }
            fun support(d: LocalDate) = near.count { (j, other) -> other.any { ChronoUnit.DAYS.between(d, it) == (slots[j] - slots[i]).toLong() } }
            val pick = options.filter { last == null || it > last }.map { it to support(it) }.filter { it.second >= 2 }
                .maxWithOrNull(compareBy<Pair<LocalDate, Int>> { it.second }.thenByDescending { it.first }) ?: continue
            out[i] = pick.first
            last = pick.first
        }
        val known = out.keys.sorted()
        for ((a, b) in known.zipWithNext()) {
            val (da, db) = out.getValue(a) to out.getValue(b)
            if (b - a < 2 || ChronoUnit.DAYS.between(da, db) != (slots[b] - slots[a]).toLong()) continue
            for (i in a + 1 until b) out[i] = da.plusDays((slots[i] - slots[a]).toLong())
        }
        return out
    }

    /** Date du jour [d] du mois [m], dans l'année la plus proche de [month]. */
    private fun dateNear(month: YearMonth, d: Int, m: Int): LocalDate? {
        if (m !in 1..12) return null
        val year = when {
            m < month.monthValue - 6 -> month.year + 1
            m > month.monthValue + 6 -> month.year - 1
            else -> month.year
        }
        return runCatching { LocalDate.of(year, m, d) }.getOrNull()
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

    private class Token(val box: TextBox, val time: Int?, val number: Int?, val date: Pair<Int, Int>? = null)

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
            val date = DATE.matchEntire(b.text.trim())?.groupValues?.let { it[1].toInt() to it[2].toInt() }
            val n = DAY.matchEntire(b.text.trim())?.groupValues?.get(1)?.toIntOrNull()
            listOf(Token(b, null, n, date))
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
        // Hauteur moyenne de la ligne en cours tenue à jour (pas recalculée à chaque morceau : une très longue ligne
        // coûtait n², revue du 12/12).
        var sum = 0L
        for (t in tokens.sortedBy { it.box.centerY }) {
            val row = rows.lastOrNull()
            if (row != null && abs(t.box.centerY - sum.toDouble() / row.size) <= h * 0.5) {
                row += t
                sum += t.box.centerY
            } else {
                rows += mutableListOf(t)
                sum = t.box.centerY.toLong()
            }
        }
        return rows.map { r -> r.sortedBy { it.box.centerX } }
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
