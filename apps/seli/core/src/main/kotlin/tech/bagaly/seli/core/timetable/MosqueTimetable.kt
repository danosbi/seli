package tech.bagaly.seli.core.timetable

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * Calendrier de la mosquée, importé par l'appli compagnon (photo ou fichier, décision du 12/12) : la montre suit ces
 * heures telles quelles les jours qu'il couvre, et calcule les autres.
 *
 * - Il ne vaut qu'autour du lieu où il a été importé ([latitude], [longitude] ; même rayon que le changement de lieu,
 *   [SeliSettings.LOCATION_MOVE_KM]) : en voyage, Seli calcule.
 * - Un jour n'est suivi que si ses cinq prières sont là et dans l'ordre ; le Chourouq, absent de beaucoup d'affiches,
 *   est alors calculé. Un jour illisible reste vide : jamais d'heure inventée.
 */
data class MosqueTimetable(
    /** Nom donné à l'import (« Mosquée de Niort »), facultatif. */
    val name: String?,
    val latitude: Double,
    val longitude: Double,
    val days: Map<LocalDate, Map<PrayerKind, LocalTime>>,
) {
    val firstDate: LocalDate? get() = days.keys.minOrNull()
    val lastDate: LocalDate? get() = days.keys.maxOrNull()

    /** Vrai si le calendrier vaut pour [place]. */
    fun appliesTo(place: Place): Boolean =
        CityIndex.distanceKm(latitude, longitude, place.latitude, place.longitude) <= SeliSettings.LOCATION_MOVE_KM

    /**
     * Les horaires de [calculated] (même date) remplacés par ceux du calendrier ; [calculated] tel quel si le jour
     * manque, est incomplet ou dans le désordre, ou si le lieu est autre.
     */
    fun applyTo(calculated: PrayerDay, place: Place): PrayerDay {
        if (!appliesTo(place)) return calculated
        val entry = days[calculated.date] ?: return calculated
        if (PrayerKind.entries.any { it.isPrayer && it !in entry }) return calculated
        val times = PrayerKind.entries.associateWith { kind ->
            entry[kind]?.let { PrayerTime(calculated.date.atTime(it).atZone(place.zoneId).toInstant()) } ?: calculated[kind]
        }
        val ordered = PrayerKind.entries.zipWithNext().all { (a, b) -> times.getValue(a).instant < times.getValue(b).instant }
        return if (ordered) calculated.copy(times = times) else calculated
    }

    /** Vrai si le calendrier donne les horaires de [date] à [place] (jour complet, lieu proche). */
    fun covers(date: LocalDate, place: Place): Boolean =
        appliesTo(place) && days[date]?.keys?.containsAll(PrayerKind.entries.filter { it.isPrayer }) == true

    /**
     * Forme enregistrée (DataStore de la montre, échange avec le téléphone) : une ligne d'en-tête, puis une ligne par
     * jour, « 2027-01-01;06:58;08:44;13:03;15:04;17:22;18:54 », case vide pour une heure absente. Environ 15 Ko pour un an.
     */
    fun encode(): String = buildString {
        append(HEADER).append(';').append(latitude).append(';').append(longitude).append(';')
        append(name.orEmpty().replace(';', ',').replace('\n', ' '))
        for ((date, times) in days.toSortedMap()) {
            append('\n').append(date)
            for (kind in PrayerKind.entries) append(';').append(times[kind]?.toString().orEmpty())
        }
    }

    companion object {
        private const val HEADER = "seli-timetable-1"

        /** Lecture de [encode] ; null si l'en-tête est illisible. Une ligne illisible est ignorée. */
        fun decode(text: String): MosqueTimetable? {
            val lines = text.lines()
            val head = lines.firstOrNull()?.split(';') ?: return null
            if (head.size < 3 || head[0] != HEADER) return null
            val lat = head[1].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
            val lon = head[2].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
            val name = head.drop(3).joinToString(";").ifBlank { null }
            val days = lines.drop(1).mapNotNull { line ->
                val cells = line.split(';')
                if (cells.size != PrayerKind.entries.size + 1) return@mapNotNull null
                val date = try { LocalDate.parse(cells[0]) } catch (_: DateTimeParseException) { return@mapNotNull null }
                val times = PrayerKind.entries.withIndex().mapNotNull { (i, kind) ->
                    cells[i + 1].takeIf { it.isNotBlank() }?.let { c ->
                        try { kind to LocalTime.parse(c) } catch (_: DateTimeParseException) { null }
                    }
                }.toMap()
                (date to times).takeIf { times.isNotEmpty() }
            }.toMap()
            return MosqueTimetable(name, lat, lon, days)
        }
    }
}
