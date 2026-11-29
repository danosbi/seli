package tech.bagaly.seli.core.geo

import java.time.ZoneId

/**
 * Un lieu de calcul : coordonnées + fuseau IANA.
 *
 * En mode « Ville choisie », le fuseau est celui de la ville (les horaires s'affichent dans ce
 * fuseau, cahier 18.4) ; en mode automatique, c'est celui de la montre.
 */
data class Place(
    val latitude: Double,
    val longitude: Double,
    val zoneId: ZoneId,
    val name: String? = null,
    /** Code pays ISO 3166-1 alpha-2 (« FR », « ML »…), sert à suggérer la méthode. */
    val countryCode: String? = null,
) {
    init {
        require(latitude in -90.0..90.0) { "latitude hors bornes : $latitude" }
        require(longitude in -180.0..180.0) { "longitude hors bornes : $longitude" }
    }
}
