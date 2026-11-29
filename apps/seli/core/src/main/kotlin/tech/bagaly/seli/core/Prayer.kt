package tech.bagaly.seli.core

/**
 * Les six moments de la journée affichés par Seli.
 *
 * [SUNRISE] (Chourouq) marque la fin du Fajr : ce n'est **pas** une prière (cahier, 4.4) ;
 * il est affiché, mais jamais rappelé par défaut.
 */
enum class PrayerKind {
    FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA;

    /** Vrai pour les cinq prières ; faux pour le Chourouq. */
    val isPrayer: Boolean get() = this != SUNRISE
}
