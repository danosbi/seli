package tech.bagaly.seli.core.reminders

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.day.TimedEvent
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Duration
import java.time.Instant

/** Un rappel vibrant : une prière (réglée prière par prière), ou l'imsak les jours de jeûne. */
sealed interface Reminder {
    val at: Instant

    /**
     * Identité du rappel (« 2026-11-29:DHUHR », « 2027-02-20:IMSAK ») : la même si l'heure bouge d'une minute
     * (ajustement, nouvelle position), pour ne jamais rappeler deux fois la même prière (revue du 02/12).
     */
    val id: String

    /** Rappel que celui-ci ne fait que rattraper : s'il a déjà été livré, celui-ci n'a plus lieu d'être. */
    val replaces: Reminder? get() = null

    /** [advanceMinutes] : rappel avant l'heure (Joumou'a, 11/12 ; toutes les prières, 17/12) ; 0 : à l'heure. */
    data class Prayer(
        val event: TimedEvent,
        val advanceMinutes: Int = 0,
        /** Heure de la Joumou'a ou avance réglée : le réglage fait partie de l'identité, en changer donne un autre rappel. */
        val setting: String = "",
        override val replaces: Reminder? = null,
    ) : Reminder {
        override val at: Instant get() = event.instant.minusSeconds(advanceMinutes * 60L)
        override val id: String get() = "${event.date}:${event.kind}$setting"

        /** Identité du rappel à l'heure même, pour un rappel en avance ; null s'il est déjà à l'heure. */
        val onTimeId: String? get() = if (advanceMinutes > 0) id.removeSuffix("-$advanceMinutes") else null
    }

    /** Imsak (précaution) = Fajr − marge ; le jeûne commence au Fajr (cahier 6.2). */
    data class Imsak(override val at: Instant, val fajr: PrayerTime, val minutes: Int, val date: java.time.LocalDate) : Reminder {
        override val id: String get() = "$date:IMSAK"
    }
}

/**
 * Le prochain rappel à programmer (cahier 11 et décision du 29/11 : toutes les prières ou certaines
 * seulement). Un seul réveil à la fois : à chaque rappel, l'appli programme le suivant.
 */
object ReminderPlan {

    /**
     * Le prochain rappel à programmer : le premier à venir, ou un rappel passé depuis moins de [stale] et après
     * [after] (le dernier livré) s'il est **celui qui était programmé** ([scheduled]) et pas encore livré : ouverture
     * de l'appli à 13:02 pour le Dhohr de 13:00 programmé mais pas encore sonné (revue du 01/12, BC8) ; son heure est
     * alors passée et le réveil est programmé tout de suite. Un rappel qui vient d'apparaître dans le passé (prière
     * réactivée à 13:10, heure décalée d'une minute par un ajustement) n'est pas rattrapé, et un rappel déjà livré
     * ([delivered], prévu à [deliveredAt]) ne revient jamais (revue du 02/12), sauf si son heure a changé de plus de
     * [SAME] (voyage, revue du 11/12). [scheduled] null : sans mémoire (rattrapage permis).
     */
    fun next(
        now: Instant,
        settings: SeliSettings,
        after: Instant = now,
        stale: Duration = Duration.ofMinutes(20),
        scheduled: String? = null,
        delivered: String? = null,
        deliveredAt: Instant? = null,
    ): Reminder? {
        val from = maxOf(minOf(after, now), now.minus(stale))
        return candidates(now, settings)
            .filterNot { done(it, delivered, deliveredAt) }
            .filter { it.at > now || (it.at > from && (scheduled == null || it.id == scheduled)) }
            .minByOrNull { it.at }
    }

    /**
     * Le rappel dû quand le réveil sonne : le **dernier** dont l'heure est passée, sans remonter plus loin que
     * [stale] et jamais celui déjà livré ([delivered]). En Ramadan, au Fajr, c'est le Fajr et non l'imsak dix minutes
     * plus tôt (revue experte du 30/11). Jamais un rappel à venir, même à une minute près : à Oslo l'été, l'Icha bornée
     * à 01:17 et le Fajr à 01:18 donnaient deux rappels du Fajr et aucun de l'Icha (revue du 02/12).
     */
    fun due(
        now: Instant,
        settings: SeliSettings,
        stale: Duration = Duration.ofMinutes(20),
        delivered: String? = null,
        deliveredAt: Instant? = null,
    ): Reminder? =
        candidates(now, settings)
            .filterNot { done(it, delivered, deliveredAt) }
            .filter { it.at <= now.plusSeconds(2) && it.at > now.minus(stale) }
            .maxByOrNull { it.at }

    /**
     * Jusqu'à quand la notification d'un rappel reste affichée (décision de Daouda du 09/12) : jusqu'à la prière
     * suivante, pour qu'un Fajr qui a vibré pendant le sommeil se voie encore au réveil (avant : 30 minutes). Le
     * Chourouq n'est pas une prière : le Fajr reste jusqu'au Dhohr ; l'Icha jusqu'au Fajr du lendemain ; l'imsak
     * jusqu'au Fajr. Null si aucune heure n'est connue (lieu absent, latitude extrême) : l'appli garde alors 30 minutes.
     */
    fun shownUntil(reminder: Reminder, settings: SeliSettings): Instant? {
        val place = settings.place ?: return null
        val start = reminder.at.atZone(place.zoneId).toLocalDate()
        // Depuis la veille : à Reykjavik en juin, l'Icha d'un jour tombe après minuit (revue du 11/12).
        return SeliTimeline.week(start.minusDays(1), settings, days = 3)
            .flatMap { day -> day.times?.let { times -> PRAYERS.map { times[it].instant } } ?: emptyList() }
            // Rappel de la Joumou'a en avance : la prière suivante est l'Asr, pas la Joumou'a elle-même.
            .filter { it > if (reminder is Reminder.Prayer) reminder.event.instant else reminder.at }
            .minOrNull()
    }

    /**
     * Déjà rappelé : même identité que le dernier rappel livré, et à peu près la même heure. Même jour et même prière à
     * plus de [SAME] d'écart, c'est un autre lieu : le Maghrib qui a sonné à Istanbul doit encore sonner le soir à
     * Paris (revue du 11/12). [at] null : heure inconnue (mémoire d'une version d'avant), l'identité suffit.
     */
    private fun done(reminder: Reminder, delivered: String?, at: Instant?): Boolean {
        if (delivered == null) return false
        val replaced = reminder.replaces
        if (replaced != null && done(replaced, delivered, at)) return true
        // Le Fajr a sonné : l'imsak du même jour ne revient pas si l'on retarde le Fajr juste après (revue du 11/12).
        // De même, l'heure a sonné : le rappel qui la précède ne revient pas si l'on retarde la prière (17/12).
        val same = reminder.id == delivered || (reminder is Reminder.Imsak && delivered == "${reminder.date}:${PrayerKind.FAJR}") ||
            (reminder is Reminder.Prayer && reminder.onTimeId == delivered)
        return same && (at == null || Duration.between(at, reminder.at).abs() <= SAME)
    }

    /**
     * Écart jusqu'auquel une même prière reste le même rappel : un réglage changé après coup (ajustement de −30 à +30,
     * Asr hanafite, autre méthode) ne la refait pas sonner. Un voyage qui décale une prière d'une heure dure plus d'une
     * heure : elle est alors déjà passée à l'arrivée, ou bien l'écart est plus grand.
     */
    private val SAME: Duration = Duration.ofMinutes(2L * CalcSettings.MAX_ADJUSTMENT)

    /** Les cinq prières, sans le Chourouq. */
    private val PRAYERS = PrayerKind.entries - PrayerKind.SUNRISE

    /**
     * Rappels de la Joumou'a (décision du 11/12). En avance : un second, à l'heure même, ne sert que si le premier n'a
     * pas été livré (réglage changé à 12 h 40, montre éteinte à 12 h 30) ; jamais les deux.
     */
    private fun jumuah(event: TimedEvent, settings: SeliSettings): List<Reminder> {
        val advance = settings.safeJumuahAdvance
        if (settings.jumuah == null && advance == 0) return prayer(event, settings)
        val key = ":${settings.jumuah?.time ?: ""}"
        // Pas de délai propre à la Joumou'a : comme les autres prières, rappel en avance compris (17/12).
        if (advance == 0) return prayer(event, settings, key)
        val early = Reminder.Prayer(event, advance, "$key-$advance")
        return listOf(early, Reminder.Prayer(event, setting = key, replaces = early))
    }

    /** Rappel à l'heure, précédé si on l'a choisi d'un rappel en avance (décision du 17/12) : les deux sonnent. */
    private fun prayer(event: TimedEvent, settings: SeliSettings, key: String = ""): List<Reminder> {
        val advance = settings.safeReminderAdvance
        val onTime = Reminder.Prayer(event, setting = key)
        return if (advance == 0) listOf(onTime) else listOf(Reminder.Prayer(event, advance, "$key-$advance"), onTime)
    }

    private fun candidates(now: Instant, settings: SeliSettings): List<Reminder> {
        if (!settings.remindersEnabled) return emptyList()
        val place = settings.place ?: return emptyList()
        val today = now.atZone(place.zoneId).toLocalDate()
        val candidates = mutableListOf<Reminder>()
        for (day in SeliTimeline.week(today.minusDays(1), settings, days = 4)) {
            val times = day.times ?: continue
            PrayerKind.entries.filter { it in settings.reminderKinds }.forEach {
                val event = TimedEvent(it, times[it], day.date)
                if (event.isJumuah) candidates += jumuah(event, settings) else candidates += prayer(event, settings)
            }
            val fasting = settings.ramadanMode == RamadanMode.AUTO &&
                settings.hijriOf(day.date)?.month == HijriDate.RAMADAN
            val margin = settings.safeImsakMinutes
            // À 0 minute, l'imsak est le Fajr : pas de second rappel à la même heure si le Fajr en a déjà un.
            if (fasting && settings.imsakReminder && (margin > 0 || PrayerKind.FAJR !in settings.reminderKinds)) {
                val fajr = times[PrayerKind.FAJR]
                // L'imsak prévient déjà au même instant que le rappel en avance du Fajr : un seul des deux.
                val at = fajr.instant.minusSeconds(margin * 60L)
                candidates.removeAll { it is Reminder.Prayer && it.advanceMinutes > 0 && it.event.kind == PrayerKind.FAJR && it.at == at }
                candidates += Reminder.Imsak(fajr.instant.minusSeconds(margin * 60L), fajr, margin, day.date)
            }
        }
        return candidates
    }
}
