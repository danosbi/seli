package tech.bagaly.seli.core.eve

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate

/** La question de la veille porte sur le début du Ramadan ou sur l'Aïd al-Fitr (cahier 6.1). */
enum class EveTopic { RAMADAN, EID }

/** Réponses proposées (cahier 6.1) ; « aujourd'hui » n'existe que pour le Ramadan. */
enum class EveAnswer { TOMORROW, DAY_AFTER, TODAY, NOT_YET }

/**
 * Une veille : le jour civil [date] dont la date hégirienne (avec le décalage) est le 29 Cha'bane ou le
 * 29 Ramadan. [key] identifie la question pour ne la poser qu'une fois (« 1448-9 » = début du Ramadan 1448).
 */
data class Eve(val topic: EveTopic, val date: LocalDate, val hijriYear: Int) {
    val month: Int get() = if (topic == EveTopic.RAMADAN) HijriDate.RAMADAN else HijriDate.SHAWWAL
    val key: String get() = "$hijriYear-$month"
}

/**
 * « Le Ramadan commence-t-il demain chez vous ? » / « L'Aïd est-il demain chez vous ? » (cahier 6.1,
 * décision du 29/11 : observation locale par défaut). Posée après le Maghrib du 29, relancée après l'Icha
 * puis le lendemain matin si la réponse est « Pas encore annoncé ». La réponse règle le décalage hégirien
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
            else -> null
        }
    }

    /** Premier jour du mois annoncé par la réponse, ou null (« Pas encore annoncé », « aujourd'hui » pour l'Aïd). */
    fun startFor(eve: Eve, answer: EveAnswer): LocalDate? = when (answer) {
        EveAnswer.TOMORROW -> eve.date.plusDays(1)
        EveAnswer.DAY_AFTER -> eve.date.plusDays(2)
        EveAnswer.TODAY -> if (eve.topic == EveTopic.RAMADAN) eve.date else null
        EveAnswer.NOT_YET -> null
    }

    /**
     * Réglages après une réponse : le début du mois est noté comme observé, le décalage s'aligne dessus pour
     * les mois suivants, et la question ne sera plus posée. Pour l'Aïd, le début du Ramadan est noté aussi
     * (calculé s'il n'a pas été observé), pour que le Ramadan garde ses numéros de jour (30 jours possibles).
     */
    fun answer(eve: Eve, answer: EveAnswer, settings: SeliSettings): SeliSettings {
        val start = startFor(eve, answer) ?: return settings
        val observed = settings.observedMonthStarts.toMutableMap()
        if (eve.topic == EveTopic.EID) {
            val ramadanKey = HijriCalendar.key(eve.hijriYear, HijriDate.RAMADAN)
            if (ramadanKey !in observed) {
                (0L..31L).map { eve.date.minusDays(it) }
                    .firstOrNull { settings.hijriOf(it) == HijriDate(eve.hijriYear, HijriDate.RAMADAN, 1) }
                    ?.let { observed[ramadanKey] = it }
            }
        }
        observed[eve.key] = start
        // On ne garde que l'année écoulée : de quoi relier le Ramadan à l'Aïd, rien de plus.
        val recent = observed.filterValues { !it.isBefore(start.minusDays(400)) }
        val offset = offsetFor(start, HijriDate(eve.hijriYear, eve.month, 1), settings.safeHijriOffset) ?: settings.safeHijriOffset
        return settings.copy(hijriOffset = offset, observedMonthStarts = recent, eveAnsweredKey = eve.key, eveSnoozeUntil = 0L)
    }

    /** Décalage (−2…+2) qui fait commencer [target] le jour [start] dans le calcul, le plus proche de [current]. */
    fun offsetFor(start: LocalDate, target: HijriDate, current: Int): Int? = HijriCalendar.OFFSET_RANGE
        .filter { HijriCalendar.of(start, it) == target && HijriCalendar.of(start.minusDays(1), it) != target }
        .minByOrNull { kotlin.math.abs(it - current) }

    /**
     * La question à poser à [now], ou null : de Maghrib de la veille au Maghrib du lendemain, si l'option est
     * active, la question pas encore répondue et pas remise à plus tard ([SeliSettings.eveSnoozeUntil]).
     */
    fun pending(now: Instant, settings: SeliSettings): Eve? {
        if (!settings.eveQuestion) return null
        val place = settings.place ?: return null
        val today = now.atZone(place.zoneId).toLocalDate()
        for (date in listOf(today, today.minusDays(1))) {
            val eve = eveOn(date, settings) ?: continue
            if (eve.key == settings.eveAnsweredKey) return null
            val from = maghrib(date, settings) ?: continue
            val until = maghrib(date.plusDays(1), settings) ?: continue
            if (now >= from && now < until && now.toEpochMilli() >= settings.eveSnoozeUntil) return eve
        }
        return null
    }

    /** Prochain instant où poser (ou reposer) la question, pour programmer un réveil ; null s'il n'y en a pas. */
    fun nextAsk(now: Instant, settings: SeliSettings): Instant? {
        if (!settings.eveQuestion) return null
        val place = settings.place ?: return null
        val today = now.atZone(place.zoneId).toLocalDate()
        val candidates = mutableListOf<Instant>()
        for (i in -1L..40L) {
            val date = today.plusDays(i)
            val eve = eveOn(date, settings) ?: continue
            if (eve.key == settings.eveAnsweredKey) continue
            val from = maghrib(date, settings) ?: continue
            val until = maghrib(date.plusDays(1), settings) ?: continue
            val snooze = Instant.ofEpochMilli(settings.eveSnoozeUntil)
            // Au Maghrib de la veille, puis de nouveau au Chourouq du lendemain (la notification du soir expire
            // à minuit : ses réponses « demain » ne seraient plus justes).
            val morning = PrayerCalculator.compute(date.plusDays(1), place, settings.calc)?.get(PrayerKind.SUNRISE)?.instant
            for (base in listOfNotNull(from, morning)) {
                val at = maxOf(base, snooze)
                if (at < until && at > now) candidates += at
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

    /** « Pas encore annoncé » : reposer après l'Icha, puis le lendemain matin (au Chourouq). */
    fun snoozeUntil(now: Instant, eve: Eve, settings: SeliSettings): Instant? {
        val place = settings.place ?: return null
        // Même Icha que celle affichée (Umm al-Qura : 120 min les nuits de Ramadan).
        val ramadanNight = settings.hijriOf(eve.date.plusDays(1))?.month == HijriDate.RAMADAN
        val isha = PrayerCalculator.compute(eve.date, place, settings.calc, ramadanNight)?.get(PrayerKind.ISHA)?.instant
        val morning = PrayerCalculator.compute(eve.date.plusDays(1), place, settings.calc)?.get(PrayerKind.SUNRISE)?.instant
        return listOfNotNull(isha, morning).firstOrNull { it > now }
    }

    private fun maghrib(date: LocalDate, settings: SeliSettings): Instant? {
        val place = settings.place ?: return null
        return PrayerCalculator.compute(date, place, settings.calc)?.get(PrayerKind.MAGHRIB)?.instant
    }
}
