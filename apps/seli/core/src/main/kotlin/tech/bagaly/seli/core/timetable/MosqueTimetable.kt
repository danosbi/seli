package tech.bagaly.seli.core.timetable

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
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
    /** Iqamas écrites sur l'affiche, là où elles sont sûres ; vide pour la plupart des affiches (décision du 24/12). */
    val iqamas: Map<LocalDate, Map<PrayerKind, LocalTime>> = emptyMap(),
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
        val prayers = prayers(calculated.date, place) ?: return calculated
        val times = PrayerKind.entries.associateWith { kind -> prayers[kind]?.let(::PrayerTime) ?: calculated[kind] }
        val ordered = PrayerKind.entries.zipWithNext().all { (a, b) -> times.getValue(a).instant < times.getValue(b).instant }
        return if (ordered) calculated.copy(times = times) else calculated
    }

    /**
     * Vrai si le calendrier donne les horaires de [date] à [place] : jour complet, prières dans l'ordre, lieu proche
     * (même test que [applyTo], hors Chourouq calculé).
     */
    fun covers(date: LocalDate, place: Place): Boolean = prayers(date, place) != null

    /**
     * Heures du calendrier pour [date] à [place], si le jour est complet et ses prières dans l'ordre (Chourouq compris
     * s'il est écrit) ; null sinon. Une Icha écrite avant le Maghrib, au plus tard à [LATEST_ISHA], est celle de la
     * nuit qui suit : après minuit (été aux hautes latitudes, revue du 12/12).
     */
    private fun prayers(date: LocalDate, place: Place): Map<PrayerKind, Instant>? {
        if (!appliesTo(place)) return null
        val entry = days[date] ?: return null
        if (PrayerKind.entries.any { it.isPrayer && it !in entry }) return null
        val times = entry.mapValues { (kind, t) -> instantOf(date, kind, t, maghrib = entry.getValue(PrayerKind.MAGHRIB), place) }
        val ordered = PrayerKind.entries.filter { it in times }.zipWithNext().all { (a, b) -> times.getValue(a) < times.getValue(b) }
        return times.takeIf { ordered }
    }

    /** Iqama écrite sur l'affiche pour [kind] le [date], si le calendrier est suivi ce jour-là à [place] ; null sinon. */
    fun iqama(date: LocalDate, kind: PrayerKind, place: Place): Instant? {
        val time = iqamas[date]?.get(kind) ?: return null
        if (!covers(date, place)) return null
        return instantOf(date, kind, time, maghrib = days.getValue(date).getValue(PrayerKind.MAGHRIB), place)
    }

    /** L'instant d'une heure écrite le [date] ; une Icha (ou son iqama) après minuit est celle de la nuit qui suit. */
    private fun instantOf(date: LocalDate, kind: PrayerKind, time: LocalTime, maghrib: LocalTime, place: Place): Instant {
        val afterMidnight = kind == PrayerKind.ISHA && time < maghrib && time <= LATEST_ISHA
        val day = if (afterMidnight) date.plusDays(1) else date
        return day.atTime(time).atZone(place.zoneId).toInstant()
    }

    /**
     * Forme enregistrée (DataStore de la montre, échange avec le téléphone) : une ligne d'en-tête, puis une ligne par
     * jour, « 2027-01-01;06:58;08:44;13:03;15:04;17:22;18:54 », case vide pour une heure absente. Environ 15 Ko pour un an.
     *
     * Les iqamas suivent, sur leurs propres lignes : « iqama;2027-01-01;07:18;;13:20;;;19:05 ». Une version de Seli
     * d'avant le 24/12 ignore ces lignes (son nombre de cases n'est pas celui d'un jour) et lit le reste.
     */
    fun encode(): String = buildString {
        append(HEADER).append(';').append(latitude).append(';').append(longitude).append(';')
        append(name.orEmpty().replace(';', ',').replace('\n', ' '))
        for ((date, times) in days.toSortedMap()) {
            append('\n').append(date).append(cells(times))
        }
        for ((date, times) in iqamas.toSortedMap()) {
            append('\n').append(IQAMA_LINE).append(';').append(date).append(cells(times))
        }
    }

    private fun cells(times: Map<PrayerKind, LocalTime>): String =
        PrayerKind.entries.joinToString("") { kind -> ";" + times[kind]?.toString().orEmpty() }

    companion object {
        private const val HEADER = "seli-timetable-1"
        private const val IQAMA_LINE = "iqama"

        /** Icha la plus tardive comprise comme « après minuit ». */
        private val LATEST_ISHA: LocalTime = LocalTime.of(3, 0)

        /** Au plus 800 jours gardés (un peu plus de deux ans) : la donnée échangée reste petite (limite de 100 Ko). */
        const val MAX_DAYS = 800

        /**
         * Lecture de [encode] ; null si l'en-tête est illisible, ou si des jours sont écrits mais qu'aucun n'est lisible
         * (format d'une version plus récente). Une ligne illisible est ignorée.
         */
        fun decode(text: String): MosqueTimetable? {
            val lines = text.lines()
            val head = lines.firstOrNull()?.split(';') ?: return null
            if (head.size < 3 || head[0] != HEADER) return null
            val lat = head[1].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
            val lon = head[2].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
            val name = head.drop(3).joinToString(";").ifBlank { null }?.take(100)
            val rows = lines.drop(1).map { it.split(';') }
            val (iqamaRows, dayRows) = rows.partition { it.first() == IQAMA_LINE }
            val days = dayRows.mapNotNull(::decodeDay).take(MAX_DAYS).toMap()
            if (days.isEmpty() && lines.drop(1).any { it.isNotBlank() }) return null
            val iqamas = iqamaRows.mapNotNull { decodeDay(it.drop(1)) }.toMap().filterKeys { it in days }
            return MosqueTimetable(name, lat, lon, days, iqamas)
        }

        /** Une date puis une case par prière ; null si la ligne ne se lit pas ou n'a aucune heure. */
        private fun decodeDay(cells: List<String>): Pair<LocalDate, Map<PrayerKind, LocalTime>>? {
            if (cells.size != PrayerKind.entries.size + 1) return null
            val date = try { LocalDate.parse(cells[0]) } catch (_: DateTimeParseException) { return null }
            val times = PrayerKind.entries.withIndex().mapNotNull { (i, kind) ->
                cells[i + 1].takeIf { it.isNotBlank() }?.let { c ->
                    try { kind to LocalTime.parse(c) } catch (_: DateTimeParseException) { null }
                }
            }.toMap()
            return (date to times).takeIf { times.isNotEmpty() }
        }
    }
}
