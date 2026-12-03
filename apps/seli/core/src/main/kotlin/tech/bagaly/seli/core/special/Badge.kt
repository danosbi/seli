package tech.bagaly.seli.core.special

import tech.bagaly.seli.core.hijri.HijriCalendar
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

    /** 17 Ramadan, niveau « tous » : événement de jour, de minuit à minuit. */
    data object Badr : RamadanNote

    /** Le soir du 16 Ramadan, du Maghrib à minuit : « demain : bataille de Badr ». */
    data object BadrTomorrow : RamadanNote

    /** Fin du mois : « Aïd demain ? » le 29 (dépend de l'observation), « Aïd demain » le 30. */
    data class EidTomorrow(val uncertain: Boolean) : RamadanNote
}

/** La pastille : une seule à la fois (cahier 12.1). */
sealed interface Badge {
    val tone: Tone

    /** Pastille du Ramadan : « jour N », et avant le premier Fajr « Ramadan demain » puis « Ramadan » (BC26). */
    val isRamadan: Boolean
        get() = this is Ramadan || (this is Today && day == SpecialDay.RAMADAN) ||
            (this is Tomorrow && day == SpecialDay.RAMADAN)

    /** « Ramadan · jour N » (+ complément). Jamais « N/30 ». */
    data class Ramadan(val day: Int, val note: RamadanNote?) : Badge {
        override val tone get() = Tone.GOLD
    }

    /** Jour spécial aujourd'hui (le jour hégirien a commencé au Maghrib précédent). */
    data class Today(val day: SpecialDay) : Badge {
        override val tone get() = day.tone
    }

    /**
     * Veille d'un jour spécial de jour (« Demain : Achoura »), ou du Ramadan pendant la journée qui précède.
     * [uncertain] : début du Ramadan ou Aïd al-Fitr pas encore confirmé (le 29 Cha'bane ou le 29 Ramadan, soir de la
     * question de la veille) — affiché « Ramadan demain ? » / « Aïd demain ? » (revue experte du 30/11).
     */
    data class Tomorrow(val day: SpecialDay, val uncertain: Boolean = false) : Badge {
        override val tone get() = day.tone
    }

    /** Journée qui précède un événement de nuit : « Ce soir : Mi-Cha'bane » (décision du 30/11). */
    data class Tonight(val day: SpecialDay) : Badge {
        override val tone get() = day.tone
    }

    /** Rappel gris : « Ramadan dans 12 jours », « Achoura dans 5 jours ». */
    data class Reminder(val day: SpecialDay, val inDays: Int) : Badge {
        override val tone get() = Tone.GRAY
    }
}

/**
 * Règle de la pastille (cahier 6.3 et 12.1, décision du 30/11 sur les événements de jour et de nuit), par priorité :
 * 1. Ramadan en cours, à partir du Maghrib (+ nuits, Badr, Aïd demain) ;
 * 2. événement de nuit en cours (du Maghrib au Fajr) : « Mi-Cha'bane » ;
 * 3. le soir (du Maghrib à minuit) : l'annonce de demain, « Demain : Achoura », puis l'événement de jour du jour ;
 *    dans la journée (de minuit au Maghrib) : l'événement de jour du jour (« Achoura »), puis l'annonce, « Ce soir :
 *    Mi-Cha'bane » ou « Demain : X » (une période comme les jours blancs laisse passer l'annonce d'un jour unique) ;
 *    la date hégirienne, elle, change toujours au Maghrib ;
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
        observed: Map<String, LocalDate> = emptyMap(),
    ): Badge? = special(date, phase, setting, hijriOf, meccaHijriOf, observed)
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
        observed: Map<String, LocalDate>,
    ): Badge? {
        // Le Ramadan suit le jour hégirien (il commence au Maghrib, comme ses nuits).
        val current = hijriOf(if (phase == DayPhase.EVENING) date.plusDays(1) else date) ?: return null
        // « Aucun » : pas de jour spécial, mais « Ramadan · jour N » reste en Ramadan, sans note (décision du 02/12, Q11).
        if (setting == SpecialDaysSetting.NONE) {
            if (current.month != HijriDate.RAMADAN) return null
            return (ramadan(date, phase, current, setting, hijriOf, observed) as? Badge.Ramadan)?.copy(note = null)
        }
        if (current.month == HijriDate.RAMADAN) {
            return ramadan(date, phase, current, setting, hijriOf, observed)
        }

        /** Jours spéciaux dont la date hégirienne est celle de la journée civile [civil]. */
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

        fun dayEventsOn(civil: LocalDate) = eventsOn(civil).filter { it.timing == Timing.DAY }
        fun nightEventsOn(civil: LocalDate) = eventsOn(civil).filter { it.timing == Timing.NIGHT }
        fun ramadanStartsOn(civil: LocalDate): Boolean {
            val h = hijriOf(civil) ?: return false
            return SpecialDay.RAMADAN.shownWith(setting) && SpecialDay.RAMADAN.occursOn(h) &&
                hijriOf(civil.minusDays(1))?.month != HijriDate.RAMADAN
        }

        /** Événements qui commencent le jour civil [civil] (une période en cours n'est annoncée qu'une fois). */
        fun startsOn(civil: LocalDate): List<SpecialDay> {
            val before = eventsOn(civil.minusDays(1)).toSet()
            return eventsOn(civil).filter { it !in before } + listOfNotNull(SpecialDay.RAMADAN.takeIf { ramadanStartsOn(civil) })
        }

        val tomorrow = date.plusDays(1)
        // Le soir du 29 Cha'bane, la question de la veille est posée (« Le Ramadan commence-t-il demain ? ») : la
        // pastille dit « Ramadan demain ? » même si le calcul donne 30 jours à Cha'bane (essai à l'écran du 30/11).
        val today29 = hijriOf(date)
        // Une fois la question de la veille répondue, le début du mois est noté (revue du 02/12) : la pastille suit la
        // réponse (« Ramadan demain » sans « ? », ou rien de « demain » si le mois commence après-demain).
        val ramadanNoted = today29?.let { observed[HijriCalendar.key(it.year, HijriDate.RAMADAN)] } != null
        val eidNoted = today29?.let { observed[HijriCalendar.key(it.year, HijriDate.SHAWWAL)] } != null
        if (phase == DayPhase.EVENING && today29?.month == HijriDate.SHABAN && today29.day == 29 && !ramadanNoted &&
            SpecialDay.RAMADAN.shownWith(setting) && ramadanStartsOn(date.plusDays(2))
        ) {
            return Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = true)
        }

        // Un événement de nuit en cours : du Maghrib de la veille de sa date au Fajr de sa date.
        val nightNow = when (phase) {
            DayPhase.EVENING -> nightEventsOn(tomorrow)
            DayPhase.NIGHT_BEFORE_FAJR -> nightEventsOn(date)
            DayPhase.DAY -> emptyList()
        }.maxByOrNull { it.priority }
        if (nightNow != null) return Badge.Today(nightNow)

        // Événement de jour du jour civil : de minuit à minuit.
        val today = dayEventsOn(date).maxByOrNull { it.priority }
        // Annonce de demain : un événement de jour qui commence demain (« Demain : X »), le Ramadan qui commence
        // demain (pendant la journée), ou un événement de nuit qui commence ce soir (« Ce soir : X »).
        val announce: Badge? = buildList {
            startsOn(tomorrow).filter { it.timing == Timing.DAY && it != SpecialDay.RAMADAN }.forEach {
                // L'Aïd al-Fitr annoncé le 29 Ramadan dépend de l'observation : « Aïd demain ? », comme la question.
                val uncertain = it == SpecialDay.EID_FITR && today29?.month == HijriDate.RAMADAN && today29.day == 29 && !eidNoted
                add(Badge.Tomorrow(it, uncertain))
            }
            if (phase != DayPhase.EVENING) {
                if (ramadanStartsOn(tomorrow)) add(Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = hijriOf(date)?.day == 29 && !ramadanNoted))
                nightEventsOn(tomorrow).forEach { add(Badge.Tonight(it)) }
            }
        }.maxByOrNull { it.priority() }

        // Le soir, l'annonce de demain passe avant l'événement du jour (sa journée est finie) ; dans la journée,
        // l'événement du jour passe d'abord, sauf une période (jours blancs, Tachriq…) qui laisse passer l'annonce
        // d'un jour unique : aucun jour unique n'arrive sans être annoncé.
        if (phase == DayPhase.EVENING) {
            if (announce != null) return announce
            if (today != null) return Badge.Today(today)
        } else {
            if (today != null && !(today.isRange && announce != null && !announce.isRange())) return Badge.Today(today)
            if (announce != null) return announce
        }

        for (k in 2..RAMADAN_REMINDER_DAYS) {
            val starting = startsOn(date.plusDays(k.toLong()))
                .filter { it == SpecialDay.RAMADAN || k <= OTHER_REMINDER_DAYS }
            starting.maxByOrNull { it.priority }?.let { return Badge.Reminder(it, k) }
        }
        return null
    }

    private fun Badge.day(): SpecialDay? = when (this) {
        is Badge.Today -> day
        is Badge.Tomorrow -> day
        is Badge.Tonight -> day
        is Badge.Reminder -> day
        is Badge.Ramadan -> null
    }

    private fun Badge.priority(): Int = day()?.priority ?: 0
    private fun Badge.isRange(): Boolean = day()?.isRange ?: false

    private fun ramadan(
        date: LocalDate,
        phase: DayPhase,
        current: HijriDate,
        setting: SpecialDaysSetting,
        hijriOf: (LocalDate) -> HijriDate?,
        observed: Map<String, LocalDate>,
    ): Badge {
        // Le numéro du jour de jeûne change au Fajr (décision du 01/12, BC26) : du Fajr au Fajr suivant, « jour N »
        // ne s'affiche qu'une journée. De minuit au Fajr, c'est encore le jeûne de la veille.
        val civil = hijriOf(date)
        val fast = if (phase == DayPhase.NIGHT_BEFORE_FAJR) hijriOf(date.minusDays(1)) else civil
        if (fast?.month != HijriDate.RAMADAN) {
            // Avant le premier Fajr : « Ramadan demain » le soir de la veille (« ? » le 29 Cha'bane, comme dans la
            // journée), puis « Ramadan », sans numéro, de minuit au Fajr du premier jour.
            return if (phase == DayPhase.EVENING) {
                Badge.Tomorrow(
                    SpecialDay.RAMADAN,
                    uncertain = civil?.day == 29 && observed[HijriCalendar.key(current.year, HijriDate.RAMADAN)] == null,
                )
            } else {
                Badge.Today(SpecialDay.RAMADAN)
            }
        }
        val dayNumber = fast.day
        val all = setting == SpecialDaysSetting.ALL
        // Début de Chawwal noté par la réponse à la question de l'Aïd (revue du 02/12).
        val eidNoted = observed[HijriCalendar.key(fast.year, HijriDate.SHAWWAL)]

        val note: RamadanNote? = if (phase == DayPhase.DAY) {
            val tonight = current.day + 1
            when {
                current.day == 29 && eidNoted == null -> RamadanNote.EidTomorrow(uncertain = true)
                current.day == 29 && eidNoted == date.plusDays(1) -> RamadanNote.EidTomorrow(uncertain = false)
                current.day >= 30 -> RamadanNote.EidTomorrow(uncertain = false)
                tonight in 21..29 && tonight % 2 == 1 -> RamadanNote.Tonight(tonight, isNight27 = all && tonight == 27)
                all && current.day == 17 -> RamadanNote.Badr
                current.day >= 21 -> RamadanNote.LastTenNights
                else -> null
            }
        } else {
            val night = current.day
            when {
                // Le soir du 29, la question de l'Aïd est posée : « Aïd demain ? » même si le calcul donne 30 jours.
                // Après « Non, après-demain », la nuit du 30 reste une nuit de Ramadan : plus d'« Aïd demain ».
                phase == DayPhase.EVENING && fast.day == 29 && eidNoted == null -> RamadanNote.EidTomorrow(uncertain = true)
                phase == DayPhase.EVENING && fast.day == 29 && eidNoted == date.plusDays(1) -> RamadanNote.EidTomorrow(uncertain = false)
                night in 21..29 && night % 2 == 1 -> RamadanNote.Night(night, isNight27 = all && night == 27)
                // Badr est un événement de jour : « demain » le soir du 16, puis de minuit à minuit le 17.
                all && phase == DayPhase.EVENING && night == 17 -> RamadanNote.BadrTomorrow
                all && civil?.month == HijriDate.RAMADAN && civil.day == 17 -> RamadanNote.Badr
                night >= 21 -> RamadanNote.LastTenNights
                else -> null
            }
        }
        return Badge.Ramadan(dayNumber, note)
    }
}
