package tech.bagaly.seli.core.calc

import com.batoulapps.adhan2.HighLatitudeRule
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sin

/**
 * Hautes latitudes (cahier 4.4 et 18.3).
 *
 * Adhan 0.0.7 expose `HighLatitudeRule.recommendedFor(coordinates)` (et non `recommended()`), mais
 * il ne regarde que `latitude > 48` : il oublie l'hémisphère sud. On réimplémente donc la règle ici
 * avec la valeur absolue de la latitude.
 */
object HighLatitude {

    /** Latitude au-delà de laquelle on recommande le « septième de la nuit » (comme Adhan). */
    const val SEVENTH_OF_NIGHT_LATITUDE = 48.0

    fun recommendedFor(latitude: Double): HighLatitudeRule =
        if (abs(latitude) > SEVENTH_OF_NIGHT_LATITUDE) HighLatitudeRule.SEVENTH_OF_THE_NIGHT
        else HighLatitudeRule.MIDDLE_OF_THE_NIGHT

    /**
     * Vrai si le soleil descend au moins à −[angle]° pendant la nuit qui suit le jour [nightOf].
     *
     * Hauteur minimale du soleil (culmination inférieure) : h = |φ + δ| − 90°.
     * À Paris (48,86° N) au solstice d'été, δ ≈ 23,44° → h ≈ −17,7° : le Fajr à 18° n'existe pas.
     */
    fun angleReachable(latitude: Double, longitude: Double, nightOf: LocalDate, angle: Double): Boolean =
        margin(latitude, longitude, nightOf, angle) >= 0.0

    /**
     * De combien de degrés le soleil descend sous −[angle]° au plus bas de la nuit qui suit [nightOf] (négatif :
     * il n'y descend pas). Sous [PRECISE_MARGIN], l'heure d'Adhan n'est plus fiable (revue du 01/12, BC1).
     */
    fun margin(latitude: Double, longitude: Double, nightOf: LocalDate, angle: Double): Double {
        val declination = solarDeclination(nightOf, longitude)
        val lowest = abs(latitude + declination) - 90.0
        return -lowest - angle
    }

    /** Marge (degrés) sous laquelle l'Icha est recalculée précisément ([SolarPosition]) : écart d'Adhan > 1 min. */
    const val PRECISE_MARGIN = 3.0

    /**
     * Déclinaison du soleil (degrés) au minuit solaire local qui suit le jour [date].
     * Formule simplifiée de l'Astronomical Almanac (précision ≈ 0,01°), largement suffisante ici.
     */
    internal fun solarDeclination(date: LocalDate, longitude: Double): Double {
        val j2000EpochDay = 10957L // 2000-01-01
        val n = (date.toEpochDay() - j2000EpochDay) + 0.5 - longitude / 360.0
        val meanLongitude = 280.460 + 0.9856474 * n
        val meanAnomaly = Math.toRadians(357.528 + 0.9856003 * n)
        val eclipticLongitude = Math.toRadians(
            meanLongitude + 1.915 * sin(meanAnomaly) + 0.020 * sin(2 * meanAnomaly),
        )
        val obliquity = Math.toRadians(23.439 - 0.0000004 * n)
        return Math.toDegrees(asin(sin(obliquity) * sin(eclipticLongitude)))
    }
}
