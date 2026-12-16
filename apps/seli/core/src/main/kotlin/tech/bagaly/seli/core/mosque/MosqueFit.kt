package tech.bagaly.seli.core.mosque

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.geo.Place
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Les heures d'adhan affichées par la mosquée pour un jour (les six, Chourouq compris). */
data class MosqueDay(val date: LocalDate, val times: Map<PrayerKind, LocalTime>)

/** Ce qui doit faire douter de la saisie, montré avec le résultat. */
sealed interface FitWarning {
    /** Chourouq à plus de 10 min du lever du soleil calculé ici : l'horaire est peut-être celui d'une autre ville. */
    data class SunriseGap(val minutes: Int) : FitWarning

    /** Dhohr, Maghrib ou Icha nettement après l'heure calculée : c'est peut-être l'heure de l'iqama. */
    data class LikelyIqama(val prayer: PrayerKind, val minutes: Int) : FitWarning

    /** Même au mieux, au moins une heure saisie reste à plus de 3 min : horaire fait à la main ou heures fixes. */
    data class PoorFit(val minutes: Int) : FitWarning
}

/**
 * Résultat du calage : les réglages à appliquer, la méthode la plus proche, l'écart restant avec la mosquée sur les
 * jours saisis (en minutes, au pire) et les doutes.
 */
data class MosqueFitResult(
    val settings: CalcSettings,
    val maxGap: Int,
    val warnings: List<FitWarning>,
)

/**
 * « Caler sur ma mosquée » (étude du 12/12/2026, `docs/etude-calage-mosquee.md`) : à partir des heures d'un ou deux
 * jours de l'horaire de la mosquée, retrouve la méthode (ou les angles), l'école de l'Asr, les intervalles fixes du
 * Fajr et de l'Icha et les ajustements qui le reproduisent le mieux le reste de l'année.
 *
 * - Fajr et Icha : la méthode ou l'angle (10° à 22°) qui redonne l'heure saisie sans ajustement, ou un intervalle
 *   fixe (Fajr = Chourouq − N, Icha = Maghrib + N). Un seul jour ne distingue pas un angle d'un intervalle : l'angle
 *   est gardé, sauf si aucun n'approche à 1 min ; avec deux jours, celui qui colle le mieux l'emporte.
 * - Asr : l'école la plus proche ; un ajustement seulement à partir de 3 min (les mosquées arrondissent leur Asr à
 *   ±2 min selon la saison, Seli est plus juste).
 * - Chourouq, Dhohr, Maghrib : l'écart moyen, en minutes (Chourouq à partir de 2 min).
 */
object MosqueFit {

    private val NAMED = Method.entries.filter { it != Method.CUSTOM }
    private val ANGLES = (20..44).map { it / 2.0 } // 10° à 22°, par demi-degré
    /** Variation, en minutes, d'un angle entre les jours saisis à partir de laquelle un écart constant est un intervalle. */
    private const val PROOF_MINUTES = 6
    private val ORDER = listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)

    fun fit(place: Place, days: List<MosqueDay>, current: CalcSettings): MosqueFitResult? {
        if (days.isEmpty()) return null
        val clean = current.copy(adjustments = emptyMap(), fajrBeforeSunrise = null, ishaAfterMaghrib = null)

        // Minutes du jour, à la minute près, de l'heure affichée par Seli (arrondis compris).
        fun minutes(day: PrayerDay, kind: PrayerKind): Int =
            day[kind].instant.atZone(place.zoneId).let { t ->
                val shift = when {
                    t.toLocalDate() == day.date -> 0
                    t.toLocalDate().isAfter(day.date) -> 1440
                    else -> -1440
                }
                shift + t.hour * 60 + t.minute
            }
        fun mosque(d: MosqueDay, kind: PrayerKind): Int? = d.times[kind]?.let { it.hour * 60 + it.minute }
        fun computeAll(s: CalcSettings): List<PrayerDay>? = days.map { PrayerCalculator.compute(it.date, place, s) ?: return null }

        // Écart ramené entre −12 h et +12 h : une Icha de la mosquée à 00:20 est celle de la nuit qui suit (revue du 12/12).
        fun wrap(m: Int): Int = Math.floorMod(m + 720, 1440) - 720

        // Écarts mosquée − Seli, jour par jour, pour une prière.
        fun residuals(kind: PrayerKind, computed: List<PrayerDay>): List<Int> =
            days.indices.mapNotNull { i -> mosque(days[i], kind)?.let { wrap(it - minutes(computed[i], kind)) } }

        data class Option(val score: Double, val method: Method, val fajrAngle: Double?, val ishaAngle: Double?,
                          val fajrInterval: Int?, val ishaInterval: Int?, val fajrOffset: Int, val ishaOffset: Int)

        // Plusieurs saisons : des jours à deux mois d'écart au moins. Dans un même mois (calendrier d'un mois importé,
        // deux jours voisins), un angle et un ajustement se confondent : comme pour un seul jour, l'angle qui redonne
        // l'heure sans ajustement (14/12 : janvier de Niort donnait 11,5° et Fajr −7 au lieu de France 12°).
        // Écart compté dans l'année : deux 16 décembre de suite sont la même saison (16/12).
        val several = MosquePlan.severalSeasons(days)
        fun offsetOf(r: List<Int>): Int = if (r.isEmpty()) 0 else (r.average()).roundToInt().coerceIn(-30, 30)
        fun error(r: List<Int>, offset: Int) = r.sumOf { abs(it - offset) }.toDouble()

        // Une prière, un modèle : son score et son ajustement (seulement avec deux jours ou plus).
        fun modelScore(r: List<Int>): Pair<Double, Int> {
            if (r.isEmpty()) return 0.0 to 0
            // Une seule saison : écart moyen par jour, comme pour un jour seul (une somme sur un mois importé donnait
            // l'avantage à un Icha à intervalle fixe, faux l'été, 14/12).
            if (!several) return error(r, 0) / r.size to 0
            val o = offsetOf(r)
            return error(r, o) + 0.2 * abs(o) to o
        }

        // Angles personnalisés : le meilleur angle du Fajr et celui de l'Icha, séparément.
        val angleDays = ANGLES.associateWith { a ->
            computeAll(clean.copy(method = Method.CUSTOM, customFajrAngle = a, customIshaAngle = a))
        }
        fun bestAngle(kind: PrayerKind): Pair<Double, Double>? = angleDays.mapNotNull { (a, computed) ->
            computed ?: return@mapNotNull null
            val (score, _) = modelScore(residuals(kind, computed))
            score to a
        }.minByOrNull { it.first }
        val fa = bestAngle(PrayerKind.FAJR)
        val ia = bestAngle(PrayerKind.ISHA)

        // Le meilleur angle donnerait-il le même écart avec le Chourouq ou le Maghrib les jours saisis (début avril et
        // 21 décembre à Niort) ? Alors rien ne prouve un intervalle fixe : l'année s'écartait jusqu'à 20 min (16/12).
        fun proven(kind: PrayerKind): Boolean {
            val best = (if (kind == PrayerKind.FAJR) fa else ia)?.let { angleDays.getValue(it.second) } ?: return several
            val gaps = best.map { d ->
                if (kind == PrayerKind.FAJR) minutes(d, PrayerKind.SUNRISE) - minutes(d, kind) else minutes(d, kind) - minutes(d, PrayerKind.MAGHRIB)
            }
            return several && gaps.max() - gaps.min() >= PROOF_MINUTES
        }
        val provenInterval = mapOf(PrayerKind.FAJR to proven(PrayerKind.FAJR), PrayerKind.ISHA to proven(PrayerKind.ISHA))

        // Intervalle fixe : Fajr = Chourouq − N, Icha = Maghrib + N. Seli les compte depuis son Chourouq et son Maghrib
        // affichés, ajustements compris : l'écart se mesure donc depuis le Chourouq et le Maghrib de la mosquée quand
        // elle les donne (sinon l'ajustement de ceux-ci était compté deux fois, revue du 12/12).
        fun intervalFit(kind: PrayerKind, computed: List<PrayerDay>): Pair<Double, Int>? {
            val gaps = days.indices.mapNotNull { i ->
                val m = mosque(days[i], kind) ?: return@mapNotNull null
                val from = if (kind == PrayerKind.FAJR) PrayerKind.SUNRISE else PrayerKind.MAGHRIB
                val anchor = mosque(days[i], from) ?: minutes(computed[i], from)
                wrap(if (kind == PrayerKind.FAJR) anchor - m else m - anchor)
            }
            if (gaps.isEmpty()) return null
            val n = gaps.average().roundToInt()
            if (n !in CalcSettings.INTERVAL_RANGE) return null
            // Un jour : l'intervalle colle toujours ; il ne passe qu'en dernier recours (voir plus haut).
            return (if (provenInterval.getValue(kind)) error(gaps, n) + 0.5 else error(gaps, n) / gaps.size + 2.0) to n
        }

        val options = mutableListOf<Option>()
        // Umm al-Qura et Qatar (Icha à 90 min) gardent leurs règles propres (120 min en Ramadan) : seulement si
        // c'est déjà la méthode choisie ; ailleurs, un Icha à 90 min devient un intervalle de la mosquée.
        val candidates: List<Pair<Method, List<PrayerDay>>> = NAMED
            .filter { it == current.method || it.baseParameters(0.0, 0.0).ishaInterval == 0 }
            .mapNotNull { m -> computeAll(clean.copy(method = m))?.let { m to it } }
        for ((m, computed) in candidates) {
            val (fs, fo) = modelScore(residuals(PrayerKind.FAJR, computed))
            val (isc, io) = modelScore(residuals(PrayerKind.ISHA, computed))
            val fi = intervalFit(PrayerKind.FAJR, computed)
            val ii = intervalFit(PrayerKind.ISHA, computed)
            // Moonsighting a ses propres règles de saison : jamais mêlée à un intervalle fixe, et jamais devinée d'une
            // seule saison (elle collait par hasard 5 jours par an à Niort, 24 min d'écart en été ; mesure du 16/12).
            val seasonal = m == Method.MOONSIGHTING
            if (seasonal && !several && m != current.method) continue
            val useFi = !seasonal && fi != null && fi.first < fs
            val useIi = !seasonal && ii != null && ii.first < isc
            // Petite préférence pour la méthode déjà choisie.
            val bonus = if (m == current.method) -0.3 else 0.0
            options += Option(
                score = (if (useFi) fi!!.first else fs) + (if (useIi) ii!!.first else isc) + bonus,
                method = m, fajrAngle = null, ishaAngle = null,
                fajrInterval = if (useFi) fi!!.second else null, ishaInterval = if (useIi) ii!!.second else null,
                fajrOffset = if (useFi) 0 else fo, ishaOffset = if (useIi) 0 else io,
            )
        }
        if (fa != null && ia != null) {
            val custom = computeAll(clean.copy(method = Method.CUSTOM, customFajrAngle = fa.second, customIshaAngle = ia.second))
            if (custom != null) {
                val (fs, fo) = modelScore(residuals(PrayerKind.FAJR, custom))
                val (isc, io) = modelScore(residuals(PrayerKind.ISHA, custom))
                val fi = intervalFit(PrayerKind.FAJR, custom)
                val ii = intervalFit(PrayerKind.ISHA, custom)
                val useFi = fi != null && fi.first < fs
                val useIi = ii != null && ii.first < isc
                // Une méthode connue l'emporte à égalité : plus parlante qu'un angle.
                options += Option(
                    score = (if (useFi) fi!!.first else fs) + (if (useIi) ii!!.first else isc) + 0.6,
                    method = Method.CUSTOM, fajrAngle = fa.second, ishaAngle = ia.second,
                    fajrInterval = if (useFi) fi!!.second else null, ishaInterval = if (useIi) ii!!.second else null,
                    fajrOffset = if (useFi) 0 else fo, ishaOffset = if (useIi) 0 else io,
                )
            }
        }
        var best = options.minByOrNull { it.score } ?: return null
        // Angles à 0,5° près d'une méthode connue (Niort : 12,5° et 12,5° → France 12°) : la méthode, plus parlante,
        // et la petite différence en ajustement du Fajr et de l'Icha.
        if (best.method == Method.CUSTOM) {
            val chosen = best
            val near = NAMED.filter { it != Method.MOONSIGHTING }
                .sortedByDescending { it == current.method }
                .firstOrNull { m ->
                    val p = m.baseParameters(0.0, 0.0)
                    (chosen.fajrInterval != null || abs(p.fajrAngle - chosen.fajrAngle!!) <= 0.5) &&
                        (chosen.ishaInterval != null || (p.ishaInterval == 0 && abs(p.ishaAngle - chosen.ishaAngle!!) <= 0.5))
                }
            val computed = near?.let { m -> candidates.firstOrNull { it.first == m }?.second }
            if (near != null && computed != null) {
                best = chosen.copy(
                    method = near, fajrAngle = null, ishaAngle = null,
                    fajrOffset = if (chosen.fajrInterval != null) 0 else offsetOf(residuals(PrayerKind.FAJR, computed)),
                    ishaOffset = if (chosen.ishaInterval != null) 0 else offsetOf(residuals(PrayerKind.ISHA, computed)),
                )
            }
        }

        var settings = clean.copy(
            method = best.method,
            customFajrAngle = best.fajrAngle ?: clean.customFajrAngle,
            customIshaAngle = best.ishaAngle ?: clean.customIshaAngle,
            fajrBeforeSunrise = best.fajrInterval,
            ishaAfterMaghrib = best.ishaInterval,
        )
        // École de l'Asr : la plus proche.
        settings = AsrSchool.entries.mapNotNull { school ->
            val s = settings.copy(asr = school)
            computeAll(s)?.let { s to residuals(PrayerKind.ASR, it).sumOf { r -> abs(r) } }
        }.minByOrNull { it.second }?.first ?: settings

        val base = computeAll(settings) ?: return null
        val adjustments = mutableMapOf<PrayerKind, Int>()
        if (best.fajrOffset != 0) adjustments[PrayerKind.FAJR] = best.fajrOffset
        if (best.ishaOffset != 0) adjustments[PrayerKind.ISHA] = best.ishaOffset
        for (kind in listOf(PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB)) {
            val o = offsetOf(residuals(kind, base))
            val threshold = when (kind) {
                PrayerKind.ASR -> 3
                PrayerKind.SUNRISE -> 2
                else -> 1
            }
            if (abs(o) >= threshold) adjustments[kind] = o
        }
        settings = settings.copy(adjustments = adjustments)

        // Intervalles : l'arrondi du Chourouq décale parfois l'estimation d'une minute ; on essaie N − 1, N et N + 1.
        fun totalGap(s: CalcSettings): Int = computeAll(s)?.let { c -> ORDER.sumOf { k -> residuals(k, c).sumOf { abs(it) } } } ?: Int.MAX_VALUE
        settings.fajrBeforeSunrise?.let { n ->
            settings = (n - 1..n + 1).filter { it in CalcSettings.INTERVAL_RANGE }
                .map { settings.copy(fajrBeforeSunrise = it) }.minBy { totalGap(it) }
        }
        settings.ishaAfterMaghrib?.let { n ->
            settings = (n - 1..n + 1).filter { it in CalcSettings.INTERVAL_RANGE }
                .map { settings.copy(ishaAfterMaghrib = it) }.minBy { totalGap(it) }
        }

        // Réglages actuels, avec leur Fajr et leur Icha, et les autres ajustements recalculés à la minute : préférés à
        // égalité. La saisie pré-remplie laissée telle quelle redonne les réglages actuels (essai du 12/12 sur 5554 :
        // France 12° avec Fajr −4 devenait « Personnalisée 12,5° · 13° »), et changer le seul Maghrib ne change que lui.
        val kept = run {
            val keptBase = current.copy(adjustments = current.adjustments.filterKeys { it == PrayerKind.FAJR || it == PrayerKind.ISHA })
            val c = computeAll(keptBase) ?: return@run null
            val more = listOf(PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB)
                .associateWith { offsetOf(residuals(it, c)) }.filterValues { it != 0 }
            keptBase.copy(adjustments = keptBase.adjustments.filterValues { it != 0 } + more)
        }
        if (kept != null && totalGap(kept) <= totalGap(settings)) settings = kept

        // Écart restant et doutes, avec les réglages finaux.
        val final = computeAll(settings) ?: return null
        val gaps = ORDER.associateWith { residuals(it, final) }
        val maxGap = gaps.values.flatten().maxOfOrNull { abs(it) } ?: 0
        val warnings = mutableListOf<FitWarning>()
        residuals(PrayerKind.SUNRISE, computeAll(clean.copy(method = settings.method)) ?: base)
            .maxByOrNull { abs(it) }?.let { if (abs(it) > 10) warnings += FitWarning.SunriseGap(it) }
        // Iqama probable : écart (avant ajustement) bien au-delà des minutes de précaution habituelles.
        val unadjusted = computeAll(settings.copy(adjustments = emptyMap(), fajrBeforeSunrise = null, ishaAfterMaghrib = null)) ?: base
        for ((kind, limit) in listOf(PrayerKind.DHUHR to 15, PrayerKind.MAGHRIB to 10)) {
            residuals(kind, unadjusted).maxOrNull()?.let { if (it > limit) warnings += FitWarning.LikelyIqama(kind, it) }
        }
        if (maxGap > 3) warnings += FitWarning.PoorFit(maxGap)
        return MosqueFitResult(settings, maxGap, warnings)
    }
}
