package tech.bagaly.seli.core.day

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Une ligne du tableau « 7 jours » : date civile, horaires (null au cercle polaire), date hégirienne du jour. */
data class WeekDay(val date: LocalDate, val times: PrayerDay?, val hijri: HijriDate?)

/** Un créneau pendant lequel tout ce qu'affichent les surfaces reste identique. */
data class Segment(val start: Instant, val end: Instant, val snapshot: DaySnapshot)

object SeliTimeline {

    /** Durée couverte par défaut : une journée et demie, pour ne jamais manquer le recalcul de minuit. */
    val DEFAULT_HORIZON: Duration = Duration.ofHours(36)

    /** Tableau « 7 jours » à partir de [from] (cahier 10, écran 3). */
    fun week(from: LocalDate, settings: SeliSettings, days: Int = 7): List<WeekDay> {
        val place = settings.place ?: return emptyList()
        return (0 until days).map { i ->
            val date = from.plusDays(i.toLong())
            WeekDay(
                date = date,
                times = PrayerCalculator.compute(
                    date, place, settings.calc,
                    ramadanNight = settings.hijriOf(date.plusDays(1))?.month == HijriDate.RAMADAN,
                ),
                hijri = settings.hijriOf(date),
            )
        }
    }

    /**
     * Les créneaux de [now] à [now] + [horizon] (cahier 7 et 18.2). Le contenu des complications et de
     * la tuile ne change qu'à une prière, à l'imsak (Ramadan) ou à minuit (date civile, pastille) : le
     * système passe d'un créneau à l'autre sans réveiller l'appli. Liste vide sans lieu ou au cercle
     * polaire (aucun horaire).
     */
    fun segments(now: Instant, settings: SeliSettings, horizon: Duration = DEFAULT_HORIZON): List<Segment> {
        val place = settings.place ?: return emptyList()
        val end = now.plus(horizon)
        val firstDate = now.atZone(place.zoneId).toLocalDate().minusDays(1)
        val lastDate = end.atZone(place.zoneId).toLocalDate().plusDays(1)
        val margin = settings.safeImsakMinutes * 60L

        val boundaries = sortedSetOf<Instant>()
        var date = firstDate
        while (!date.isAfter(lastDate)) {
            boundaries += date.atStartOfDay(place.zoneId).toInstant()
            week(date, settings, days = 1).single().times?.let { day ->
                PrayerKind.entries.forEach { boundaries += day[it].instant }
                boundaries += day[PrayerKind.FAJR].instant.minusSeconds(margin)
            }
            date = date.plusDays(1)
        }

        val starts = listOf(now) + boundaries.filter { it > now && it < end }
        // Créneaux contigus jusqu'au premier jour sans horaires (près du pôle) : la liste s'arrête là, sans trou
        // où le système afficherait un créneau dépassé (revue du 01/12, BC3). Les surfaces affichent « pas de
        // donnée » à partir de [coverageEnd], puis le recalcul de minuit reprend.
        val segments = mutableListOf<Segment>()
        for ((i, start) in starts.withIndex()) {
            val snapshot = SeliDay.snapshot(start, settings) ?: break
            segments += Segment(start, starts.getOrElse(i + 1) { end }, snapshot)
        }
        return segments
    }

    /** Fin des créneaux calculés quand ils s'arrêtent avant l'horizon (jour sans horaires), sinon null. */
    fun coverageEnd(segments: List<Segment>, now: Instant, horizon: Duration = DEFAULT_HORIZON): Instant? =
        segments.lastOrNull()?.end?.takeIf { it < now.plus(horizon) }
}
