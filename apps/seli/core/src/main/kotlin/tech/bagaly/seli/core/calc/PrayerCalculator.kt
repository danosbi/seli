package tech.bagaly.seli.core.calc

import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerAdjustments
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.data.DateComponents
import com.batoulapps.adhan2.model.Rounding
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Une heure de prière. [approximate] = vrai → affichée avec « ≈ » (cahier 4.4). */
data class PrayerTime(val instant: Instant, val approximate: Boolean = false)

/** Les six horaires d'une date locale du lieu. */
data class PrayerDay(
    val date: LocalDate,
    val zoneId: ZoneId,
    val times: Map<PrayerKind, PrayerTime>,
    /** Le vendredi, l'heure du Dhohr quand celle de la Joumou'a réglée l'a remplacée dans [times] ; sinon null. */
    val fridayDhuhr: PrayerTime? = null,
) {
    operator fun get(kind: PrayerKind): PrayerTime = times.getValue(kind)
}

/**
 * Calcul des horaires d'une journée avec Adhan.
 *
 * Règle « Automatique » des hautes latitudes (proposition, voir docs/decisions.md) : on garde
 * l'heure obtenue par l'angle tant que le soleil descend assez bas ; sinon on prend la règle
 * recommandée ([HighLatitude.recommendedFor]) et l'heure est marquée approchée. Les règles explicites
 * (milieu, septième, angle) gardent le comportement d'Adhan : elles bornent toujours l'heure.
 */
object PrayerCalculator {

    /** Icha = Maghrib + 120 min pendant le Ramadan avec Umm al-Qura (cahier 18.3). */
    const val UMM_AL_QURA_RAMADAN_ISHA_MINUTES = 120

    /**
     * @param ramadanNight vrai si la nuit qui suit ce jour appartient au Ramadan (le jour hégirien
     *   commence au Maghrib : c'est la date hégirienne du lendemain qui compte pour l'Icha).
     * @return null si le soleil ne se lève ou ne se couche pas ce jour-là (cercle polaire).
     */
    fun compute(
        date: LocalDate,
        place: Place,
        settings: CalcSettings,
        ramadanNight: Boolean = false,
    ): PrayerDay? {
        var day = raw(date, date, place, settings, ramadanNight) ?: return null
        // Adhan calcule le jour UTC : très loin de Greenwich (Apia, Tonga : UTC+13), les heures tombaient la
        // veille ou le lendemain local (revue QA du 30/11). On recalcule avec le jour voisin.
        val dhuhrDate = day[PrayerKind.DHUHR].instant.atZone(place.zoneId).toLocalDate()
        if (dhuhrDate != date) {
            val shifted = date.plusDays(java.time.temporal.ChronoUnit.DAYS.between(dhuhrDate, date))
            day = raw(date, shifted, place, settings, ramadanNight) ?: return null
        }
        // L'Icha ne peut pas venir après le Fajr du lendemain (« milieu de la nuit » en été à Oslo) : bornée à
        // une minute avant, marquée « ≈ » (revue QA du 30/11). Comparée toujours, et pas seulement après minuit : à Kazan
        // le milieu de la nuit est avant minuit, l'Icha et le Fajr tombaient tous deux à 23:41 et le rappel du Fajr
        // était perdu (revue du 11/12).
        val nextFajr = compute(date.plusDays(1), place, settings.copy(), ramadanNight = false, guard = true)?.get(PrayerKind.FAJR)?.instant
        if (nextFajr != null && !day[PrayerKind.ISHA].instant.isBefore(nextFajr.minusSeconds(60))) {
            day = day.copy(times = day.times + (PrayerKind.ISHA to PrayerTime(nextFajr.minusSeconds(60), approximate = true)))
        }
        // Jamais d'horaires dans le désordre, et jamais de journée vide à cause d'un réglage (décision du 02/12, Q8) :
        // une prière que les ajustements placent avant la précédente (Oslo l'été, Maghrib +25 et Icha −25) est
        // repoussée une minute après elle. Seule une Icha qui passerait alors le Fajr du lendemain (veille du soleil
        // de minuit, méthode Turquie à Tromsø) laisse la journée sans horaires (message du cercle polaire).
        val times = day.times.toMutableMap()
        val kinds = PrayerKind.entries
        for (i in 1 until kinds.size) {
            val previous = times.getValue(kinds[i - 1]).instant
            val current = times.getValue(kinds[i])
            if (!previous.isBefore(current.instant)) times[kinds[i]] = current.copy(instant = previous.plusSeconds(60))
        }
        day = day.copy(times = times)
        if (nextFajr != null && !day[PrayerKind.ISHA].instant.isBefore(nextFajr)) return null
        return day
    }

    /** Même calcul, sans la borne de l'Icha (évite la récursion). */
    private fun compute(date: LocalDate, place: Place, settings: CalcSettings, ramadanNight: Boolean, guard: Boolean): PrayerDay? {
        val day = raw(date, date, place, settings, ramadanNight) ?: return null
        val dhuhrDate = day[PrayerKind.DHUHR].instant.atZone(place.zoneId).toLocalDate()
        if (dhuhrDate == date) return day
        return raw(date, date.plusDays(java.time.temporal.ChronoUnit.DAYS.between(dhuhrDate, date)), place, settings, ramadanNight)
    }

    /** Calcul d'Adhan pour le jour [astro] (jour UTC), rendu comme le jour local [date]. */
    private fun raw(
        date: LocalDate,
        astro: LocalDate,
        place: Place,
        settings: CalcSettings,
        ramadanNight: Boolean,
    ): PrayerDay? {
        val coordinates = Coordinates(place.latitude, place.longitude)
        val components = DateComponents(astro.year, astro.monthValue, astro.dayOfMonth)
        val base = settings.method.baseParameters(
            settings.customFajrAngle.coerceIn(CalcSettings.CUSTOM_ANGLE_RANGE),
            settings.customIshaAngle.coerceIn(CalcSettings.CUSTOM_ANGLE_RANGE),
        )
        // Intervalle de la mosquée (« Caler sur ma mosquée ») avant celui de la méthode, Ramadan compris.
        val ishaInterval = settings.ishaAfterMaghrib?.coerceIn(CalcSettings.INTERVAL_RANGE)
            ?: if (settings.method == Method.UMM_AL_QURA && ramadanNight) UMM_AL_QURA_RAMADAN_ISHA_MINUTES
            else base.ishaInterval
        val fajrInterval = settings.fajrBeforeSunrise?.coerceIn(CalcSettings.INTERVAL_RANGE)
        // Arrondis faits ici, prière par prière (décision du 01/12, Q11) : Adhan rend les heures à la seconde.
        val methodRounding = base.rounding
        val common = base.copy(
            madhab = if (settings.asr == AsrSchool.HANAFI) Madhab.HANAFI else Madhab.SHAFI,
            ishaInterval = ishaInterval,
            rounding = Rounding.NONE,
            prayerAdjustments = PrayerAdjustments(
                fajr = settings.adjustment(PrayerKind.FAJR),
                sunrise = settings.adjustment(PrayerKind.SUNRISE),
                dhuhr = settings.adjustment(PrayerKind.DHUHR),
                asr = settings.adjustment(PrayerKind.ASR),
                maghrib = settings.adjustment(PrayerKind.MAGHRIB),
                isha = settings.adjustment(PrayerKind.ISHA),
            ),
        )

        val explicitRule = when (settings.highLatitude) {
            HighLatitudeMode.AUTO -> null
            HighLatitudeMode.MIDDLE_OF_NIGHT -> HighLatitudeRule.MIDDLE_OF_THE_NIGHT
            HighLatitudeMode.SEVENTH_OF_NIGHT -> HighLatitudeRule.SEVENTH_OF_THE_NIGHT
            HighLatitudeMode.TWILIGHT_ANGLE -> HighLatitudeRule.TWILIGHT_ANGLE
        }

        return try {
            val primary = times(coordinates, components, common, explicitRule ?: HighLatitudeRule.MIDDLE_OF_THE_NIGHT)
            // « Milieu de la nuit » ne borne jamais une heure dont l'angle existe : sert de témoin.
            val middle = if (explicitRule == null || explicitRule == HighLatitudeRule.MIDDLE_OF_THE_NIGHT) primary
            else times(coordinates, components, common, HighLatitudeRule.MIDDLE_OF_THE_NIGHT)

            val fajrReachable = fajrInterval != null || HighLatitude.angleReachable(
                place.latitude, place.longitude, date.minusDays(1), common.fajrAngle,
            )
            val ishaReachable = common.ishaInterval > 0 || HighLatitude.angleReachable(
                place.latitude, place.longitude, date, common.ishaAngle,
            )

            var fajr = primary.fajr
            var isha = primary.isha
            if (explicitRule == null && (!fajrReachable || !ishaReachable)) {
                val fallback = times(coordinates, components, common, HighLatitude.recommendedFor(place.latitude))
                if (!fajrReachable) fajr = fallback.fajr
                if (!ishaReachable) isha = fallback.isha
            }
            // Angle de l'Icha tout juste atteint : l'heure d'Adhan dérive (jusqu'à 24 min, parfois trop tôt) ;
            // recalcul précis, avec les mêmes ajustements et le même arrondi (revue du 01/12, BC1).
            var ishaRefined = false
            // Pas pour Moonsighting Committee : son Icha suit une courbe saisonnière, pas un angle pur.
            val precise = ishaReachable && common.ishaInterval == 0 && settings.method != Method.MOONSIGHTING &&
                (explicitRule == null || explicitRule == HighLatitudeRule.MIDDLE_OF_THE_NIGHT) &&
                HighLatitude.margin(place.latitude, place.longitude, date, common.ishaAngle) < HighLatitude.PRECISE_MARGIN
            if (precise) {
                val crossing = SolarPosition.eveningCrossing(astro, place.latitude, place.longitude, common.ishaAngle)
                if (crossing != null) {
                    val unadjusted = times(
                        coordinates, components,
                        common.copy(
                            prayerAdjustments = common.prayerAdjustments.copy(isha = 0),
                            methodAdjustments = common.methodAdjustments.copy(isha = 0),
                        ),
                        explicitRule ?: HighLatitudeRule.MIDDLE_OF_THE_NIGHT,
                    ).isha
                    val adjustment = (primary.isha.toEpochMilliseconds() - unadjusted.toEpochMilliseconds()) / 1000
                    isha = kotlin.time.Instant.fromEpochMilliseconds(crossing.plusSeconds(adjustment).toEpochMilli())
                    ishaRefined = true
                }
            }

            // Même chose pour le Fajr (revue du 02/12) : le jour où l'angle de l'aube redevient (ou cesse d'être)
            // atteignable, l'heure d'Adhan dérivait jusqu'à une heure (Vancouver, Égypte, 17/07/2030 : 02:44 au lieu
            // de 01:31), ou Adhan prenait la borne « milieu de la nuit » sans « ≈ ».
            var fajrRefined = false
            val preciseFajr = fajrInterval == null && fajrReachable && settings.method != Method.MOONSIGHTING &&
                (explicitRule == null || explicitRule == HighLatitudeRule.MIDDLE_OF_THE_NIGHT) &&
                HighLatitude.margin(place.latitude, place.longitude, date.minusDays(1), common.fajrAngle) < HighLatitude.PRECISE_MARGIN
            if (preciseFajr) {
                val crossing = SolarPosition.morningCrossing(astro, place.latitude, place.longitude, common.fajrAngle)
                if (crossing != null) {
                    val unadjusted = times(
                        coordinates, components,
                        common.copy(
                            prayerAdjustments = common.prayerAdjustments.copy(fajr = 0),
                            methodAdjustments = common.methodAdjustments.copy(fajr = 0),
                        ),
                        explicitRule ?: HighLatitudeRule.MIDDLE_OF_THE_NIGHT,
                    ).fajr
                    val adjustment = (primary.fajr.toEpochMilliseconds() - unadjusted.toEpochMilliseconds()) / 1000
                    fajr = kotlin.time.Instant.fromEpochMilliseconds(crossing.plusSeconds(adjustment).toEpochMilli())
                    fajrRefined = true
                }
            }

            val moonsighting = settings.method == Method.MOONSIGHTING
            val moonsightingNightRule = moonsighting && place.latitude >= 55.0
            val fajrApprox = fajrInterval == null && (!fajrReachable || moonsightingNightRule ||
                (!moonsighting && !fajrRefined && primary.fajr != middle.fajr))
            // Fajr à intervalle : depuis le Chourouq affiché (arrondi et ajustement du Chourouq compris, comme l'Icha
            // depuis le Maghrib affiché), puis ajustement du Fajr (revue du 12/12).
            if (fajrInterval != null) {
                fajr = kotlin.time.Instant.fromEpochMilliseconds(
                    round(primary.sunrise.toJava(), methodRounding).toEpochMilli() -
                        60_000L * (fajrInterval - common.prayerAdjustments.fajr - common.methodAdjustments.fajr),
                )
            }
            val ishaApprox = common.ishaInterval == 0 &&
                (!ishaReachable || moonsightingNightRule || (!moonsighting && !ishaRefined && primary.isha != middle.isha))

            // Près de la nuit polaire, l'ombre de midi n'a plus de sens et la formule de l'Asr donne une heure
            // hors de la journée (Tromsø en janvier : après le Maghrib). L'Asr est alors estimé « ≈ » (décision du
            // 01/12, BC29) : même place dans l'après-midi qu'à la latitude la plus proche où la formule vaut.
            val dhuhrMs = primary.dhuhr.toEpochMilliseconds()
            val maghribMs = primary.maghrib.toEpochMilliseconds()
            var asrMs = primary.asr.toEpochMilliseconds()
            var asrApprox = false
            // Aussi un Asr à moins d'une minute du Dhohr (Tromsø fin novembre : 11:30 et 11:30, revue du 02/12).
            if (asrMs < dhuhrMs + 60_000 || asrMs > maghribMs - 60_000) {
                val share = asrShareNear(place.latitude, place.longitude, components, common) ?: return null
                asrMs = dhuhrMs + (share * (maghribMs - dhuhrMs)).toLong()
                if (asrMs < dhuhrMs + 60_000 || asrMs > maghribMs - 60_000) return null
                asrApprox = true
            }

            PrayerDay(
                date = date,
                zoneId = place.zoneId,
                times = mapOf(
                    // Arrondis prudents : jamais une prière avant l'heure officielle (décisions du 01/12, Q11, et du
                    // 05/12, recette point 3). Fajr (donc imsak) à la minute inférieure ; Dhohr, Asr, Maghrib (donc
                    // iftar) et Icha à la minute supérieure ; l'Icha à intervalle (Umm al-Qura, Qatar) suit le Maghrib
                    // affiché ; le Chourouq garde l'arrondi de la méthode (minute la plus proche, sauf Singapour).
                    PrayerKind.FAJR to PrayerTime(floorToMinute(fajr.toJava()), fajrApprox),
                    PrayerKind.SUNRISE to PrayerTime(round(primary.sunrise.toJava(), methodRounding)),
                    PrayerKind.DHUHR to PrayerTime(ceilToMinute(primary.dhuhr.toJava())),
                    PrayerKind.ASR to PrayerTime(ceilToMinute(Instant.ofEpochMilli(asrMs)), asrApprox),
                    PrayerKind.MAGHRIB to PrayerTime(ceilToMinute(primary.maghrib.toJava())),
                    // Icha à intervalle : depuis le Maghrib affiché, ajustements compris (décision du 02/12, Q7) ; Adhan la
                    // comptait depuis le coucher brut (Maghrib +5 à La Mecque : 115 min au lieu de 120 en Ramadan).
                    PrayerKind.ISHA to PrayerTime(
                        if (common.ishaInterval > 0) {
                            ceilToMinute(primary.maghrib.toJava()).plusSeconds(
                                60L * (common.ishaInterval + common.prayerAdjustments.isha + common.methodAdjustments.isha),
                            )
                        } else {
                            ceilToMinute(isha.toJava())
                        },
                        ishaApprox,
                    ),
                ),
            )
        } catch (_: IllegalStateException) {
            null
        }
    }

    /**
     * Place de l'Asr dans l'après-midi (0 au Dhohr, 1 au Maghrib) à la latitude la plus proche, vers l'équateur, où
     * la formule de l'ombre donne une heure entre les deux ; null si aucune à moins de 20°.
     */
    private fun asrShareNear(latitude: Double, longitude: Double, components: DateComponents, parameters: CalculationParameters): Double? {
        val towardEquator = if (latitude >= 0) -1.0 else 1.0
        for (step in 1..40) {
            val near = latitude + towardEquator * 0.5 * step
            val t = try {
                times(Coordinates(near, longitude), components, parameters, HighLatitudeRule.MIDDLE_OF_THE_NIGHT)
            } catch (_: IllegalStateException) {
                continue
            }
            val dhuhr = t.dhuhr.toEpochMilliseconds()
            val maghrib = t.maghrib.toEpochMilliseconds()
            val asr = t.asr.toEpochMilliseconds()
            // Même marge d'une minute que l'appelant : un Asr collé au Dhohr donnait un jour sans horaires.
            if (asr in (dhuhr + 60_000)..(maghrib - 60_000)) return (asr - dhuhr).toDouble() / (maghrib - dhuhr)
        }
        return null
    }

    private fun times(
        coordinates: Coordinates,
        components: DateComponents,
        parameters: CalculationParameters,
        rule: HighLatitudeRule,
    ) = PrayerTimes(coordinates, components, parameters.copy(highLatitudeRule = rule))

    private fun kotlin.time.Instant.toJava(): Instant = Instant.ofEpochMilli(toEpochMilliseconds())

    /** Arrondi de la méthode : minute supérieure (`Rounding.UP`) ou la plus proche (`NEAREST`, le cas général). */
    private fun round(t: Instant, rounding: Rounding): Instant = if (rounding == Rounding.UP) ceilToMinute(t) else roundToMinute(t)

    /** Minute inférieure (Fajr, imsak) : jamais après l'heure calculée. */
    internal fun floorToMinute(t: Instant): Instant = Instant.ofEpochSecond(t.epochSecond - t.epochSecond.mod(60L))

    /** Minute supérieure (Maghrib, iftar) : jamais avant l'heure calculée. */
    internal fun ceilToMinute(t: Instant): Instant {
        val floor = floorToMinute(t)
        return if (floor == t) t else floor.plusSeconds(60)
    }

    /** Arrondi à la minute la plus proche, comme Adhan (`Rounding.NEAREST`). */
    private fun roundToMinute(t: Instant): Instant {
        val s = t.epochSecond
        val r = s.mod(60L)
        return Instant.ofEpochSecond(if (r >= 30) s - r + 60 else s - r)
    }
}
