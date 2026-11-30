package tech.bagaly.seli.core.special

import tech.bagaly.seli.core.hijri.HijriDate
import java.time.DayOfWeek
import java.time.LocalDate

/** Moment de la journée civile, par rapport au Fajr et au Maghrib du jour. */
enum class DayPhase {
    /** De minuit au Fajr : fin de la nuit commencée la veille au Maghrib. */
    NIGHT_BEFORE_FAJR,

    /** Du Fajr au Maghrib. */
    DAY,

    /** Du Maghrib à minuit : le jour hégirien suivant a commencé. */
    EVENING,
}

/** Complément ajouté à la pastille du Ramadan (cahier 12.1, règle 1). */
sealed interface RamadanNote {
    /** Pendant la journée qui précède : « ce soir : nuit impaire » / « ce soir : nuit du 27 ». */
    data class Tonight(val night: Int, val isNight27: Boolean) : RamadanNote

    /** Pendant la nuit elle-même (du Maghrib au Fajr) : « nuit impaire » / « nuit du 27 ». */
    data class Night(val night: Int, val isNight27: Boolean) : RamadanNote

    /** À partir du 20 au soir : « 10 dernières nuits ». */
    data object LastTenNights : RamadanNote

    /** 17 Ramadan, niveau « tous ». */
    data object Badr : RamadanNote

    /** Fin du mois : « Aïd demain ? » le 29 (dépend de l'observation), « Aïd demain » le 30. */
    data class EidTomorrow(val uncertain: Boolean) : RamadanNote
}

/** La pastille : une seule à la fois (cahier 12.1). */
sealed interface Badge {
    val tone: Tone

    /** « Ramadan · jour N » (+ complément). Jamais « N/30 ». */
    data class Ramadan(val day: Int, val note: RamadanNote?) : Badge {
        override val tone get() = Tone.GOLD
    }

    /** Jour spécial aujourd'hui (le jour hégirien a commencé au Maghrib précédent). */
    data class Today(val day: SpecialDay) : Badge {
        override val tone get() = day.tone
    }

    /** Veille garantie : « Demain : Mi-Cha'bane ». */
    /**
     * Veille d'un jour spécial. [uncertain] : début du Ramadan pas encore confirmé (le 29 Cha'bane, comme
     * « Aïd demain ? » le 29 Ramadan) — affiché « Ramadan demain ? » (revue experte du 30/11).
     */
    data class Tomorrow(val day: SpecialDay, val uncertain: Boolean = false) : Badge {
        override val tone get() = day.tone
    }

    /** Rappel gris : « Ramadan dans 12 jours », « Achoura dans 5 jours ». */
    data class Reminder(val day: SpecialDay, val inDays: Int) : Badge {
        override val tone get() = Tone.GRAY
    }
}

/**
 * Règle de la pastille (cahier 6.3 et 12.1), par priorité :
 * 1. Ramadan en cours (+ nuits, Badr, Aïd demain) ;
 * 2. jour spécial aujourd'hui ;
 * 3. veille d'un jour spécial (garantie, avant tout rappel ; elle passe aussi avant une période en
 *    cours comme les jours blancs, pour qu'aucun jour unique n'arrive sans être annoncé la veille) ;
 * 4. rappels : Ramadan 14 jours avant au plus, les autres 7 jours avant au plus ; le plus proche
 *    l'emporte, à égalité le Ramadan ;
 * 5. option « lundi et jeudi » : « Demain : Jeûne du lundi » la veille, « Jeûne du lundi » le jour même
 *    jusqu'au Maghrib ; jamais pendant le Ramadan, l'Aïd ou les jours de Tachriq (jeûne interdit) ;
 * 6. sinon rien (`null`).
 */
object BadgeRule {

    const val RAMADAN_REMINDER_DAYS = 14
    const val OTHER_REMINDER_DAYS = 7

    /**
     * @param date date civile locale.
     * @param hijriOf date hégirienne (décalage compris) qui couvre la journée d'une date civile.
     * @param meccaHijriOf idem sans décalage local, pour l'option « Jour d'Arafat selon La Mecque » ;
     *   null si l'option est désactivée.
     * @param mondayThursdayFast option « Jeûne du lundi et du jeudi » (indépendante du niveau choisi).
     */
    fun compute(
        date: LocalDate,
        phase: DayPhase,
        setting: SpecialDaysSetting,
        hijriOf: (LocalDate) -> HijriDate?,
        meccaHijriOf: ((LocalDate) -> HijriDate?)? = null,
        mondayThursdayFast: Boolean = false,
    ): Badge? = special(date, phase, setting, hijriOf, meccaHijriOf)
        ?: if (mondayThursdayFast) weeklyFast(date, phase, hijriOf) else null

    /** Jeûne du lundi et du jeudi : le jour même (jusqu'au Maghrib), sinon la veille. */
    private fun weeklyFast(date: LocalDate, phase: DayPhase, hijriOf: (LocalDate) -> HijriDate?): Badge? {
        fun fastOn(civil: LocalDate): SpecialDay? {
            val day = when (civil.dayOfWeek) {
                DayOfWeek.MONDAY -> SpecialDay.MONDAY_FAST
                DayOfWeek.THURSDAY -> SpecialDay.THURSDAY_FAST
                else -> return null
            }
            val h = hijriOf(civil) ?: return null
            val forbiddenOrRamadan = h.month == HijriDate.RAMADAN ||
                (h.month == HijriDate.SHAWWAL && h.day == 1) ||
                (h.month == HijriDate.DHUL_HIJJA && h.day in 10..13)
            return if (forbiddenOrRamadan) null else day
        }
        if (phase != DayPhase.EVENING) fastOn(date)?.let { return Badge.Today(it) }
        return fastOn(date.plusDays(1))?.let { Badge.Tomorrow(it) }
    }

    private fun special(
        date: LocalDate,
        phase: DayPhase,
        setting: SpecialDaysSetting,
        hijriOf: (LocalDate) -> HijriDate?,
        meccaHijriOf: ((LocalDate) -> HijriDate?)?,
    ): Badge? {
        if (setting == SpecialDaysSetting.NONE) return null
        // Date civile dont la date hégirienne est celle en cours (le jour hégirien change au Maghrib).
        val base = if (phase == DayPhase.EVENING) date.plusDays(1) else date
        val current = hijriOf(base) ?: return null

        if (current.month == HijriDate.RAMADAN) {
            return ramadan(date, phase, current, setting, hijriOf)
        }

        fun eventsOn(civil: LocalDate): List<SpecialDay> {
            val h = hijriOf(civil) ?: return emptyList()
            val mecca = meccaHijriOf?.invoke(civil)
            return SpecialDay.entries.filter { day ->
                day.shownWith(setting) && when {
                    day == SpecialDay.ARAFAT && mecca != null -> day.occursOn(mecca)
                    day == SpecialDay.RAMADAN -> false // géré à part : veille et rappel seulement
                    else -> day.occursOn(h)
                }
            }
        }

        fun startsOn(civil: LocalDate): List<SpecialDay> {
            val before = eventsOn(civil.minusDays(1)).toSet()
            val starting = eventsOn(civil).filter { it !in before }.toMutableList()
            val h = hijriOf(civil)
            if (h != null && SpecialDay.RAMADAN.shownWith(setting) && SpecialDay.RAMADAN.occursOn(h)) {
                starting += SpecialDay.RAMADAN
            }
            return starting
        }

        val today = eventsOn(base).maxByOrNull { it.priority }
        val tomorrow = startsOn(base.plusDays(1)).maxByOrNull { it.priority }
        // Veille garantie : une période (jours blancs, Tachriq…) laisse passer l'annonce d'un jour unique.
        if (today != null && !(today.isRange && tomorrow != null && !tomorrow.isRange)) return Badge.Today(today)
        if (tomorrow != null) {
            val uncertain = tomorrow == SpecialDay.RAMADAN && hijriOf(date)?.day == 29
            return Badge.Tomorrow(tomorrow, uncertain)
        }

        for (k in 2..RAMADAN_REMINDER_DAYS) {
            val starting = startsOn(base.plusDays(k.toLong()))
                .filter { it == SpecialDay.RAMADAN || k <= OTHER_REMINDER_DAYS }
            starting.maxByOrNull { it.priority }?.let { return Badge.Reminder(it, k) }
        }
        return null
    }

    private fun ramadan(
        date: LocalDate,
        phase: DayPhase,
        current: HijriDate,
        setting: SpecialDaysSetting,
        hijriOf: (LocalDate) -> HijriDate?,
    ): Badge {
        // Le numéro du jour de jeûne suit la journée civile (cahier 6.1) ; le premier soir, c'est le jour 1.
        val fast = hijriOf(date)
        val dayNumber = if (fast?.month == HijriDate.RAMADAN) fast.day else 1
        val all = setting == SpecialDaysSetting.ALL

        val note: RamadanNote? = if (phase == DayPhase.DAY) {
            val tonight = current.day + 1
            when {
                current.day == 29 -> RamadanNote.EidTomorrow(uncertain = true)
                current.day >= 30 -> RamadanNote.EidTomorrow(uncertain = false)
                tonight in 21..29 && tonight % 2 == 1 -> RamadanNote.Tonight(tonight, isNight27 = all && tonight == 27)
                all && current.day == 17 -> RamadanNote.Badr
                current.day >= 21 -> RamadanNote.LastTenNights
                else -> null
            }
        } else {
            val night = current.day
            when {
                night in 21..29 && night % 2 == 1 -> RamadanNote.Night(night, isNight27 = all && night == 27)
                all && night == 17 -> RamadanNote.Badr
                night >= 21 -> RamadanNote.LastTenNights
                else -> null
            }
        }
        return Badge.Ramadan(dayNumber, note)
    }
}
