package tech.bagaly.seli.core.special

import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.hijri.HijriDate.Companion.DHUL_HIJJA
import tech.bagaly.seli.core.hijri.HijriDate.Companion.MUHARRAM
import tech.bagaly.seli.core.hijri.HijriDate.Companion.SHABAN
import tech.bagaly.seli.core.hijri.HijriDate.Companion.SHAWWAL

/** Réglage « Jours spéciaux » (cahier 6.3). Par défaut : [MAIN]. */
enum class SpecialDaysSetting { MAIN, ALL, NONE }

/**
 * Niveau d'un jour spécial : affiché avec « principaux », ou seulement avec « tous ».
 * [OPTION] : affiché seulement si l'utilisateur active l'option correspondante (lundi et jeudi).
 */
enum class Level { MAIN, ALL, OPTION }

/** Couleur de la pastille : or pour le Ramadan et les deux Aïd, neutre sinon, gris pour les rappels. */
enum class Tone { GOLD, NEUTRAL, GRAY }

/**
 * Moment d'un jour spécial (décision du 30/11) :
 * - [DAY] : il se vit le jour civil (jeûne, fête) : « Demain : X » du Maghrib de la veille à minuit, puis
 *   « X » à partir de minuit ;
 * - [NIGHT] : il se vit la nuit qui précède sa date hégirienne (du Maghrib au Fajr) : « Ce soir : X » pendant la
 *   journée qui précède, puis « X » à partir du Maghrib.
 */
enum class Timing { DAY, NIGHT }

/**
 * Jours spéciaux du calendrier hégirien (cahier 6.3, glossaire). [key] = clé des chaînes.
 * [priority] départage plusieurs jours le même jour : fêtes d'abord (cahier : Ramadan > fêtes > autres).
 *
 * Le Magal de Touba n'est pas repris (décision du 29/11 : seulement les jours reconnus par tous ou
 * très majoritairement, pas de particularités locales).
 * Les nuits du Ramadan (nuits impaires, nuit du 27, 10 dernières nuits, Badr) ne sont pas ici :
 * elles s'ajoutent à la pastille du Ramadan (voir [RamadanNote]).
 * Le vendredi (Joumou'a) ne donne pas de pastille : il remplace seulement « Dhohr » (cahier 4.4).
 */
enum class SpecialDay(
    val key: String,
    val level: Level,
    val tone: Tone,
    val priority: Int,
    private val matches: (HijriDate) -> Boolean,
    val timing: Timing = Timing.DAY,
) {
    EID_FITR("eid_fitr", Level.MAIN, Tone.GOLD, 100, { it.month == SHAWWAL && it.day == 1 }),
    EID_ADHA("eid_adha", Level.MAIN, Tone.GOLD, 99, { it.month == DHUL_HIJJA && it.day == 10 }),

    /** Début du Ramadan : sert à la veille (« Demain : Ramadan ») et au rappel (« Ramadan dans 12 jours »). */
    RAMADAN("ramadan", Level.MAIN, Tone.GOLD, 98, { it.month == HijriDate.RAMADAN && it.day == 1 }),
    ARAFAT("arafat", Level.MAIN, Tone.NEUTRAL, 90, { it.month == DHUL_HIJJA && it.day == 9 }),

    /** Couleur neutre, aucun vœu (jour de deuil chez les chiites). */
    ASHURA("ashura", Level.MAIN, Tone.NEUTRAL, 85, { it.month == MUHARRAM && it.day == 10 }),
    NEW_YEAR("new_year", Level.MAIN, Tone.NEUTRAL, 80, { it.month == MUHARRAM && it.day == 1 }),
    TASUA("tasua", Level.ALL, Tone.NEUTRAL, 70, { it.month == MUHARRAM && it.day == 9 }),

    /** Jamais en « principaux » (fête majeure pour certains, rejetée par d'autres). */
    MAWLID("mawlid", Level.ALL, Tone.NEUTRAL, 65, { it.month == 3 && it.day == 12 }),

    /** Nuit du 26 au 27 Rajab (date traditionnelle). */
    ISRA_MIRAJ("isra_miraj", Level.ALL, Tone.NEUTRAL, 64, { it.month == 7 && it.day == 27 }, Timing.NIGHT),

    /** Nuit du 14 au 15 Cha'bane. */
    MID_SHABAN("mid_shaban", Level.ALL, Tone.NEUTRAL, 63, { it.month == SHABAN && it.day == 15 }, Timing.NIGHT),
    TASHRIQ("tashriq", Level.ALL, Tone.NEUTRAL, 50, { it.month == DHUL_HIJJA && it.day in 11..13 }),
    SHAWWAL_SIX("shawwal_six", Level.ALL, Tone.NEUTRAL, 40, { it.month == SHAWWAL && it.day in 2..7 }),
    DHUL_HIJJA_TEN("dhul_hijja_ten", Level.ALL, Tone.NEUTRAL, 30, { it.month == DHUL_HIJJA && it.day in 1..9 }),

    /** 13, 14 et 15 de chaque mois, sauf le 13 Dhou al-hijja (Tachriq). */
    WHITE_DAYS("white_days", Level.ALL, Tone.NEUTRAL, 10, {
        it.day in 13..15 && !(it.month == DHUL_HIJJA && it.day == 13)
    }),

    /**
     * Jeûne du lundi et du jeudi : sunna recommandée (Tirmidhi 745 et 747, Abou Dawoud 2436). Option
     * désactivée par défaut ; dépend du jour de la semaine, pas de la date hégirienne (voir BadgeRule).
     */
    MONDAY_FAST("monday_fast", Level.OPTION, Tone.NEUTRAL, 1, { false }),
    THURSDAY_FAST("thursday_fast", Level.OPTION, Tone.NEUTRAL, 1, { false });

    /** Période de plusieurs jours : elle cède la place à la veille d'un jour spécial unique. */
    val isRange: Boolean get() = this in setOf(TASHRIQ, SHAWWAL_SIX, DHUL_HIJJA_TEN, WHITE_DAYS)

    fun occursOn(date: HijriDate): Boolean = matches(date)

    fun shownWith(setting: SpecialDaysSetting): Boolean = when (setting) {
        SpecialDaysSetting.NONE -> false
        SpecialDaysSetting.MAIN -> level == Level.MAIN
        SpecialDaysSetting.ALL -> level != Level.OPTION
    }
}
