package tech.bagaly.seli.core.calc

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Position du soleil à un instant donné (formules de la NOAA d'après Jean Meeus, « Astronomical Algorithms »,
 * chap. 25 ; précision ≈ 0,01° sur la déclinaison, quelques secondes sur l'équation du temps).
 *
 * Sert à un seul cas (revue du 01/12, BC1) : quand l'angle de l'Icha est **tout juste** atteint (fin de l'été
 * au-delà de ≈ 48°), Adhan calcule l'heure avec la déclinaison de 0 h TU ; près de minuit solaire l'erreur atteint
 * 6 à 24 min, parfois trop tôt. Ici, la hauteur du soleil est évaluée à l'instant même et l'heure trouvée par
 * dichotomie.
 */
internal object SolarPosition {

    /** Déclinaison (degrés) et équation du temps (minutes) à l'instant [t]. */
    fun at(t: Instant): Pair<Double, Double> {
        val jd = t.toEpochMilli() / 86_400_000.0 + 2_440_587.5
        val c = (jd - 2_451_545.0) / 36_525.0
        val l0 = norm(280.46646 + c * (36_000.76983 + c * 0.0003032))
        val m = 357.52911 + c * (35_999.05029 - 0.0001537 * c)
        val e = 0.016708634 - c * (0.000042037 + 0.0000001267 * c)
        val mr = Math.toRadians(m)
        val center = sin(mr) * (1.914602 - c * (0.004817 + 0.000014 * c)) +
            sin(2 * mr) * (0.019993 - 0.000101 * c) + sin(3 * mr) * 0.000289
        val omega = Math.toRadians(125.04 - 1934.136 * c)
        val lambda = Math.toRadians(l0 + center - 0.00569 - 0.00478 * sin(omega))
        val eps0 = 23.0 + (26.0 + (21.448 - c * (46.815 + c * (0.00059 - c * 0.001813))) / 60.0) / 60.0
        val eps = Math.toRadians(eps0 + 0.00256 * cos(omega))
        val declination = Math.toDegrees(asin(sin(eps) * sin(lambda)))
        val y = tan(eps / 2) * tan(eps / 2)
        val l0r = Math.toRadians(l0)
        val eot = 4 * Math.toDegrees(
            y * sin(2 * l0r) - 2 * e * sin(mr) + 4 * e * y * sin(mr) * cos(2 * l0r) -
                0.5 * y * y * sin(4 * l0r) - 1.25 * e * e * sin(2 * mr),
        )
        return declination to eot
    }

    /** Hauteur du soleil (degrés, sans réfraction) à l'instant [t] pour un lieu. */
    fun altitude(t: Instant, latitude: Double, longitude: Double): Double {
        val (declination, eot) = at(t)
        val utcMinutes = (t.epochSecond.mod(86_400L) + t.nano / 1e9) / 60.0
        val hourAngle = Math.toRadians((utcMinutes + eot + 4 * longitude) / 4.0 - 180.0)
        val phi = Math.toRadians(latitude)
        val delta = Math.toRadians(declination)
        return Math.toDegrees(asin(sin(phi) * sin(delta) + cos(phi) * cos(delta) * cos(hourAngle)))
    }

    /**
     * Instant du soir où le soleil passe sous −[angle]° après le passage au méridien du jour [date] (jour UTC,
     * comme Adhan), ou null s'il n'y descend pas avant le minuit solaire.
     */
    fun eveningCrossing(date: LocalDate, latitude: Double, longitude: Double, angle: Double): Instant? {
        val midnightUtc = date.atStartOfDay().toInstant(ZoneOffset.UTC)
        val approxNoon = midnightUtc.plusSeconds(((720 - 4 * longitude) * 60).toLong())
        val eot = at(approxNoon).second
        var lo = midnightUtc.plusSeconds(((720 - 4 * longitude - eot) * 60).toLong())
        var hi = lo.plusSeconds(12 * 3600)
        val target = -angle
        if (altitude(hi, latitude, longitude) > target) return null
        if (altitude(lo, latitude, longitude) < target) return null
        while (hi.epochSecond - lo.epochSecond > 1) {
            val mid = lo.plusSeconds((hi.epochSecond - lo.epochSecond) / 2)
            if (altitude(mid, latitude, longitude) > target) lo = mid else hi = mid
        }
        return hi
    }

    /**
     * Instant du matin où le soleil remonte au-dessus de −[angle]° avant le passage au méridien du jour [date] (jour
     * UTC, comme Adhan), ou null s'il n'y est pas descendu depuis le minuit solaire (revue du 02/12 : le Fajr d'Adhan
     * dérive jusqu'à une heure le jour où l'angle redevient atteignable, comme l'Icha de BC1).
     */
    fun morningCrossing(date: LocalDate, latitude: Double, longitude: Double, angle: Double): Instant? {
        val midnightUtc = date.atStartOfDay().toInstant(ZoneOffset.UTC)
        val approxNoon = midnightUtc.plusSeconds(((720 - 4 * longitude) * 60).toLong())
        val eot = at(approxNoon).second
        var hi = midnightUtc.plusSeconds(((720 - 4 * longitude - eot) * 60).toLong())
        var lo = hi.minusSeconds(12 * 3600)
        val target = -angle
        if (altitude(lo, latitude, longitude) > target) return null
        if (altitude(hi, latitude, longitude) < target) return null
        while (hi.epochSecond - lo.epochSecond > 1) {
            val mid = lo.plusSeconds((hi.epochSecond - lo.epochSecond) / 2)
            if (altitude(mid, latitude, longitude) < target) lo = mid else hi = mid
        }
        return lo
    }

    private fun norm(x: Double) = ((x % 360.0) + 360.0) % 360.0
}
