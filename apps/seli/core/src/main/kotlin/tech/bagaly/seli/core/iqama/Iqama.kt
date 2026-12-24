package tech.bagaly.seli.core.iqama

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.DayOfWeek
import java.time.Instant

/**
 * Iqama : début de la prière en commun, quelques minutes après l'adhan (décision du 17/12/2026). Deux sources : l'heure
 * écrite sur le calendrier de la mosquée importé (24/12), sinon un délai facultatif par prière, réglé par l'utilisateur.
 * Aucune par défaut : Seli n'en propose jamais de lui-même.
 */
object Iqama {
    /** Délai en minutes ; 0 : pas d'iqama affichée. */
    val RANGE = 0..60

    /** Les prières qui peuvent avoir un délai : le Chourouq n'est pas une prière. */
    val KINDS: List<PrayerKind> = PrayerKind.entries.filter { it.isPrayer }

    /**
     * Heure de l'iqama de [kind] ce jour-là ; null si elle n'est pas connue, pour la Joumou'a (sermon puis prière :
     * l'iqama du Dhohr n'y a pas de sens) et si elle tomberait après le début de la prière suivante.
     */
    fun of(day: PrayerDay, kind: PrayerKind, settings: SeliSettings): PrayerTime? {
        if (kind == PrayerKind.DHUHR && day.date.dayOfWeek == DayOfWeek.FRIDAY) return null
        val adhan = day[kind]
        val at = writtenOnPoster(day, kind, settings) ?: afterDelay(adhan, settings.iqamaMinutes(kind)) ?: return null
        val next = PrayerKind.entries.getOrNull(kind.ordinal + 1)
        if (next != null && at >= day[next].instant) return null
        return PrayerTime(at, adhan.approximate)
    }

    /** L'iqama du calendrier importé ; ignorée si elle ne suit pas l'adhan (adhan corrigé à la main depuis). */
    private fun writtenOnPoster(day: PrayerDay, kind: PrayerKind, settings: SeliSettings): Instant? {
        val place = settings.place ?: return null
        return settings.timetable?.iqama(day.date, kind, place)?.takeIf { it > day[kind].instant }
    }

    private fun afterDelay(adhan: PrayerTime, minutes: Int): Instant? =
        if (minutes == 0) null else adhan.instant.plusSeconds(minutes * 60L)
}
