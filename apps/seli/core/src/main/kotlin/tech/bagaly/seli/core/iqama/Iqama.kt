package tech.bagaly.seli.core.iqama

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.DayOfWeek

/**
 * Iqama : début de la prière en commun, quelques minutes après l'adhan (décision du 17/12/2026). Un délai facultatif
 * par prière, réglé par l'utilisateur d'après sa mosquée ; aucun par défaut, Seli n'en propose jamais de lui-même.
 */
object Iqama {
    /** Délai en minutes ; 0 : pas d'iqama affichée. */
    val RANGE = 0..60

    /** Les prières qui peuvent avoir un délai : le Chourouq n'est pas une prière. */
    val KINDS: List<PrayerKind> = PrayerKind.entries.filter { it.isPrayer }

    /**
     * Heure de l'iqama de [kind] ce jour-là ; null si aucun délai n'est réglé, pour la Joumou'a (sermon puis prière :
     * le délai du Dhohr n'y a pas de sens) et si elle tomberait après le début de la prière suivante.
     */
    fun of(day: PrayerDay, kind: PrayerKind, settings: SeliSettings): PrayerTime? {
        val minutes = settings.iqamaMinutes(kind)
        if (minutes == 0) return null
        if (kind == PrayerKind.DHUHR && day.date.dayOfWeek == DayOfWeek.FRIDAY) return null
        val time = day[kind]
        val at = time.instant.plusSeconds(minutes * 60L)
        val next = PrayerKind.entries.getOrNull(kind.ordinal + 1)
        if (next != null && at >= day[next].instant) return null
        return PrayerTime(at, time.approximate)
    }
}
