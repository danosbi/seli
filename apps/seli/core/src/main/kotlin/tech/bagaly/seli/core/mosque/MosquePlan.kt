package tech.bagaly.seli.core.mosque

import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.temporal.ChronoUnit
import kotlin.math.min

/** Journée recopiée au dernier calage, gardée pour être complétée à l'autre saison ; elle ne vaut qu'à ce lieu. */
data class MosqueEntry(val day: MosqueDay, val latitude: Double, val longitude: Double) {
    constructor(day: MosqueDay, place: Place) : this(day, place.latitude, place.longitude)

    fun validAt(place: Place): Boolean =
        CityIndex.distanceKm(latitude, longitude, place.latitude, place.longitude) <= SeliSettings.LOCATION_MOVE_KM
}

/**
 * Dates de « Caler sur ma mosquée » (décision du 16/12) : on recopie les horaires qu'on a, aujourd'hui par défaut. Une
 * seule date suffit. La deuxième, à l'autre saison, est facultative : jamais imposée passée (en décembre, Seli demandait
 * le 21 juin passé), mais proposée au choix pour qui a déjà le calendrier ([usefulDates]) ; un rappel, qu'on peut couper,
 * propose la prochaine ce jour-là. Même règle sur la montre et le téléphone.
 */
object MosquePlan {
    /** Écart, en jours dans l'année, à partir duquel deux dates couvrent deux saisons. */
    const val SEASONS_DAYS = 60L

    /** Heure du rappel « Ajoutez les horaires du 21 juin pour affiner ». */
    val REMIND_AT: LocalTime = LocalTime.of(10, 0)

    /** Rappel arrivé trop tard (montre éteinte, rangée) : plus montré après ce délai. */
    private const val LATE_DAYS = 14L

    /** Écart entre deux dates dans l'année, sans compter les années (16 décembre 2026 et 2027 : 0). */
    fun seasonGap(a: LocalDate, b: LocalDate): Long {
        val d = Math.floorMod(ChronoUnit.DAYS.between(a, b), 365L)
        return min(d, 365L - d)
    }

    /** La prochaine date utile après [first] : le 21 juin ou le 21 décembre de l'autre saison, jamais avant [today]. */
    fun nextUseful(first: LocalDate, today: LocalDate): LocalDate {
        val month = if (first.month in Month.APRIL..Month.SEPTEMBER) Month.DECEMBER else Month.JUNE
        val date = LocalDate.of(today.year, month, 21)
        return if (date.isBefore(today)) date.plusYears(1) else date
    }

    /**
     * Les deux dates utiles entre lesquelles choisir, la dernière passée puis la prochaine (demande du 16/12 au soir) : le
     * soleil a les mêmes heures à une minute près d'une année à l'autre, les deux donnent le même calcul.
     */
    fun usefulDates(first: LocalDate, today: LocalDate): List<LocalDate> =
        nextUseful(first, today).let { listOf(it.minusYears(1), it) }

    /** La journée gardée, si elle complète [date] : même lieu, autre saison. */
    fun kept(settings: SeliSettings, date: LocalDate): MosqueDay? {
        val place = settings.place ?: return null
        return settings.mosqueKept?.takeIf { it.validAt(place) && seasonGap(it.day.date, date) >= SEASONS_DAYS }?.day
    }

    /**
     * Les réglages après « Appliquer » : le calcul trouvé ; avec une seule date, elle est gardée, et le rappel posé si
     * [remind]. Avec deux saisons, il n'y a plus rien à compléter.
     */
    fun applied(s: SeliSettings, days: List<MosqueDay>, result: MosqueFitResult, remind: Boolean, today: LocalDate): SeliSettings {
        val place = s.place
        val first = days.firstOrNull()?.takeIf { place != null && !severalSeasons(days) }
        return s.copy(
            calc = result.settings,
            methodConfirmed = true,
            mosqueKept = if (first != null && place != null) MosqueEntry(first, place) else null,
            mosqueRemindOn = first?.takeIf { remind }?.let { nextUseful(it.date, today) }?.takeIf { it > today },
        )
    }

    internal fun severalSeasons(days: List<MosqueDay>): Boolean =
        days.indices.any { i -> (i + 1 until days.size).any { j -> seasonGap(days[i].date, days[j].date) >= SEASONS_DAYS } }

    /**
     * Date proposée dans les réglages des rappels : celle du rappel posé, ou la prochaine utile ; null quand il n'y a
     * rien à compléter (aucun calage sur une date, autre lieu, calendrier de la mosquée suivi ce jour-là).
     */
    fun reminderDate(s: SeliSettings, today: LocalDate): LocalDate? {
        val place = s.place ?: return null
        val kept = s.mosqueKept?.takeIf { it.validAt(place) } ?: return null
        val date = s.mosqueRemindOn ?: nextUseful(kept.day.date, today)
        val last = s.timetable?.lastDate
        return date.takeIf { last == null || last < it }
    }

    /** Instant du rappel posé ; null : aucun, rappels coupés, ou jour passé depuis trop longtemps. */
    fun reminderAt(s: SeliSettings, now: Instant): Instant? {
        val zone = s.place?.zoneId ?: return null
        val on = s.mosqueRemindOn ?: return null
        if (!s.remindersEnabled || reminderDate(s, now.atZone(zone).toLocalDate()) != on) return null
        val at = on.atTime(REMIND_AT).atZone(zone).toInstant()
        return at.takeIf { now < it.plus(LATE_DAYS, ChronoUnit.DAYS) }
    }
}
