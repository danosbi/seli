package tech.bagaly.seli.core.settings

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.special.SpecialDaysSetting

/** Mode de lieu (cahier 5). */
enum class LocationMode { AUTOMATIC, CITY }

/** « Mode Ramadan : Automatique / Désactivé » (cahier 6.2). */
enum class RamadanMode { AUTO, OFF }

/**
 * Tous les réglages de l'appli, sans dépendance Android. L'appli les enregistre dans DataStore.
 * Les valeurs hors bornes sont ramenées dans les bornes à la lecture.
 */
data class SeliSettings(
    val onboardingDone: Boolean = false,
    val locationMode: LocationMode = LocationMode.CITY,
    val place: Place? = null,
    /** Vrai une fois que l'utilisateur a choisi (ou confirmé) sa méthode. */
    val methodConfirmed: Boolean = false,
    val calc: CalcSettings = CalcSettings(),
    /**
     * Décalage hégirien de l'utilisateur (−2 à +2). Pas de choix de « source » du calendrier (décision
     * du 29/11) : date calculée Umm al-Qura, corrigée par l'observation locale (ce décalage et la
     * question de la veille du Ramadan et de l'Aïd).
     */
    val hijriOffset: Int = 0,
    val arafatFollowsMecca: Boolean = false,
    val ramadanMode: RamadanMode = RamadanMode.AUTO,
    val imsakMinutes: Int = DEFAULT_IMSAK_MINUTES,
    val specialDays: SpecialDaysSetting = SpecialDaysSetting.MAIN,
    /** Option « Jeûne du lundi et du jeudi » (sunna), désactivée par défaut. */
    val mondayThursdayFast: Boolean = false,
    val remindersEnabled: Boolean = true,
    val reminderKinds: Set<PrayerKind> = DEFAULT_REMINDERS,
) {
    val safeHijriOffset: Int get() = hijriOffset.coerceIn(HijriCalendar.OFFSET_RANGE)
    val safeImsakMinutes: Int get() = imsakMinutes.coerceIn(IMSAK_RANGE)

    companion object {
        const val DEFAULT_IMSAK_MINUTES = 10
        val IMSAK_RANGE = 0..20

        /** Les cinq prières ; jamais le Chourouq par défaut (cahier 11). */
        val DEFAULT_REMINDERS: Set<PrayerKind> = PrayerKind.entries.filter { it.isPrayer }.toSet()
    }
}
