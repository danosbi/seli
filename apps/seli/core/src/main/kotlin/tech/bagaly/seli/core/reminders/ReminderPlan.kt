package tech.bagaly.seli.core.reminders

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.day.TimedEvent
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant

/** Un rappel vibrant : une prière (réglée prière par prière), ou l'imsak les jours de jeûne. */
sealed interface Reminder {
    val at: Instant

    data class Prayer(val event: TimedEvent) : Reminder {
        override val at: Instant get() = event.instant
    }

    /** Imsak (précaution) = Fajr − marge ; le jeûne commence au Fajr (cahier 6.2). */
    data class Imsak(override val at: Instant, val fajr: PrayerTime, val minutes: Int) : Reminder
}

/**
 * Le prochain rappel à programmer (cahier 11 et décision du 29/11 : toutes les prières ou certaines
 * seulement). Un seul réveil à la fois : à chaque rappel, l'appli programme le suivant.
 */
object ReminderPlan {

    /**
     * Le prochain rappel à programmer : le premier après [after] (le dernier rappel livré) et pas plus vieux que
     * [stale]. Un rappel dû mais pas encore livré (fenêtre inexacte, veille profonde) reste donc le prochain même
     * si un recalcul a lieu juste après son heure (ouverture de l'appli à 13:02 pour le Dhohr de 13:00, revue du
     * 01/12, BC8) ; son heure est alors passée et le réveil est programmé tout de suite.
     */
    fun next(
        now: Instant,
        settings: SeliSettings,
        after: Instant = now,
        stale: java.time.Duration = java.time.Duration.ofMinutes(20),
    ): Reminder? {
        val from = maxOf(minOf(after, now), now.minus(stale))
        return candidates(now, settings).filter { it.at > from }.minByOrNull { it.at }
    }

    /**
     * Le rappel dû quand le réveil sonne : le **dernier** dont l'heure est passée (à une minute près), sans
     * remonter plus loin que [stale]. En Ramadan, au Fajr, c'est le Fajr et non l'imsak dix minutes plus tôt
     * (revue experte du 30/11).
     */
    fun due(now: Instant, settings: SeliSettings, stale: java.time.Duration = java.time.Duration.ofMinutes(20)): Reminder? =
        candidates(now, settings)
            .filter { it.at <= now.plusSeconds(60) && it.at > now.minus(stale) }
            .maxByOrNull { it.at }

    private fun candidates(now: Instant, settings: SeliSettings): List<Reminder> {
        if (!settings.remindersEnabled) return emptyList()
        val place = settings.place ?: return emptyList()
        val today = now.atZone(place.zoneId).toLocalDate()
        val candidates = mutableListOf<Reminder>()
        for (day in SeliTimeline.week(today.minusDays(1), settings, days = 4)) {
            val times = day.times ?: continue
            PrayerKind.entries.filter { it in settings.reminderKinds }.forEach {
                candidates += Reminder.Prayer(TimedEvent(it, times[it], day.date))
            }
            val fasting = settings.ramadanMode == RamadanMode.AUTO &&
                settings.hijriOf(day.date)?.month == HijriDate.RAMADAN
            val margin = settings.safeImsakMinutes
            // À 0 minute, l'imsak est le Fajr : pas de second rappel à la même heure si le Fajr en a déjà un.
            if (fasting && settings.imsakReminder && (margin > 0 || PrayerKind.FAJR !in settings.reminderKinds)) {
                val fajr = times[PrayerKind.FAJR]
                candidates += Reminder.Imsak(fajr.instant.minusSeconds(margin * 60L), fajr, margin)
            }
        }
        return candidates
    }
}
