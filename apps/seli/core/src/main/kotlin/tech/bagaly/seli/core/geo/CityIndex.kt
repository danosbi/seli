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
    /** Région (GeoNames admin1), seulement pour les homonymes d'un même pays (« Springfield », « Badr »). */
    val region: String? = null,
) {
    fun displayName(french: Boolean): String = if (french && frenchName != null) frenchName else name

    /**
     * Lieu de calcul, au fuseau de la ville ; null si ce fuseau est inconnu de la montre. Jamais de fuseau de
     * repli : une ville d'Afrique de l'Ouest calculée à l'heure de Paris serait décalée sans que rien ne le dise.
     * [CityIndex.read] écarte déjà ces villes, elles ne sont donc jamais proposées.
     */
    fun toPlace(french: Boolean): Place? {
        val zone = try {
            ZoneId.of(timeZone)
        } catch (_: DateTimeException) {
            return null
        }
        return Place(latitude, longitude, zone, displayName(french), countryCode)
    }
}

/**
 * Recherche hors ligne dans la liste de villes (cahier 5) : sans accents ni casse, par nom exact (« San » au Mali avant
 * les dizaines de « San… », revue du 11/12), début de nom, puis début de mot, puis contenu ; à rang égal, la ville la plus peuplée d'abord (ordre du fichier).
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

    /**
     * Fuseau légal d'une position : celui de la ville la plus proche, à [ZONE_RADIUS_KM] au plus ; null au-delà (en
     * mer, dans un désert). Décision du 05/12 (= BC32) : les horaires d'un lieu sont toujours à l'heure de ce lieu,
     * jamais à celle de la montre (Niort reste à l'heure de Paris quand la montre est réglée sur Bamako).
     */
    fun zoneAt(latitude: Double, longitude: Double): ZoneId? {
        val city = nearest(latitude, longitude) ?: return null
        if (distanceKm(latitude, longitude, city.latitude, city.longitude) > ZONE_RADIUS_KM) return null
        return runCatching { ZoneId.of(city.timeZone) }.getOrNull()
    }

    private fun rank(key: String, q: String): Int = when {
        key == q -> 0
        key.startsWith(q) -> 1
        key.contains(" $q") -> 2
        key.contains(q) -> 3
        else -> Int.MAX_VALUE
    }

    companion object {
        /** Distance au-delà de laquelle la ville la plus proche ne donne plus le fuseau d'une position. */
        const val ZONE_RADIUS_KM = 300.0

        /**
         * Lit le format produit par tools/seli/build_cities.py (texte déjà décompressé). Les villes dont le fuseau
         * est inconnu de la montre (système trop ancien) sont écartées : sans fuseau sûr, pas d'horaires.
         */
        fun read(reader: BufferedReader, knownZones: Set<String> = ZoneId.getAvailableZoneIds()): CityIndex = CityIndex(
            reader.lineSequence().filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t')
                City(
                    name = f[0],
                    frenchName = f[1].ifEmpty { null },
                    countryCode = f[2],
                    latitude = f[3].toDouble(),
                    longitude = f[4].toDouble(),
                    timeZone = f[5],
                    region = f.getOrNull(6)?.ifEmpty { null },
                )
            }.filter { it.timeZone in knownZones }.toList(),
        )

        fun normalize(s: String): String =
            Normalizer.normalize(s, Normalizer.Form.NFD)
                .replace(MARKS, "")
                .lowercase(Locale.ROOT)
                .let { text -> buildString { text.forEach { append(LETTERS[it] ?: it) } } }
                .replace(PUNCTUATION, " ")
                .replace(SPACES, " ")
                .trim()

        // Compilées une fois : recompilées à chaque nom, elles faisaient l'essentiel des 3 s de chargement des 31 000
        // villes sur un téléphone (14/12).
        private val MARKS = Regex("\\p{M}+")
        private val PUNCTUATION = Regex("[-–'’‘ʻʼʿ`.,]")
        private val SPACES = Regex("\\s+")

        /** Lettres qui ne se décomposent pas en lettre + accent : « Diyarbakır », « Wrocław », « Tromsø » (revue du 11/12). */
        private val LETTERS = mapOf(
            'ı' to "i", 'ł' to "l", 'ø' to "o", 'đ' to "d", 'ð' to "d", 'ħ' to "h", 'ə' to "e", 'ŋ' to "n",
            'ɓ' to "b", 'ɗ' to "d", 'ƙ' to "k", 'ɛ' to "e", 'ɔ' to "o", 'ß' to "ss", 'æ' to "ae", 'œ' to "oe", 'þ' to "th",
        )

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
