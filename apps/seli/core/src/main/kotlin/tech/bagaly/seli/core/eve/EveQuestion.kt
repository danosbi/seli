package tech.bagaly.seli.core.eve

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate

/**
 * La question de la veille porte sur le début du Ramadan, sur l'Aïd al-Fitr (cahier 6.1) ou sur le début de
 * Dhou al-hijja, qui fixe l'Aïd al-Adha (décision du 30/11 : annoncé après l'observation du croissant le
 * 29 Dhou al-qi'da, en France comme au Mali).
 */
enum class EveTopic(val month: Int) {
    RAMADAN(HijriDate.RAMADAN),
    EID(HijriDate.SHAWWAL),
    DHUL_HIJJA(HijriDate.DHUL_HIJJA),
    ;

    companion object {
        fun ofMonth(month: Int): EveTopic? = entries.firstOrNull { it.month == month }
    }
}

/**
 * Réponses proposées (cahier 6.1) ; « aujourd'hui » (le mois a commencé aujourd'hui) existe pour le Ramadan et
 * Dhou al-hijja (décision du 30/11 : mêmes réponses que pour le Ramadan), pas pour l'Aïd al-Fitr.
 */
enum class EveAnswer { TOMORROW, DAY_AFTER, TODAY, NOT_YET }

/**
 * Une veille : le jour civil [date] dont la date hégirienne (avec le décalage) est le 29 Cha'bane ou le
 * 29 Ramadan. [key] identifie la question pour ne la poser qu'une fois (« 1448-9 » = début du Ramadan 1448).
 */
data class Eve(val topic: EveTopic, val date: LocalDate, val hijriYear: Int) {
    val month: Int get() = topic.month
    val key: String get() = "$hijriYear-$month"
}

/**
 * « Le Ramadan commence-t-il demain chez vous ? » / « L'Aïd est-il demain chez vous ? » (cahier 6.1,
 * décision du 29/11 : observation locale par défaut). Posée après l'Icha du 29 (décision du 01/12 : plus au
 * Maghrib, moment du rappel et de l'iftar), relancée le lendemain matin si la réponse est « Pas encore annoncé ». La réponse règle le décalage hégirien
 * pour que le mois commence le bon jour.
 */
object EveQuestion {

    /** La veille dont [date] fait partie, ou null. */
    fun eveOn(date: LocalDate, settings: SeliSettings): Eve? {
        val h = settings.hijriOf(date) ?: return null
        if (h.day != 29) return null
        return when (h.month) {
            HijriDate.SHABAN -> Eve(EveTopic.RAMADAN, date, h.year)
            HijriDate.RAMADAN -> Eve(EveTopic.EID, date, h.year)
            HijriDate.DHUL_QIDA -> Eve(EveTopic.DHUL_HIJJA, date, h.year)
            else -> null
        }
    }

    /** Premier jour du mois annoncé par la réponse, ou null (« Pas encore annoncé », « aujourd'hui » pour l'Aïd). */
    fun startFor(eve: Eve, answer: EveAnswer): LocalDate? = when (answer) {
        EveAnswer.TOMORROW -> eve.date.plusDays(1)
        EveAnswer.DAY_AFTER -> eve.date.plusDays(2)
        EveAnswer.TODAY -> if (eve.topic != EveTopic.EID) eve.date else null
        EveAnswer.NOT_YET -> null
    }

    /**
     * Réglages après une réponse : le début du mois est noté comme observé, le décalage s'aligne dessus pour
     * les mois suivants, et la question ne sera plus posée. Le début du mois précédent est noté aussi (calculé
     * s'il n'a pas été observé) : pour l'Aïd, le Ramadan garde ses numéros de jour (30 jours possibles).
     */
    fun answer(eve: Eve, answer: EveAnswer, settings: SeliSettings): SeliSettings {
        val start = startFor(eve, answer) ?: return settings
        val observed = settings.observedMonthStarts.toMutableMap()
        // Le début du mois qui s'achève est noté aussi (calculé s'il n'a pas été observé) : le décalage se
        // réaligne sur la réponse, et sans cela ce mois aurait reculé avec lui (« 29 » au lieu de « 30 » le
        // soir de la veille). Seulement s'il garde 29 ou 30 jours.
        val previousMonth = eve.month - 1
        val previousKey = HijriCalendar.key(eve.hijriYear, previousMonth)
        if (previousKey !in observed) {
            (0L..31L).map { eve.date.minusDays(it) }
                .firstOrNull { settings.hijriOf(it) == HijriDate(eve.hijriYear, previousMonth, 1) }
                ?.takeIf { java.time.temporal.ChronoUnit.DAYS.between(it, start) in 29L..30L }
                ?.let { observed[previousKey] = it }
        }
        observed[eve.key] = start
        // On ne garde que l'année écoulée : de quoi relier le Ramadan à l'Aïd, rien de plus.
        val recent = observed.filterValues { !it.isBefore(start.minusDays(400)) }
        val offset = offsetFor(start, HijriDate(eve.hijriYear, eve.month, 1), settings.safeHijriOffset) ?: settings.safeHijriOffset
        return settings.copy(hijriOffset = offset, observedMonthStarts = recent, eveAnsweredKey = eve.key, eveSnoozeUntil = 0L)
    }

    /** Date de l'Aïd al-Adha (10 Dhou al-hijja) si le mois commence le lendemain de la veille [eve]. */
    fun eidAdhaIfYes(eve: Eve): LocalDate = eve.date.plusDays(10)

    /** Un début de mois noté après une réponse (ou corrigé dans les réglages). */
    data class MonthStart(val key: String, val topic: EveTopic, val hijriYear: Int, val start: LocalDate)

    /** Les débuts de mois notés, du plus récent au plus ancien : on peut les corriger dans les réglages. */
    fun recorded(settings: SeliSettings): List<MonthStart> = settings.observedMonthStarts.mapNotNull { (key, start) ->
        // Clé abîmée (« 1448 » sans tiret) : ignorée, sans plantage (revue du 02/12).
        val parts = key.split("-").takeIf { it.size == 2 } ?: return@mapNotNull null
        val (year, month) = parts.map { it.toIntOrNull() ?: return@mapNotNull null }
        val topic = EveTopic.ofMonth(month) ?: return@mapNotNull null
        MonthStart(key, topic, year, start)
    }.sortedByDescending { it.start }

    /**
     * Débuts possibles pour corriger [entry] : la veille, le jour noté et le lendemain. Le Ramadan garde 29 ou
     * 30 jours quand son début et l'Aïd sont tous deux notés.
     */
    fun corrections(entry: MonthStart, settings: SeliSettings): List<LocalDate> {
        val observed = settings.observedMonthStarts
        val ramadan = observed[HijriCalendar.key(entry.hijriYear, HijriDate.RAMADAN)]
        val eid = observed[HijriCalendar.key(entry.hijriYear, HijriDate.SHAWWAL)]
        return (-1L..1L).map { entry.start.plusDays(it) }.filter { d ->
            val length = when (entry.topic) {
                EveTopic.RAMADAN -> eid?.let { java.time.temporal.ChronoUnit.DAYS.between(d, it) }
                EveTopic.EID -> ramadan?.let { java.time.temporal.ChronoUnit.DAYS.between(it, d) }
                EveTopic.DHUL_HIJJA -> null
            }
            d == entry.start || length == null || length in 29L..30L
        }
    }

    /**
     * Corrige le début noté [key] (réponse donnée par erreur). Le décalage se réaligne s'il s'agit du dernier
     * mois noté, comme après une réponse.
     */
    fun correct(key: String, start: LocalDate, settings: SeliSettings): SeliSettings {
        val entry = recorded(settings).firstOrNull { it.key == key } ?: return settings
        var observed = settings.observedMonthStarts + (key to start)
        // Le mois précédent noté à la réponse (Cha'bane, Dhou al-qi'da) est oublié s'il n'a plus 29 ou 30 jours.
        val previousKey = HijriCalendar.key(entry.hijriYear, entry.topic.month - 1)
        val previousStart = observed[previousKey]
        if (entry.topic != EveTopic.EID && previousStart != null &&
            java.time.temporal.ChronoUnit.DAYS.between(previousStart, start) !in 29L..30L
        ) {
            observed = observed - previousKey
        }
        val latest = recorded(settings).first().key == key
        val offset = if (latest) {
            offsetFor(start, HijriDate(entry.hijriYear, entry.topic.month, 1), settings.safeHijriOffset) ?: settings.safeHijriOffset
        } else {
            settings.safeHijriOffset
        }
        return settings.copy(observedMonthStarts = observed, hijriOffset = offset)
    }

    /**
     * Efface le début noté [key] (« Revenir au calcul ») : le début du mois précédent noté avec la réponse est
     * oublié aussi, le décalage se réaligne sur la dernière réponse restante (0 s'il n'en reste pas), et la
     * question sera reposée si sa veille n'est pas passée.
     */
    fun forget(key: String, settings: SeliSettings): SeliSettings {
        val entry = recorded(settings).firstOrNull { it.key == key } ?: return settings
        var observed = settings.observedMonthStarts - key
        if (entry.topic != EveTopic.EID) observed = observed - HijriCalendar.key(entry.hijriYear, entry.topic.month - 1)
        val remaining = settings.copy(observedMonthStarts = observed)
        val offset = recorded(remaining).firstOrNull()?.let {
            offsetFor(it.start, HijriDate(it.hijriYear, it.topic.month, 1), settings.safeHijriOffset)
        } ?: if (recorded(remaining).isEmpty()) 0 else settings.safeHijriOffset
        return remaining.copy(
            hijriOffset = offset,
            eveAnsweredKey = if (settings.eveAnsweredKey == key) null else settings.eveAnsweredKey,
            eveSnoozeUntil = 0L,
        )
    }

    /** Décalage (−2…+2) qui fait commencer [target] le jour [start] dans le calcul, le plus proche de [current]. */
    fun offsetFor(start: LocalDate, target: HijriDate, current: Int): Int? = HijriCalendar.OFFSET_RANGE
        .filter { HijriCalendar.of(start, it) == target && HijriCalendar.of(start.minusDays(1), it) != target }
        .minByOrNull { kotlin.math.abs(it - current) }

    /**
     * La question à poser à [now], ou null : de l'Icha de la veille au Maghrib du lendemain, si l'option est
     * active, la question pas encore répondue et pas remise à plus tard ([SeliSettings.eveSnoozeUntil]).
     */
    fun pending(now: Instant, settings: SeliSettings): Eve? {
        if (!settings.eveQuestion) return null
        val place = settings.place ?: return null
        val today = now.atZone(place.zoneId).toLocalDate()
        for (date in listOf(today, today.minusDays(1))) {
            val eve = eveOn(date, settings) ?: continue
            if (eve.key == settings.eveAnsweredKey) return null
            val from = ask(date, settings) ?: continue
            val until = maghrib(date.plusDays(1), settings) ?: continue
            if (now >= from && now < until && now >= snooze(settings, until)) return eve
        }
        return null
    }

    /**
     * Prochain instant où poser (ou reposer) la question, pour programmer un réveil ; null s'il n'y en a pas.
     * [after] : dernière fois que la question a été posée. Une question due mais pas encore posée (réveil retardé,
     * recalcul juste après l'Icha) reste à poser tant que sa fenêtre n'est pas finie (BC8) ; l'instant rendu
     * peut alors être passé : réveil tout de suite.
     */
    fun nextAsk(now: Instant, settings: SeliSettings, after: Instant = now): Instant? {
        if (!settings.eveQuestion) return null
        val place = settings.place ?: return null
        val today = now.atZone(place.zoneId).toLocalDate()
        val candidates = mutableListOf<Instant>()
        for (i in -1L..40L) {
            val date = today.plusDays(i)
            val eve = eveOn(date, settings) ?: continue
            if (eve.key == settings.eveAnsweredKey) continue
            val from = ask(date, settings) ?: continue
            val until = maghrib(date.plusDays(1), settings) ?: continue
            val snooze = snooze(settings, until)
            // À l'Icha de la veille, puis de nouveau au Chourouq du lendemain (la notification du soir expire
            // à minuit : ses réponses « demain » ne seraient plus justes).
            val morning = PrayerCalculator.compute(date.plusDays(1), place, settings.calc)?.get(PrayerKind.SUNRISE)?.instant
            for (base in listOfNotNull(from, morning)) {
                val at = maxOf(base, snooze)
                if (at < until && at > minOf(after, now) && now < until) candidates += at
            }
        }
        return candidates.minOrNull()
    }

    /**
     * Les réponses dépendent du jour où l'on répond : le soir de la veille, « demain » est le lendemain ; le
     * lendemain matin, le même début de mois se dit « aujourd'hui » (revue experte du 30/11). [daysAfterEve] :
     * 0 le soir de la veille, 1 le lendemain.
     */
    fun daysAfterEve(eve: Eve, today: LocalDate): Int = java.time.temporal.ChronoUnit.DAYS.between(eve.date, today).toInt()

    /**
     * Report en cours pour une fenêtre qui finit à [until]. Un report légitime finit toujours avant la fin de sa
     * fenêtre (Chourouq ou Maghrib du lendemain) ; une valeur au-delà vient d'une ancienne version (report
     * « pour toujours », revue du 01/12, BC7) : on l'ignore pour que la question revienne.
     */
    private fun snooze(settings: SeliSettings, until: Instant): Instant {
        val snooze = Instant.ofEpochMilli(settings.eveSnoozeUntil)
        return if (snooze > until) Instant.EPOCH else snooze
    }

    /**
     * Réponse « Pas encore annoncé » : la question revient au Chourouq du lendemain (décision du 01/12) ; donnée
     * après le Chourouq, elle n'est plus reposée pour cette veille (fin de la fenêtre au Maghrib) : le calendrier
     * calculé s'applique, corrigeable dans Réglages. Jamais de report au-delà de la fenêtre.
     */
    fun notYet(now: Instant, eve: Eve, settings: SeliSettings): SeliSettings {
        val end = maghrib(eve.date.plusDays(1), settings) ?: return settings
        val until = snoozeUntil(now, eve, settings)?.takeIf { it < end } ?: end
        return settings.copy(eveSnoozeUntil = until.toEpochMilli())
    }

    /** « Pas encore annoncé » : reposer le lendemain matin (au Chourouq). */
    fun snoozeUntil(now: Instant, eve: Eve, settings: SeliSettings): Instant? {
        val place = settings.place ?: return null
        val morning = PrayerCalculator.compute(eve.date.plusDays(1), place, settings.calc)?.get(PrayerKind.SUNRISE)?.instant
        return morning?.takeIf { it > now }
    }

    /**
     * Début de la fenêtre de la question : l'Icha de la veille, celle qui est affichée (Umm al-Qura : 120 min les
     * nuits de Ramadan) ; le Maghrib si l'Icha manque.
     */
    fun ask(date: LocalDate, settings: SeliSettings): Instant? {
        val place = settings.place ?: return null
        val ramadanNight = settings.hijriOf(date.plusDays(1))?.month == HijriDate.RAMADAN
        return PrayerCalculator.compute(date, place, settings.calc, ramadanNight)?.get(PrayerKind.ISHA)?.instant
            ?: maghrib(date, settings)
    }

    private fun maghrib(date: LocalDate, settings: SeliSettings): Instant? {
        val place = settings.place ?: return null
        return PrayerCalculator.compute(date, place, settings.calc)?.get(PrayerKind.MAGHRIB)?.instant
    }
}
