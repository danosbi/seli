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

    fun next(now: Instant, settings: SeliSettings): Reminder? {
        if (!settings.remindersEnabled) return null
        val place = settings.place ?: return null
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
            // À 0 minute, l'imsak est le Fajr : pas de second rappel à la même heure.
            if (fasting && settings.imsakReminder && margin > 0) {
                val fajr = times[PrayerKind.FAJR]
                candidates += Reminder.Imsak(fajr.instant.minusSeconds(margin * 60L), fajr, margin)
            }
        }
        return candidates.filter { it.at > now }.minByOrNull { it.at }
    }
}
