package tech.bagaly.seli.core.timetable

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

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
    /**
     * Imsak de l'affiche, en minutes avant son Fajr (décision de Daouda du 14/12) : seulement une colonne d'imsak
     * nommée, ou sans nom mais entre l'imsak et l'iqama autour du Fajr, à écart constant ; null sinon.
     */
    val imsak: Int? = null,
    /** Iqamas des colonnes nommées « Iqama » ou « Jama'a », par jour du mois ; seulement les cases sûres (24/12). */
    val iqamas: Map<Int, Map<PrayerKind, LocalTime>> = emptyMap(),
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

    // « 18.02.2027 », « 18.02.27 » et « 18.02. » sont des dates, pas 18:02 ni 02:27 : pas d'heure collée à un point
    // (revues du 12/12).
    // « 06:50:00 » (tableur avec les secondes) : 06:50 (5e tour : un CSV d'Excel n'était pas lu du tout).
    private val TIME = Regex("""(?<![\d:.])([01]?\d|2[0-3])\s*[:hH.]\s*([0-5]\d)(?::[0-5]\d)?(?![\d:.])""")

    /** Date ISO d'un tableur : « 2027-03-01 » (5e tour). */
    private val ISO_DATE = Regex("""^(\d{4})[-/.](0?[1-9]|1[0-2])[-/.](0?[1-9]|[12]\d|3[01])$""")
    private val DATE = Regex("""^\D{0,10}?(0?[1-9]|[12]\d|3[01])\s*[/.-]\s*(0?[1-9]|1[0-2])(?:\s*[/.-]\s*(\d{4}|\d{2}))?\D{0,2}$""")
    private val DAY = Regex("""^\D{0,10}?(0?[1-9]|[12]\d|3[01])\D{0,4}$""")
    private val ORDER = PrayerKind.entries

    /**
     * Au-delà, une colonne ne ressemble pas à cette prière (heures de la mosquée et du calcul, en minutes). Le Fajr et
     * l'Icha dépendent des angles de la méthode (une heure d'écart l'été aux hautes latitudes, Icha fixée à 20:00),
     * l'Asr de l'école ; le Chourouq, le Dhohr et le Maghrib n'en dépendent pas (3e tour).
     */
    private fun maxCost(k: PrayerKind): Int = when (k) {
        PrayerKind.FAJR, PrayerKind.ISHA -> 120
        PrayerKind.ASR -> 90
        else -> 45
    }

    /** Prières qui ne dépendent pas de la méthode : elles départagent les dates possibles des lignes. */
    private val ANCHORS = listOf(PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.MAGHRIB)

    /** Écart médian au calcul du Chourouq ou du Maghrib au-delà duquel les dates lues sont douteuses (minutes). */
    private const val ANCHOR_DOUBT = 12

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
    fun readAll(boxes: List<TextBox>, month: YearMonth, place: Place, calc: CalcSettings, nearby: Boolean = true): List<TimetableScan> {
        // Redressée deux fois : la première pente, mesurée sur une page très penchée, est sous-estimée (les voisines trop
        // décalées ne sont pas trouvées) ; la seconde corrige le reste (7e tour).
        val tokens = perspective(straighten(straighten(tokens(boxes))))
        val allRows = rows(tokens)
        val kept = allRows.withIndex().filter { (_, r) -> r.count { it.time != null } >= 4 }
        val rows = kept.map { it.value }
        // Place de chaque ligne dans la page (lignes peu lisibles comprises) : deux lignes de jours qui se suivent
        // sont à un jour d'écart.
        // Rang de chaque ligne d'après sa hauteur et l'écart entre lignes voisines : une ligne illisible laisse un rang
        // vide, mais pas le texte d'un bandeau sur le côté (« 1449 », « Achoura », vraie photo du 12/12).
        val slots = slotsOf(rows)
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
        // Deux heures dans la même case (lignes mêlées) : aucune n'est gardée, la case reste vide (3e tour).
        val clash = HashSet<Pair<Int, Int>>()
        for ((i, t) in times) {
            val key = i to columnOf(t.box.centerX)
            if (cells.put(key, t.time!!) != null) clash += key
        }
        clash.forEach { cells.remove(it) }
        // Colonne écrite sur 24 h (une heure après 13:00) : ses heures ne sont jamais relues sur 12 h (3e tour).
        val fullDay = cells.filterValues { it >= 13 * 60 }.keys.map { it.second }.toSet()

        // En-têtes de colonnes (« Fajr », « Imsak », « Iqama »…), s'il y en a : ils décident. Sans eux, une colonne
        // d'imsak ou d'iqama peut ressembler plus au calcul de l'utilisateur que l'heure d'adhan de la mosquée.
        val spacing = centers.zipWithNext { a, b -> b - a }.minOrNull() ?: width.toDouble()
        val labels = HashMap<Int, PrayerKind?>() // colonne → prière, ou null pour une colonne écartée
        val imsakColumns = HashSet<Int>() // colonnes nommées « Imsak » (écartées, mais leur écart au Fajr est lu)
        val iqamaColumns = HashMap<Int, PrayerKind?>() // colonnes nommées « Iqama » → prière si le nom la dit aussi
        // Texte de chaque colonne dans une ligne d'en-tête, mots d'une même case réunis (« Fajr Jamaat » lu en deux
        // mots par la photo, 5e tour). Nom bien au-dessus d'une colonne : un nom centré sur deux colonnes (« Fajr »
        // au-dessus de « Begins | Jamaat ») n'étiquette aucune des deux (revue du 12/12).
        fun headerOf(r: List<Token>): Map<Int, Label> = r.mapNotNull { t ->
            val c = columnOf(t.box.centerX)
            if (abs(centers[c] - t.box.centerX) <= spacing * 0.4) c to t.box.text else null
        }.groupBy({ it.first }, { it.second }).mapNotNull { (c, words) -> label(words.joinToString(" "))?.let { c to it } }.toMap()
        val firstData = kept.firstOrNull()?.index ?: 0
        val headerRows = allRows.withIndex().filter { (i, r) -> i < firstData && r.none { it.time != null } }.map { (i, r) -> i to headerOf(r) }
        headerRows.maxByOrNull { it.second.size }?.takeIf { it.second.size >= 3 }?.let { (at, main) ->
            main.forEach { (c, l) ->
                labels[c] = l.kind
                if (l.imsak) imsakColumns += c
                if (l.iqama) iqamaColumns[c] = l.iqamaOf
            }
            // En-tête sur deux niveaux (« Fajr » au-dessus de « Begins | Jamaat »), lignes collées : une colonne écartée
            // par l'autre ligne (iqama, jama'a) l'est aussi ; une colonne sans nom prend celui de l'autre ligne (5e tour).
            // Seulement une vraie ligne d'en-têtes : des cases étroites, la plupart au-dessus d'une colonne (6e tour : une
            // note « Iqama : 15 min après l'adhan » au-dessus du tableau écartait une colonne, page perdue).
            fun cellLike(r: List<Token>) = r.all { t ->
                label(t.box.text) != null || t.box.text.lowercase().split(Regex("[^\\p{L}\\d]+")).filter { it.isNotEmpty() }.all { it in SUB_HEADERS }
            }
            for ((i, other) in headerRows) if (abs(i - at) == 1 && cellLike(allRows[i])) other.forEach { (c, l) ->
                if (l.kind == null || c !in labels) labels[c] = l.kind
                if (l.imsak) imsakColumns += c
                // « Iqama » au-dessus de « Fajr » : la ligne principale dit de quelle prière.
                if (l.iqama) iqamaColumns[c] = l.iqamaOf ?: main[c]?.kind
            }
        }

        // Date de chaque ligne : plusieurs lectures possibles (date complète, colonne du jour du mois, du jour du
        // Ramadan…, mois voisins) ; celles que contredisent les jours de la semaine écrits sont écartées, puis celle
        // dont le Chourouq, le Dhohr et le Maghrib collent le mieux au calcul l'emporte (3e tour).
        // Jour de la semaine de chaque ligne, lu dans la zone des dates : avant les heures, ou après elles dans la case
        // du jour (affiche de droite à gauche) ; pas dans une colonne de notes (« Mon cours », 4e tour).
        val weekdays = rows.map { r ->
            val first = r.indexOfFirst { it.time != null }.let { if (it < 0) r.size else it }
            val last = r.indexOfLast { it.time != null }
            val zone = r.take(first) + r.drop(last + 1).filter { it.number != null || it.date != null }
            // « Mar » seul est mardi ou March (« 1 Mar | Mon » lu mot à mot) : un autre jour écrit l'emporte (5e tour).
            zone.firstOrNull { it.weekday != null && it.box.text.trim().trimEnd('.').lowercase() != "mar" }?.weekday
                ?: zone.firstNotNullOfOrNull { it.weekday }
        }
        val datings = dayCandidates(rows, slots, month, nearby, spacing)
        // Toutes contredites par les jours de la semaine (mal lus) : relues sans ce contrôle, tout à vérifier (4e tour).
        val agreeing = datings.filter { agrees(it.days, weekdays) }
        val checkedOut = agreeing.isEmpty() && datings.isNotEmpty()
        val read = (if (checkedOut) datings else agreeing)
            .mapNotNull { dating -> scan(rows, dating, centers, cells, fullDay, labels, imsakColumns, iqamaColumns, place, calc)?.let { dating to it } }
            // À égalité, la lecture qui date le plus de lignes (le 31 du mois).
            .sortedWith(compareBy<Pair<Dating, Reading>> { it.second.score }.thenByDescending { it.first.days.size })
        // Dates complètes écrites : préférées, mais seulement si le Chourouq et le Maghrib collent au calcul (5e tour :
        // une colonne hégirienne « 22/09 » faisait lire une affiche de mars comme septembre, sans doute).
        val chosen = read.firstOrNull { it.first.written && it.second.anchorGap <= ANCHOR_DOUBT }
            ?: read.firstOrNull { !it.first.written } ?: read.firstOrNull() ?: return emptyList()
        val (bestDating, best) = chosen
        // Dates confirmées par l'affiche elle-même : dates complètes écrites, ou jours de la semaine qui collent.
        // Jamais si le Chourouq ou le Maghrib s'écartent du calcul : les jours de la semaine de février et de mars 2027
        // tombent pareil, une affiche de mars lue comme février était « confirmée » (5e tour).
        val confirmed = (bestDating.written || weekdaysConfirm(bestDating.days, weekdays)) && best.anchorGap <= ANCHOR_DOUBT
        // Une autre lecture des dates, aussi bonne, plausible elle aussi, et nettement différente : on ne peut pas
        // trancher, tout est à vérifier (3e tour ; 5e tour : à Abidjan, mars à 13 min du calcul rendait avril douteux).
        // Mois écrit sur la page (titre) et lu : une lecture d'un autre mois n'est pas une rivale (5e tour : affiches
        // d'Abidjan, où deux mois voisins ont presque les mêmes heures, toutes à vérifier).
        fun firstMonth(d: Dating) = d.days.values.minOrNull()?.let(YearMonth::from)
        val titled = monthHint(boxes) == month.month && firstMonth(bestDating) == month
        val rival = !confirmed && read.any { (d, r) ->
            d !== bestDating && r.score <= best.score + 3 && r.anchorGap <= ANCHOR_DOUBT && bestDating.days.count { (i, date) -> d.days[i] != date } >= 3 &&
                !(titled && firstMonth(d) != month)
        }
        // Mois quitté sans rien d'écrit qui le confirme (affiche de juin lue comme juillet, 4e tour).
        val moved = nearby && !confirmed && bestDating.days.values.minOrNull()?.let(YearMonth::from) != month
        val unsure = rival || moved || checkedOut || !bestDating.sure || (!confirmed && best.anchorGap > ANCHOR_DOUBT)
        return best.months.map { (ym, days, doubtful) ->
            val all = if (unsure) days.flatMap { (d, t) -> t.keys.map { d to it } }.toSet() else doubtful
            val iqamas = best.iqamas.filterKeys { YearMonth.from(it) == ym }.mapKeys { it.key.dayOfMonth }
            TimetableScan(ym, days, all, monthHint(boxes), best.imsak, iqamas)
        }
    }

    /**
     * Dates des lignes ([days] : ligne → date) ; [sure] faux si elles n'ont pas été lues (lignes prises dans l'ordre),
     * [written] vrai si elles viennent de dates complètes écrites (jour et mois).
     */
    private class Dating(val days: Map<Int, LocalDate>, val sure: Boolean = true, val written: Boolean = false)

    /** Lecture d'une page avec une datation : mois lus, coût (plus petit = meilleur), écart au calcul des repères. */
    private class Reading(
        val months: List<Triple<YearMonth, Map<Int, Map<PrayerKind, LocalTime>>, Set<Pair<Int, PrayerKind>>>>,
        val score: Double,
        val anchorGap: Double,
        val imsak: Int? = null,
        val iqamas: Map<LocalDate, Map<PrayerKind, LocalTime>> = emptyMap(),
    )

    /** Les jours de la semaine écrits ne contredisent pas les dates : au plus un sur trois qui ne colle pas. */
    private fun agrees(days: Map<Int, LocalDate>, weekdays: List<DayOfWeek?>): Boolean {
        val checked = days.mapNotNull { (i, d) -> weekdays.getOrNull(i)?.let { it == d.dayOfWeek } }
        return checked.size < 3 || checked.count { !it } * 3 <= checked.size
    }

    /** Au moins la moitié des lignes datées ont un jour de la semaine écrit, et ils collent (un sur dix d'erreur). */
    private fun weekdaysConfirm(days: Map<Int, LocalDate>, weekdays: List<DayOfWeek?>): Boolean {
        val checked = days.mapNotNull { (i, d) -> weekdays.getOrNull(i)?.let { it == d.dayOfWeek } }
        return checked.size >= maxOf(3, days.size / 2) && checked.count { !it } * 10 <= checked.size
    }

    /**
     * Photo prise d'en bas ou d'en haut : le tableau est plus étroit en haut qu'en bas, et les colonnes des bords se
     * mêlaient (au-delà de 10 %, rien n'était lu, 5e tour). La largeur et le milieu des lignes complètes (le plus
     * d'heures) sont suivis de haut en bas ; chaque ligne est ramenée à la largeur du milieu de la page.
     */
    private fun perspective(tokens: List<Token>): List<Token> {
        val full = rows(tokens).map { r -> r.filter { it.time != null } }.filter { it.size >= 4 }
        if (full.size < 6) return tokens
        val most = full.groupingBy { it.size }.eachCount().maxBy { it.value }.key
        val lines = full.filter { it.size == most }.map { r ->
            Triple(r.map { it.box.centerY }.average(), (r.last().box.centerX - r.first().box.centerX).toDouble(), (r.last().box.centerX + r.first().box.centerX) / 2.0)
        }
        if (lines.size < 6) return tokens
        fun fit(lines: List<Triple<Double, Double, Double>>, v: (Triple<Double, Double, Double>) -> Double): Pair<Double, Double> {
            val my = lines.map { it.first }.average()
            val mv = lines.map(v).average()
            val sxx = lines.sumOf { (it.first - my) * (it.first - my) }
            if (sxx == 0.0) return mv to 0.0
            return (mv to lines.sumOf { (it.first - my) * (v(it) - mv) } / sxx)
        }
        val my = lines.map { it.first }.average()
        val (width, grow) = fit(lines) { it.second }
        val (middle, drift) = fit(lines) { it.third }
        val span = lines.maxOf { it.first } - lines.minOf { it.first }
        if (width <= 0 || abs(grow * span) / width < 0.03) return tokens
        // La largeur change de façon régulière sur toute la hauteur : deux tableaux de largeurs différentes l'un sous
        // l'autre ne sont pas une perspective (6e tour : page perdue).
        val (upper, lower) = lines.sortedBy { it.first }.let { it.take(it.size / 2) to it.drop(it.size / 2) }
        if (upper.size >= 3 && lower.size >= 3 && listOf(upper, lower).any { half -> fit(half) { it.second }.second.let { it * grow <= 0 || abs(it) < abs(grow) * 0.4 } }) return tokens
        return tokens.map { t ->
            val y = t.box.centerY - my
            val f = ((width + grow * y) / width).coerceIn(0.5, 2.0)
            val c = middle + drift * y
            val x = middle + (t.box.centerX - c) / f
            val half = (t.box.right - t.box.left) / (2 * f)
            Token(t.box.copy(left = (x - half).roundToInt(), right = (x + half).roundToInt()), t.time, t.number, t.date, t.weekday)
        }
    }

    /**
     * Photo penchée : les heures d'une même ligne montent ou descendent de gauche à droite, et la fin d'une ligne se
     * mêlait au début de la suivante (heures du jour voisin, 3e tour). La pente est mesurée entre heures voisines d'une
     * même ligne, puis la page est redressée : décalage vertical proportionnel à x, et horizontal proportionnel à y (les
     * colonnes d'une page haute se fondaient, 4e tour).
     */
    private fun straighten(tokens: List<Token>): List<Token> {
        val times = tokens.filter { it.time != null }
        if (times.size < 10) return tokens
        val h = times.map { it.box.height }.sorted()[times.size / 2]
        val w = times.map { it.box.right - it.box.left }.sorted()[times.size / 2].coerceAtLeast(1)
        // Heure voisine à droite sur la même ligne.
        val next = HashMap<Token, Token>()
        for (t in times) times.filter { u ->
            val dx = u.box.centerX - t.box.centerX
            dx > w / 2 && dx <= w * 4 && abs(u.box.centerY - t.box.centerY) < h * 0.6
        }.minByOrNull { it.box.centerX }?.let { next[t] = it }
        // Pente de chaque heure à la dernière heure de sa ligne (de voisine en voisine), avec la hauteur où elle est
        // mesurée : sur une longue base, le décalage propre à une colonne (police, gras) et l'arrondi au pixel pèsent
        // peu (7e tour : entre deux voisines, la pente médiane sautait d'un tiers de page à l'autre, lignes mêlées en
        // bas d'une page serrée penchée de 3 à 4,5°).
        fun sample(t: Token, long: Boolean): Pair<Int, Double>? {
            var u = next[t] ?: return null
            if (long) for (step in 0 until 12) u = next[u] ?: break
            val dx = u.box.centerX - t.box.centerX
            if (long && dx < w * 2.5) return null
            return t.box.centerY to (u.box.centerY - t.box.centerY).toDouble() / dx
        }
        val samples = (times.mapNotNull { sample(it, true) }.takeIf { it.size >= 10 } ?: times.mapNotNull { sample(it, false) }).sortedBy { it.first }
        if (samples.size < 10) return tokens
        // Photo prise de biais : la pente change du haut au bas de la page (1,7° en haut, 4,4° en bas sur une vraie
        // photo, 12/12). Pente médiane par tiers de la page, puis droite entre le tiers du haut et celui du bas.
        val thirds = samples.chunked((samples.size + 2) / 3).filter { it.size >= 4 }.map { part ->
            part[part.size / 2].first.toDouble() to part.map { it.second }.sorted()[part.size / 2]
        }
        val middle = samples.map { it.second }.sorted()[samples.size / 2]
        val (y0, s0) = thirds.firstOrNull() ?: (0.0 to middle)
        val (y1, s1) = thirds.lastOrNull() ?: (0.0 to middle)
        val change = if (thirds.size >= 2 && y1 > y0) (s1 - s0) / (y1 - y0) else 0.0
        val base = if (change == 0.0) middle else s0 - change * y0
        fun slopeAt(y: Int) = base + change * y
        if (thirds.all { abs(it.second) < 0.003 } && abs(middle) < 0.003) return tokens
        return tokens.map { t ->
            val slope = slopeAt(t.box.centerY)
            val dy = (slope * t.box.centerX).roundToInt()
            val dx = (slope * t.box.centerY).roundToInt()
            Token(t.box.copy(left = t.box.left + dx, right = t.box.right + dx, top = t.box.top - dy, bottom = t.box.bottom - dy), t.time, t.number, t.date, t.weekday)
        }
    }

    /**
     * Rang de chaque ligne du tableau : l'écart à la ligne précédente divisé par l'écart habituel autour d'elle (médiane
     * des écarts voisins), arrondi ; 1 pour deux lignes qui se suivent, 2 s'il en manque une entre elles.
     */
    private fun slotsOf(rows: List<List<Token>>): List<Int> {
        if (rows.isEmpty()) return emptyList()
        val ys = rows.map { r -> r.filter { it.time != null }.map { it.box.centerY }.sorted().let { it[it.size / 2].toDouble() } }
        val gaps = ys.zipWithNext { a, b -> b - a }
        val out = ArrayList<Int>(rows.size)
        out += 0
        for ((i, gap) in gaps.withIndex()) {
            // Écart habituel : le quart le plus petit des écarts voisins, pas leur médiane (7e tour : une ligne sur deux
            // illisible faisait prendre deux lignes pour l'écart habituel, les jours ne se suivaient plus, lignes perdues).
            val near = gaps.subList(maxOf(0, i - 4), minOf(gaps.size, i + 5)).sorted()
            val pitch = near[(near.size - 1) / 4].coerceAtLeast(1.0)
            out += out.last() + maxOf(1, (gap / pitch).roundToInt())
        }
        return out
    }

    /** Écart signé ramené entre −12 h et +12 h, en minutes : 00:10 est à 20 min de 23:50. */
    private fun wrap(m: Int): Int = Math.floorMod(m + 720, 1440) - 720

    /**
     * Lecture des heures avec une date par ligne : par mois, les heures de chaque jour et les cases douteuses, et le
     * coût de la lecture (écart au calcul, plus petit = meilleur) ; null si les colonnes ne ressemblent pas aux prières.
     */
    private fun scan(
        rows: List<List<Token>>,
        dating: Dating,
        centers: List<Double>,
        cells: Map<Pair<Int, Int>, Int>,
        fullDay: Set<Int>,
        labels: Map<Int, PrayerKind?>,
        imsakColumns: Set<Int>,
        iqamaColumns: Map<Int, PrayerKind?>,
        place: Place,
        calc: CalcSettings,
    ): Reading? {
        val dayOf = dating.days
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
            if (c in fullDay) return raw
            return listOf(raw, (raw + 720) % 1440).minBy { abs(wrap(it - e)) }
        }
        fun cost(c: Int, k: PrayerKind): Double {
            val gaps = dayOf.keys.mapNotNull { i -> value(i, c, k)?.let { v -> minutesOf(dayOf.getValue(i), k)?.let { abs(wrap(v - it)) } } }
            if (gaps.size < rows.size / 3 || gaps.isEmpty()) return Double.MAX_VALUE
            return gaps.sorted()[gaps.size / 2].toDouble()
        }

        // Prière → colonne, dans l'ordre des colonnes (de gauche à droite, ou l'inverse), colonnes en trop sautées.
        // Même nom sur plusieurs colonnes (« Asr Mithl 1 | Asr Mithl 2 ») : le calcul de l'utilisateur (son école)
        // départage ; la première n'est plus prise d'office (5e tour).
        val repeated = labels.values.filterNotNull().groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        // Plusieurs prières nommées deux fois : bloc des débuts puis bloc des jama'as (6e tour : la jama'a de l'Icha ou
        // de l'Asr, plus proche du calcul, était prise sans doute). Le premier bloc est pris, comme avant le 5e tour ;
        // l'autre colonne n'est plus départagée par le calcul mais rend la case douteuse si elle colle mieux.
        val twins = if (repeated.size >= 2) emptySet() else repeated
        val costs = centers.indices.map { c ->
            ORDER.map { k ->
                when {
                    c !in labels -> cost(c, k)
                    labels[c] == k -> if (k in twins) minOf(cost(c, k), maxCost(k).toDouble()) else 0.0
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
        // Colonne d'imsak sans nom : la plus proche avant le Fajr, quand le Fajr est entre elle et une iqama (14/12).
        var unnamedImsak: Int? = null
        for (k in ORDER.filter { it.isPrayer }) {
            val c = mapping[k] ?: continue
            if (c in labels) {
                // Deux colonnes du même nom aussi proches du calcul l'une que l'autre : à vérifier.
                // Blocs : seulement une colonne du même nom voisine (« Asr Mithl 1 | Asr Mithl 2 » dans le bloc des débuts).
                if (k in repeated && labels.any { (n, l) ->
                        n != c && l == k && cost(n, k) < cost(c, k) + 15 && (k in twins || abs(pos.indexOf(n) - pos.indexOf(c)) == 1)
                    }) dayOf.values.forEach { doubtful += it to k }
                continue
            }
            // Colonnes à écart constant, voisines ou non (bloc des adhans puis bloc des iqamas, 3e tour) : colonne →
            // écart (minutes, négatif si elle est plus tôt).
            val linked = pos.filter { it != c }.mapNotNull { n ->
                if (n in labels || n in mapping.values) return@mapNotNull null
                // Colonne sur 24 h liée à une colonne relue sur 12 h : l'iqama du Fajr (06:1x) prise pour 18:1x se
                // liait au Maghrib (4e tour).
                if (c in fullDay && n !in fullDay) return@mapNotNull null
                val diffs = dayOf.keys.mapNotNull { i -> value(i, n, k)?.let { a -> value(i, c, k)?.let { b -> wrap(a - b) } } }
                if (diffs.size < 5) return@mapNotNull null
                val median = diffs.sorted()[diffs.size / 2]
                if (abs(median) !in 3..45 || diffs.count { abs(it - median) <= 1 } < diffs.size * 0.9) return@mapNotNull null
                n to median
            }
            if (k == PrayerKind.FAJR) {
                val middle = linked.any { it.second < 0 } && linked.any { it.second > 0 }
                if (linked.isNotEmpty() && !middle) dayOf.values.forEach { doubtful += it to k }
                if (middle) unnamedImsak = linked.filter { it.second < 0 }.maxByOrNull { it.second }?.first
            } else {
                val earlier = linked.filter { it.second < 0 }.minByOrNull { it.second }
                earlier?.let { mapping[k] = it.first }
                // Colonne changée, ou voisine proche : l'adhan, ou le coucher du soleil (« Coucher | Maghrib »), le
                // zawal (« Zawal | Dhohr ») ? Cases à vérifier (revue du 12/12).
                val sunsetLike = k == PrayerKind.DHUHR || k == PrayerKind.MAGHRIB
                if (earlier != null || (sunsetLike && linked.any { abs(it.second) <= 10 })) dayOf.values.forEach { doubtful += it to k }
            }
            // Fajr et Icha dépendent des angles : loin du calcul, ou avec une autre colonne libre qui pourrait l'être
            // (imsak à angle, iqama par paliers, du même côté que la colonne prise), on ne peut pas trancher : à
            // vérifier (4e tour : iqama prise pour le Fajr sans doute en été).
            if (k == PrayerKind.FAJR || k == PrayerKind.ISHA) {
                val at = mapping[k] ?: continue
                val neighbour = (if (k == PrayerKind.FAJR) listOf(PrayerKind.SUNRISE, PrayerKind.DHUHR) else listOf(PrayerKind.MAGHRIB))
                    .firstNotNullOfOrNull { mapping[it] }
                val side = neighbour?.let { (pos.indexOf(at) - pos.indexOf(it)).sign }
                val linkedCols = linked.map { it.first }.toSet()
                val other = pos.any { n ->
                    n != at && n !in labels && n !in mapping.values && n !in linkedCols &&
                        !(at in fullDay && n !in fullDay) &&
                        (side == null || (pos.indexOf(n) - pos.indexOf(neighbour)).sign == side) &&
                        cost(n, k) <= maxCost(k)
                }
                if (other || cost(at, k) > 45) dayOf.values.forEach { doubtful += it to k }
            }
            // L'Asr dépend de l'école : une autre colonne libre entre le Dhohr et le Maghrib qui pourrait l'être (Asr
            // Mithl 1 et jama'a arrondie, utilisateur hanafite), on ne peut pas trancher : à vérifier (5e tour).
            if (k == PrayerKind.ASR) {
                val at = mapping[k] ?: continue
                val lo = mapping[PrayerKind.DHUHR]?.let(pos::indexOf) ?: continue
                val hi = mapping[PrayerKind.MAGHRIB]?.let(pos::indexOf) ?: continue
                val linkedCols = linked.map { it.first }.toSet()
                val other = pos.any { n ->
                    n != at && n !in labels && n !in mapping.values && n !in linkedCols &&
                        pos.indexOf(n) in minOf(lo, hi)..maxOf(lo, hi) && cost(n, k) <= maxCost(k)
                }
                if (other) dayOf.values.forEach { doubtful += it to k }
            }
        }

        val days = HashMap<LocalDate, Map<PrayerKind, LocalTime>>()
        for ((i, d) in dayOf) {
            val t = mapping.mapNotNull { (k, c) -> value(i, c, k)?.let { m -> k to LocalTime.of(m / 60, m % 60) } }.toMap()
            if (t.isNotEmpty()) days[d] = (days[d].orEmpty() + t)
        }

        // Cases douteuses : loin de leurs voisines, après le décalage habituel de la mosquée sur le calcul ; un jour sans
        // voisine, ou loin du décalage de tout le mois, l'est aussi (revue du 12/12).
        // Une case n'est douteuse par ses voisines que si elle rompt aussi la suite des heures de l'affiche elle-même
        // (changement d'heure compté) : la règle des hautes latitudes du calcul fait des sauts que l'affiche n'a pas
        // (3e tour : doutes à tort à Lille en été).
        fun shift(d: LocalDate) = place.zoneId.rules.getOffset(d.atTime(12, 0)).totalSeconds / 60
        for (k in mapping.keys) {
            val own = days.mapNotNull { (d, t) -> t[k]?.let { v -> d to v.hour * 60 + v.minute - shift(d) } }.toMap()
            val offsets = days.mapNotNull { (d, t) -> t[k]?.let { v -> minutesOf(d, k)?.let { e -> d to wrap(v.hour * 60 + v.minute - e) } } }.toMap()
            val all = offsets.values.sorted()
            // Chourouq nettement après le lever calculé (une mosquée l'avance par précaution, jamais ne le retarde) :
            // Ichraq ou Doha (lever + 10 à 20 min) pris pour lui ? À vérifier (5e tour).
            // Comparé au lever astronomique, sans les ajustements de la méthode ou de l'utilisateur (6e tour : Diyanet
            // avance le lever de 7 min, tout le Chourouq d'une affiche ordinaire était à vérifier).
            if (k == PrayerKind.SUNRISE) {
                val late = days.mapNotNull { (d, t) ->
                    val v = t[k] ?: return@mapNotNull null
                    PrayerCalculator.compute(d, place, CalcSettings(method = Method.MWL))?.let { day ->
                        day[k].instant.atZone(place.zoneId).toLocalTime().let { e -> wrap(v.hour * 60 + v.minute - e.hour * 60 - e.minute) }
                    }
                }.sorted()
                if (late.isNotEmpty() && late[late.size / 2] > 6) days.keys.forEach { doubtful += it to k }
            }
            // Calcul sans saut d'un jour à l'autre : l'écart à tout le mois a un sens.
            val smooth = days.keys.sorted().zipWithNext().all { (a, b) ->
                val ea = minutesOf(a, k)?.minus(shift(a))
                val eb = minutesOf(b, k)?.minus(shift(b))
                ea == null || eb == null || abs(wrap(eb - ea)) <= 5
            }
            fun ownOdd(d: LocalDate, v: Int, limit: Int = DOUBT): Boolean {
                fun at(n: Long) = own[d.plusDays(n)]
                val guess = when {
                    at(-1) != null && at(1) != null -> (at(-1)!! + at(1)!!) / 2.0
                    at(-1) != null && at(-2) != null -> 2.0 * at(-1)!! - at(-2)!!
                    at(1) != null && at(2) != null -> 2.0 * at(1)!! - at(2)!!
                    else -> return true
                }
                return abs(wrap((v - guess).roundToInt())) > limit
            }
            for ((d, o) in offsets) {
                val near = (-3L..3L).filter { it != 0L }.mapNotNull { offsets[d.plusDays(it)] }.sorted()
                val odd = near.isEmpty() ||
                    // La suite de l'affiche ne sert qu'à excuser un saut du calcul (4e tour : erreurs de 5 min muettes).
                    (abs(o - near[near.size / 2]) > DOUBT && (smooth || ownOdd(d, own.getValue(d)))) ||
                    // Chiffre mal lu (2 et 7, 3 et 8, 4 et 9 : 5 min d'écart) : 4 min seulement après l'arrondi des
                    // minutes ; à vérifier s'il rompt à la fois ses voisines et la suite de l'affiche (5e tour).
                    (abs(o - near[near.size / 2]) > DOUBT - 1 && ownOdd(d, own.getValue(d), DOUBT - 1)) ||
                    (smooth && all.size >= 5 && abs(o - all[all.size / 2]) > FAR)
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
        // Score : écart au calcul des prières qui ne dépendent pas de la méthode (45 si l'une n'est pas placée) ; le reste
        // ne fait que départager (4e tour : le Fajr et l'Icha d'une méthode éloignée faisaient lire juin comme juillet).
        val anchors = ANCHORS.map { k -> mapping[k]?.let { cost(it, k) }?.takeIf { it < Double.MAX_VALUE } ?: 45.0 }
        val anchorGap = listOfNotNull(mapping[PrayerKind.SUNRISE]?.let { cost(it, PrayerKind.SUNRISE) }, mapping[PrayerKind.MAGHRIB]?.let { cost(it, PrayerKind.MAGHRIB) })
            .filter { it < Double.MAX_VALUE }.maxOrNull() ?: 0.0
        // Imsak de l'affiche : écart au Fajr constant (à 1 min près, neuf jours sur dix), dans les limites du réglage de
        // Seli. Un imsak à angle (écart qui change) ou douteux n'est pas proposé.
        val imsak = mapping[PrayerKind.FAJR]?.let { fajr ->
            val column = imsakColumns.singleOrNull() ?: unnamedImsak ?: return@let null
            val gaps = dayOf.keys.mapNotNull { i -> value(i, fajr, PrayerKind.FAJR)?.let { f -> value(i, column, PrayerKind.FAJR)?.let { m -> wrap(f - m) } } }
            if (gaps.size < 5) return@let null
            val median = gaps.sorted()[gaps.size / 2]
            median.takeIf { m -> m in 1..IMSAK_MAX && gaps.count { abs(it - m) <= 1 } >= gaps.size * 0.9 }
        }
        val rowOf = dayOf.entries.associate { (row, date) -> date to row }
        val iqamas = IqamaColumns(iqamaColumns, mapping, pos).read(days) { column, prayer, date ->
            value(rowOf.getValue(date), column, prayer)?.let { LocalTime.of(it / 60, it % 60) }
        }
        return Reading(months, anchors.sum() + 0.1 * total, anchorGap, imsak, iqamas)
    }

    /**
     * Dates possibles des lignes : une par colonne de dates ou de nombres (date complète « 18/02 », jour du mois, jour
     * du Ramadan, date hégirienne…), sinon les lignes dans l'ordre si leur nombre est celui des jours du mois. La
     * lecture qui colle le mieux au calcul l'emporte.
     */
    private fun dayCandidates(rows: List<List<Token>>, slots: List<Int>, month: YearMonth, nearby: Boolean, spacing: Double): List<Dating> {
        // Colonnes repérées par leur place (x), avant la première heure ou après la dernière. Pas par leur rang depuis
        // les heures (6e tour : une colonne du jour du Ramadan vide avant le début du Ramadan mêlait ses nombres au jour
        // du mois, février lu comme mars et avril sans doute).
        val outside = ArrayList<Pair<Int, Token>>()
        rows.forEachIndexed { i, r ->
            val first = r.indexOfFirst { it.time != null }
            val last = r.indexOfLast { it.time != null }
            fun dated(t: Token) = t.number != null || t.date != null
            (r.take(first) + r.drop(last + 1)).filter(::dated).forEach { outside += i to it }
        }
        val near = ArrayList<MutableList<Pair<Int, Token>>>()
        var lastX = 0
        for ((i, t) in outside.sortedBy { it.second.box.centerX }) {
            if (near.isEmpty() || t.box.centerX - lastX > spacing / 2) near += mutableListOf<Pair<Int, Token>>()
            lastX = t.box.centerX
            near.last() += i to t
        }
        // Colonnes étroites côte à côte (« jour du Ramadan | jour du mois », plus proches que la moitié de l'écart entre
        // colonnes d'heures) : un groupe où plusieurs lignes ont deux nombres est coupé au plus grand écart en x (7e tour :
        // les deux colonnes mêlées, février lu comme janvier et février, tout à vérifier).
        fun split(g: List<Pair<Int, Token>>): List<List<Pair<Int, Token>>> {
            if (g.size < 4 || g.groupingBy { it.first }.eachCount().count { it.value > 1 } < 3) return listOf(g)
            val cut = (1 until g.size).maxBy { g[it].second.box.centerX - g[it - 1].second.box.centerX }
            return split(g.subList(0, cut)) + split(g.subList(cut, g.size))
        }
        val byRank = HashMap<Int, MutableList<Pair<Int, Token>>>()
        for ((group, g) in near.flatMap(::split).withIndex()) {
            val kept = byRank.getOrPut(group) { mutableListOf() }
            for ((i, t) in g) if (kept.none { it.first == i }) kept += i to t
            kept.sortBy { it.first }
        }
        // Mois de la première ligne : celui donné, et ses voisins (titre illisible, affiche du mois suivant
        // photographiée avant le 1er, 3e tour), sauf si l'utilisateur l'a choisi.
        val bases = if (nearby) listOf(month, month.minusMonths(1), month.plusMonths(1)) else listOf(month)
        val enough = maxOf(3, rows.size / 2)
        val columns = byRank.toSortedMap().values.filter { it.size >= enough }
        fun options(column: List<Pair<Int, Token>>, base: YearMonth) = column.map { (i, t) ->
            // Une date écrite (année comprise si elle l'est ; sinon l'année d'avant, celle-ci ou la suivante, pour un
            // tableau d'un an), ou un jour seul, de ce mois ou du suivant.
            i to (t.date?.let { (d, m, y) ->
                (if (y != null) listOf(y) else listOf(base.year - 1, base.year, base.year + 1)).mapNotNull { runCatching { LocalDate.of(it, m, d) }.getOrNull() }
            } ?: listOf(base, base.plusMonths(1)).mapNotNull { ym -> t.number?.takeIf { it <= ym.lengthOfMonth() }?.let(ym::atDay) })
        }
        // Une colonne de dates complètes écrites l'emporte sur les colonnes de nombres (jour du Ramadan, 4e tour).
        val writtenColumns = columns.filter { c -> c.count { it.second.date != null } >= enough }
        val writtenDates = writtenColumns
            .mapNotNull { c -> follow(options(c, month), slots, month.atDay(1)).takeIf { it.size >= enough } }
        // Les colonnes de nombres sont lues aussi : la lecture choisit (dates écrites préférées si elles collent).
        val found = ArrayList<Pair<Int, Map<Int, LocalDate>>>() // colonne → dates
        for ((ci, column) in columns.withIndex()) for (base in bases) {
            if (column in writtenColumns) continue
            follow(options(column, base), slots, base.atDay(1)).takeIf { it.size >= enough }?.let { found += ci to it }
        }
        // Colonne du jour hégirien : ses nombres sont le jour hégirien des dates lues dans une autre colonne ; elle
        // ne date pas les lignes (4e tour : dates décalées de deux jours sans doute en décembre).
        fun hijriOf(ci: Int, dates: Map<Int, LocalDate>): Boolean {
            val values = columns[ci].mapNotNull { (i, t) -> t.number?.let { n -> dates[i]?.let { it to n } } }
            if (values.size < enough) return false
            return (-2L..2L).any { k ->
                values.count { (d, n) ->
                    runCatching { java.time.chrono.HijrahDate.from(d.plusDays(k)).get(java.time.temporal.ChronoField.DAY_OF_MONTH) }.getOrNull() == n
                } >= values.size * 0.8
            }
        }
        val hijri = columns.indices.filter { b ->
            found.any { (a, dates) -> a != b && hijriOf(b, dates) && found.none { (b2, other) -> b2 == b && hijriOf(a, other) } }
        }.toSet()
        val out = found.filter { it.first !in hijri }.map { it.second }.distinct()
        // Colonne hégirienne « jj/mm » : ses jour et mois sont la date hégirienne des dates d'une autre colonne ; ce ne
        // sont pas des dates (6e tour : à Abidjan, septembre lu comme avril sans doute, le lever et le coucher y
        // changent peu d'un mois à l'autre).
        fun hijriDm(w: Map<Int, LocalDate>, dates: Map<Int, LocalDate>): Boolean {
            val both = w.keys.filter { it in dates }
            if (both.size < enough) return false
            return (-2L..2L).any { k ->
                both.count { i ->
                    runCatching { java.time.chrono.HijrahDate.from(dates.getValue(i).plusDays(k)) }.getOrNull()?.let { h ->
                        h.get(java.time.temporal.ChronoField.DAY_OF_MONTH) == w.getValue(i).dayOfMonth && h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR) == w.getValue(i).monthValue
                    } == true
                } >= both.size * 0.8
            }
        }
        val written = writtenDates.filter { w -> (writtenDates.filter { it !== w } + out).none { hijriDm(w, it) } }.distinct().map { Dating(it, written = true) }
        if (written.isNotEmpty() || out.isNotEmpty()) return written + out.map { Dating(it) }
        // Aucune date lue : les lignes dans l'ordre, seulement si elles se suivent sans trou et font le mois ; toutes
        // les cases sont alors à vérifier (3e tour : une ligne manquante décalait tout le reste du mois).
        val consecutive = slots.zipWithNext().all { (a, b) -> b == a + 1 }
        if (rows.size == month.lengthOfMonth() && consecutive) return listOf(Dating(rows.indices.associateWith { month.atDay(it + 1) }, sure = false))
        return emptyList()
    }

    /**
     * Dates des lignes d'une colonne. Une date lue n'est gardée que si au moins deux lignes proches la confirment (leurs
     * dates à autant de jours d'écart que de lignes) et si elle suit les dates d'avant ; une erreur de lecture (« 3O »
     * pour 30, « 31 » pour 13, « 18/07 » pour 18/02) ne décale ni ne perd les autres jours. Une ligne sans date gardée
     * prend celle que donnent ses deux voisines, si elles s'accordent (revue du 12/12).
     */
    private fun follow(column: List<Pair<Int, List<LocalDate>>>, slots: List<Int>, reference: LocalDate): Map<Int, LocalDate> {
        val out = HashMap<Int, LocalDate>()
        var last: LocalDate? = null
        for ((e, cell) in column.withIndex()) {
            val (i, options) = cell
            val near = (maxOf(0, e - 3)..minOf(column.lastIndex, e + 3)).filter { it != e }.map { column[it] }
            fun support(d: LocalDate) = near.count { (j, other) -> other.any { ChronoUnit.DAYS.between(d, it) == (slots[j] - slots[i]).toLong() } }
            // À soutien égal, la date la plus proche de la précédente (ou du mois donné, pour la première).
            val from = last ?: reference
            val pick = options.filter { last == null || it > last }.map { it to support(it) }.filter { it.second >= 2 }
                .maxWithOrNull(compareBy<Pair<LocalDate, Int>> { it.second }.thenByDescending { abs(ChronoUnit.DAYS.between(from, it.first)) })
                ?: continue
            out[i] = pick.first
            last = pick.first
        }
        // Seconde passe : chaque date gardée doit être confirmée par deux dates gardées proches (le soutien comptait les
        // autres dates possibles des voisines, pas celles qu'elles ont prises, 4e tour).
        val kept = column.map { it.first }.filter { it in out }
        val unconfirmed = kept.withIndex().filter { (e, i) ->
            (maxOf(0, e - 3)..minOf(kept.lastIndex, e + 3)).filter { it != e }.count { f ->
                val j = kept[f]
                ChronoUnit.DAYS.between(out.getValue(i), out.getValue(j)) == (slots[j] - slots[i]).toLong()
            } < 2
        }.map { it.value }
        unconfirmed.forEach { out.remove(it) }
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
            if (c <= maxCost(kind) && best[j - 1][p - 1] + c < best[j][p]) { best[j][p] = best[j - 1][p - 1] + c; choice[j][p] = j - 1 to (p - 1) }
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

    private class Token(
        val box: TextBox,
        val time: Int?,
        val number: Int?,
        /** Jour, mois et année s'ils sont écrits (« 18/02/2027 », « 18.02.27 »). */
        val date: Triple<Int, Int, Int?>? = null,
        val weekday: DayOfWeek? = null,
    )

    private val WEEKDAYS = mapOf(
        DayOfWeek.MONDAY to listOf("lun", "lundi", "mon", "monday"),
        DayOfWeek.TUESDAY to listOf("mar", "mardi", "tue", "tues", "tuesday"),
        DayOfWeek.WEDNESDAY to listOf("mer", "mercredi", "wed", "weds", "wednesday"),
        DayOfWeek.THURSDAY to listOf("jeu", "jeudi", "thu", "thur", "thurs", "thursday"),
        DayOfWeek.FRIDAY to listOf("ven", "vendredi", "fri", "friday"),
        DayOfWeek.SATURDAY to listOf("sam", "samedi", "sat", "saturday"),
        DayOfWeek.SUNDAY to listOf("dim", "dimanche", "sun", "sunday"),
    )

    /** Jour de la semaine écrit dans le morceau (« Ven 3 », « Friday ») ; null s'il n'y en a pas. */
    private fun weekdayOf(text: String, monthWord: String? = null): DayOfWeek? {
        // Mots dans l'ordre ; le nom du mois d'une date (« 1 Mar ») n'est pas un mardi (4e tour).
        val words = text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() && it != monthWord }
        return words.firstNotNullOfOrNull { w -> WEEKDAYS.entries.firstOrNull { w in it.value }?.key }
    }

    /** Noms et abréviations des mois dans une date écrite (« 1 mars », « 3 Mar », « 1er janv. 2027 »). */
    private val DATE_MONTHS = mapOf(
        1 to listOf("janvier", "janv", "january", "jan"), 2 to listOf("fevrier", "fevr", "fev", "february", "feb"),
        3 to listOf("mars", "march", "mar"), 4 to listOf("avril", "avr", "april", "apr"), 5 to listOf("mai", "may"),
        6 to listOf("juin", "june", "jun"), 7 to listOf("juillet", "juil", "july", "jul"), 8 to listOf("aout", "august", "aug"),
        9 to listOf("septembre", "sept", "sep", "september"), 10 to listOf("octobre", "oct", "october"),
        11 to listOf("novembre", "nov", "november"), 12 to listOf("decembre", "dec", "december"),
    )
    // « 1-Mar-27 » d'Excel en anglais aussi (5e tour).
    private val NAMED_DATE = Regex("""^\D{0,10}?\b(0?[1-9]|[12]\d|3[01])(?:er|e|st|nd|rd|th)?[\s-]*([\p{L}]+)\.?(?:[\s-]+(\d{4}|\d{2}))?\s*$""")

    /** Date écrite avec le nom du mois : (jour, mois, année) et le mot du mois tel qu'écrit ; null sinon. */
    private fun namedDate(text: String): Pair<Triple<Int, Int, Int?>, String>? {
        val g = NAMED_DATE.matchEntire(text)?.groupValues ?: return null
        val word = java.text.Normalizer.normalize(g[2].lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        val m = DATE_MONTHS.entries.firstOrNull { word in it.value }?.key ?: return null
        return Triple(g[1].toInt(), m, g[3].toIntOrNull()?.let { if (it < 100) 2000 + it else it }) to g[2].lowercase()
    }

    /**
     * Ce que dit un en-tête : une prière, ou une colonne à écarter des adhans ([kind] null : imsak, iqama, jama'a).
     * [iqamaOf] : la prière d'une iqama, si son nom la dit (« Iqama Fajr »).
     */
    private class Label(
        val kind: PrayerKind?,
        val imsak: Boolean = false,
        val iqama: Boolean = false,
        val iqamaOf: PrayerKind? = null,
    )

    /** Imsak le plus tôt proposé (minutes avant le Fajr) : la limite du réglage de Seli. */
    private const val IMSAK_MAX = 20
    private val IMSAK = listOf("imsak", "imsaak", "imsac")

    private val IQAMA = listOf("iqama", "iqamah", "ikama", "iqamat", "jamaa", "jamaah", "jamaat")

    /** Mots d'une ligne d'en-têtes sur deux niveaux, en plus des noms (6e tour). */
    private val SUB_HEADERS = setOf("begins", "begin", "start", "starts", "adhan", "athan", "azan", "adhaan", "debut", "début", "heure", "time", "mithl", "shafi", "hanafi", "1", "2")

    /** Prière surérogatoire après le lever : colonne écartée, sauf si un nom de prière l'accompagne (5e tour). */
    private val AFTER_SUNRISE = listOf("ishraq", "ichraq", "ishraaq", "doha", "duha", "dhuha", "douha")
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
        val kinds = NAMES.filterValues { names -> words.any { it in names } }.keys
        if (words.any { it in IMSAK }) return Label(null, imsak = true)
        if (words.any { it in IQAMA }) return Label(null, iqama = true, iqamaOf = kinds.singleOrNull())
        kinds.singleOrNull()?.let { return Label(it) }
        return if (kinds.isEmpty() && words.any { it in AFTER_SUNRISE }) Label(null) else null
    }

    private fun tokens(boxes: List<TextBox>): List<Token> = boxes.flatMap { b ->
        val found = TIME.findAll(b.text).toList()
        if (found.isEmpty()) {
            val date = ISO_DATE.matchEntire(b.text.trim())?.groupValues?.let { g -> Triple(g[3].toInt(), g[2].toInt(), g[1].toInt()) }
                ?: DATE.matchEntire(b.text.trim())?.groupValues?.let { g ->
                Triple(g[1].toInt(), g[2].toInt(), g[3].toIntOrNull()?.let { if (it < 100) 2000 + it else it })
            }
            val named = if (date == null) namedDate(b.text.trim()) else null
            val n = DAY.matchEntire(b.text.trim())?.groupValues?.get(1)?.toIntOrNull()
            listOf(Token(b, null, n, date ?: named?.first, weekdayOf(b.text, named?.second)))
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
        fun group(list: List<Token>): MutableList<MutableList<Token>> {
            val rows = mutableListOf<MutableList<Token>>()
            // Hauteur moyenne de la ligne en cours tenue à jour (pas recalculée à chaque morceau : une très longue ligne
            // coûtait n², revue du 12/12).
            var sum = 0L
            for (t in list.sortedBy { it.box.centerY }) {
                val row = rows.lastOrNull()
                if (row != null && abs(t.box.centerY - sum.toDouble() / row.size) <= h * 0.5) {
                    row += t
                    sum += t.box.centerY
                } else {
                    rows += mutableListOf(t)
                    sum = t.box.centerY.toLong()
                }
            }
            return rows
        }
        // Les lignes se forment sur les heures, puis chaque autre mot rejoint la ligne d'heures la plus proche : le texte
        // d'un bandeau sur le côté ne tire plus la ligne vers lui (le 31 perdu sur une vraie photo, 12/12).
        val timed = group(tokens.filter { it.time != null })
        val centers = timed.map { r -> r.map { it.box.centerY }.sorted()[r.size / 2] }
        val rest = mutableListOf<Token>()
        for (t in tokens.filter { it.time == null }) {
            val y = t.box.centerY
            val i = centers.indices.minByOrNull { abs(centers[it] - y) }
            // Mot à mi-chemin de deux lignes d'heures (colonne des jours décalée d'une demi-ligne) : il n'en rejoint
            // aucune (7e tour : chaque jour prenait le numéro du jour d'avant, heures du lendemain sans doute).
            val d = i?.let { abs(centers[it] - y) }
            val across = i?.let { c -> centers.filter { (it - y).sign * (centers[c] - y).sign < 0 }.minOfOrNull { abs(it - y) } }
            if (d != null && d <= h * 0.6 && (across == null || d <= 0.4 * (d + across))) timed[i] += t else rest += t
        }
        return (timed + group(rest)).sortedBy { r -> r.map { it.box.centerY }.sorted()[r.size / 2] }.map { r -> r.sortedBy { it.box.centerX } }
    }

    private val MONTHS = mapOf(
        Month.JANUARY to listOf("janvier", "january", "janv", "jan"), Month.FEBRUARY to listOf("février", "fevrier", "february", "fév", "feb"),
        Month.MARCH to listOf("mars", "march"), Month.APRIL to listOf("avril", "april"), Month.MAY to listOf("mai", "may"),
        Month.JUNE to listOf("juin", "june"), Month.JULY to listOf("juillet", "july"), Month.AUGUST to listOf("août", "aout", "august"),
        Month.SEPTEMBER to listOf("septembre", "september"), Month.OCTOBER to listOf("octobre", "october"),
        Month.NOVEMBER to listOf("novembre", "november"), Month.DECEMBER to listOf("décembre", "decembre", "december"),
    )

    /**
     * Le mois écrit sur la page, mots entiers seulement : celui écrit au-dessus du tableau des heures compte dix fois
     * plus que les autres (vraie photo du 12/12 : « FÉVRIER » en tête du tableau, « Juin » deux fois dans le bandeau des
     * fêtes à côté), puis le plus souvent écrit.
     */
    fun monthHint(boxes: List<TextBox>): Month? {
        val times = boxes.filter { TIME.containsMatchIn(it.text) }
        val table = times.takeIf { it.size >= 10 }?.let { t ->
            val width = t.map { it.right - it.left }.sorted()[t.size / 2]
            // Colonnes des dates comprises (le titre du mois est souvent au-dessus d'elles).
            Triple(t.minOf { it.left } - 3 * width, t.maxOf { it.right } + 3 * width, t.map { it.top }.sorted()[t.size / 20])
        }
        fun weight(b: TextBox) = if (table != null && b.centerX in table.first..table.second && b.centerY < table.third) 10 else 1
        // Mots dans l'ordre de lecture (de haut en bas, puis de gauche à droite).
        val words = boxes.sortedWith(compareBy({ it.top }, { it.left }))
            .flatMap { b -> b.text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 3 }.map { it to weight(b) } }
        // À égalité, le premier écrit : « Décembre – Janvier » (Ramadan), ou le titre « DÉCEMBRE » au-dessus d'une note
        // « Prochaine affiche : janvier » (7e tour : le mois le plus tôt dans l'année l'emportait, janvier).
        return MONTHS.entries.map { (m, names) -> Triple(m, words.filter { it.first in names }.sumOf { it.second }, words.indexOfFirst { it.first in names }) }
            .filter { it.second > 0 }.sortedWith(compareByDescending<Triple<Month, Int, Int>> { it.second }.thenBy { it.third }).firstOrNull()?.first
    }

    /**
     * Un tableur ou un texte (CSV, copie d'un PDF) en morceaux placés : une ligne de texte par ligne, une colonne par
     * séparateur (point-virgule, virgule, tabulation, espaces). Lignes vides sautées : ce ne sont pas des jours (7e
     * tour : une ligne vide chaque semaine laissait un rang vide, un tableur sans dates n'était plus lu du tout).
     */
    fun boxesFromText(text: String): List<TextBox> = text.lines().filter { it.isNotBlank() }.flatMapIndexed { row, line ->
        line.split(Regex("""[;,\t|]|\s{2,}|\s(?=\d{1,2}[:hH.]\d{2})""")).map { it.trim() }.withIndex()
            .filter { it.value.isNotEmpty() }
            .map { (col, cell) -> TextBox(cell, col * 100, row * 40, col * 100 + 60, row * 40 + 20) }
    }
}
