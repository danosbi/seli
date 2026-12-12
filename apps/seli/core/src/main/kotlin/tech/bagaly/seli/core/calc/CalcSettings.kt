package tech.bagaly.seli.core.calc

import tech.bagaly.seli.core.PrayerKind

/** École de l'Asr (cahier 4.4). STANDARD = malékite, chafiite, hanbalite. */
enum class AsrSchool { STANDARD, HANAFI }

/** Règle des hautes latitudes (cahier 4.4). Par défaut : [AUTO]. */
enum class HighLatitudeMode { AUTO, MIDDLE_OF_NIGHT, SEVENTH_OF_NIGHT, TWILIGHT_ANGLE }

/** Paramètres de calcul des horaires. Les valeurs hors bornes sont ramenées dans les bornes. */
data class CalcSettings(
    val method: Method = Method.MWL,
    val asr: AsrSchool = AsrSchool.STANDARD,
    val highLatitude: HighLatitudeMode = HighLatitudeMode.AUTO,
    /** Ajustements en minutes, de −30 à +30, prière par prière (Chourouq compris). */
    val adjustments: Map<PrayerKind, Int> = emptyMap(),
    val customFajrAngle: Double = 18.0,
    val customIshaAngle: Double = 17.0,
    /**
     * Fajr à intervalle fixe avant le Chourouq, en minutes (« Caler sur ma mosquée », 12/12) ; null : celui de la
     * méthode. Beaucoup de mosquées d'Europe mettent le Fajr 1 h 30 avant le lever du soleil.
     */
    val fajrBeforeSunrise: Int? = null,
    /** Icha à intervalle fixe après le Maghrib, en minutes (ex. 90) ; null : celui de la méthode. */
    val ishaAfterMaghrib: Int? = null,
) {
    fun adjustment(kind: PrayerKind): Int =
        (adjustments[kind] ?: 0).coerceIn(MIN_ADJUSTMENT, MAX_ADJUSTMENT)

    companion object {
        const val MIN_ADJUSTMENT = -30
        const val MAX_ADJUSTMENT = 30
        val CUSTOM_ANGLE_RANGE = 10.0..22.0
        /** Bornes des intervalles fixes du Fajr et de l'Icha, en minutes. */
        val INTERVAL_RANGE = 30..180
    }
}
