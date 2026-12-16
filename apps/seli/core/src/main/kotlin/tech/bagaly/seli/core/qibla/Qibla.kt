package tech.bagaly.seli.core.qibla

import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.Qibla as AdhanQibla
import tech.bagaly.seli.core.geo.CityIndex

/** Direction de la Qibla (cahier 10, écran 4). */
object Qibla {

    /** Coordonnées de la Kaaba retenues par Adhan. */
    const val KAABA_LATITUDE = 21.4225241
    const val KAABA_LONGITUDE = 39.8261818

    /** Force du champ terrestre à la surface, en microteslas. */
    private val EARTH_FIELD = 25f..65f

    /** Cap vers la Kaaba en degrés depuis le **nord géographique**, sens horaire, dans [0, 360). */
    fun bearing(latitude: Double, longitude: Double): Double {
        val d = AdhanQibla(Coordinates(latitude, longitude)).direction
        return ((d % 360.0) + 360.0) % 360.0
    }

    /** Distance jusqu'à la Kaaba, en kilomètres (grand cercle). */
    fun distanceKm(latitude: Double, longitude: Double): Double =
        CityIndex.distanceKm(latitude, longitude, KAABA_LATITUDE, KAABA_LONGITUDE)

    /**
     * Angle dont il faut tourner la flèche à l'écran, sachant le cap de la montre par rapport au nord
     * géographique (boussole déjà corrigée de la déclinaison magnétique). Dans [0, 360).
     */
    fun pointerAngle(qiblaBearing: Double, heading: Double): Double =
        (((qiblaBearing - heading) % 360.0) + 360.0) % 360.0

    /** Vrai quand la montre pointe vers la Qibla à [toleranceDegrees] près. */
    fun isAligned(qiblaBearing: Double, heading: Double, toleranceDegrees: Double = 5.0): Boolean {
        val a = pointerAngle(qiblaBearing, heading)
        return a <= toleranceDegrees || a >= 360.0 - toleranceDegrees
    }

    /**
     * Champ magnétique perturbé : la force mesurée ([measured], en microteslas) s'écarte de celle du champ terrestre
     * attendu ici ([expected]) : béton armé, radiateur, fils électriques, appareils, ce qui fait changer la direction
     * d'une pièce à l'autre. Au-delà de 25 % d'écart ; une fois signalé, jusqu'à revenir sous 15 %, pour ne pas
     * clignoter à la limite. Hors de 25 à 65 µT, les valeurs du champ terrestre, c'est perturbé aussi (demande du 16/12),
     * sauf là où le champ attendu en est lui-même proche (Brésil 23 µT, Sibérie 60 µT) : l'écart seul décide alors.
     * Même règle sur la montre et sur le téléphone.
     */
    fun isDisturbed(measured: Float?, expected: Float, wasDisturbed: Boolean): Boolean {
        if (measured == null || expected <= 0f) return false
        val gap = kotlin.math.abs(measured - expected) / expected
        if (gap > if (wasDisturbed) 0.15f else 0.25f) return true
        return gap > 0.15f && measured !in EARTH_FIELD
    }

    /** Lissage circulaire d'un cap en degrés (évite le saut 359° → 0°). */
    fun smoothHeading(previous: Double?, next: Double, factor: Double = 0.2): Double {
        if (previous == null) return next
        var delta = next - previous
        if (delta > 180) delta -= 360
        if (delta < -180) delta += 360
        return ((previous + factor * delta) % 360.0 + 360.0) % 360.0
    }
}
