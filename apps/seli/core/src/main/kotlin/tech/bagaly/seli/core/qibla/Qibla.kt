package tech.bagaly.seli.core.qibla

import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.Qibla as AdhanQibla
import tech.bagaly.seli.core.geo.CityIndex

/** Direction de la Qibla (cahier 10, écran 4). */
object Qibla {

    /** Coordonnées de la Kaaba retenues par Adhan. */
    const val KAABA_LATITUDE = 21.4225241
    const val KAABA_LONGITUDE = 39.8261818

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
}
