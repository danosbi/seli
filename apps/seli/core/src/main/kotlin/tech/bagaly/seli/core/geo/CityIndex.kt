package tech.bagaly.seli.core.geo

import java.io.BufferedReader
import java.text.Normalizer
import java.time.DateTimeException
import java.time.ZoneId
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Une ville de la liste GeoNames hors ligne (CC BY 4.0, https://www.geonames.org). */
data class City(
    val name: String,
    /** Nom français quand il diffère (« Le Caire », « La Mecque »), sinon null. */
    val frenchName: String?,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timeZone: String,
) {
    fun displayName(french: Boolean): String = if (french && frenchName != null) frenchName else name

    /** Lieu de calcul ; fuseau de la ville, ou [fallbackZone] si le fuseau est inconnu du système. */
    fun toPlace(french: Boolean, fallbackZone: ZoneId): Place {
        val zone = try {
            ZoneId.of(timeZone)
        } catch (_: DateTimeException) {
            fallbackZone
        }
        return Place(latitude, longitude, zone, displayName(french), countryCode)
    }
}

/**
 * Recherche hors ligne dans la liste de villes (cahier 5) : sans accents ni casse, par début de nom,
 * puis début de mot, puis contenu ; à rang égal, la ville la plus peuplée d'abord (ordre du fichier).
 */
class CityIndex(val cities: List<City>) {

    private val keys: List<Pair<String, String?>> = cities.map { normalize(it.name) to it.frenchName?.let(::normalize) }

    fun search(query: String, limit: Int = 20): List<City> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val ranked = ArrayList<Pair<Int, Int>>()
        for (i in cities.indices) {
            val (name, french) = keys[i]
            val rank = minOf(rank(name, q), french?.let { rank(it, q) } ?: Int.MAX_VALUE)
            if (rank != Int.MAX_VALUE) ranked += rank to i
        }
        return ranked.sortedWith(compareBy({ it.first }, { it.second })).take(limit).map { cities[it.second] }
    }

    /** Ville la plus proche (pour nommer une position et en déduire le pays). */
    fun nearest(latitude: Double, longitude: Double): City? =
        cities.minByOrNull { distanceKm(latitude, longitude, it.latitude, it.longitude) }

    private fun rank(key: String, q: String): Int = when {
        key.startsWith(q) -> 0
        key.contains(" $q") -> 1
        key.contains(q) -> 2
        else -> Int.MAX_VALUE
    }

    companion object {
        /** Lit le format produit par tools/seli/build_cities.py (texte déjà décompressé). */
        fun read(reader: BufferedReader): CityIndex = CityIndex(
            reader.lineSequence().filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t')
                City(
                    name = f[0],
                    frenchName = f[1].ifEmpty { null },
                    countryCode = f[2],
                    latitude = f[3].toDouble(),
                    longitude = f[4].toDouble(),
                    timeZone = f[5],
                )
            }.toList(),
        )

        fun normalize(s: String): String =
            Normalizer.normalize(s, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.ROOT)
                .replace(Regex("[-'’`.,]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        /** Distance du grand cercle (formule de haversine), en kilomètres. */
        fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * 6371.0 * asin(sqrt(a))
        }
    }
}
