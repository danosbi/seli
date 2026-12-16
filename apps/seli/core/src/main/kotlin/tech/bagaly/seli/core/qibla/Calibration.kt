package tech.bagaly.seli.core.qibla

import kotlin.math.cos
import kotlin.math.sin

/**
 * Précision de la boussole, la même échelle sur la montre et sur le téléphone (demande du 16/12) : faible (rouge),
 * moyenne (orange), bonne (vert). [steps] : parts remplies de l'anneau, sur trois.
 */
enum class CompassLevel(val steps: Int) {
    LOW(1), MEDIUM(2), GOOD(3);

    companion object {
        /** D'après `SensorManager.SENSOR_STATUS_*` : 3 haute, 2 moyenne, 1 basse, 0 peu fiable ; null sans annonce. */
        fun of(status: Int?): CompassLevel? = when (status) {
            3 -> GOOD
            2 -> MEDIUM
            0, 1 -> LOW
            else -> null
        }
    }
}

/** Règles de « Calibrer la boussole », communes à la montre et au téléphone (demande du 16/12). */
object Calibration {

    /** Précision bonne sans interruption pendant ce temps : la boussole est calibrée. */
    const val STABLE_MS = 1_000L

    /** « Boussole calibrée » reste le temps de le lire, puis la Qibla s'ouvre toute seule. */
    const val DONE_MS = 1_500L

    /** Au-delà, « Calibration difficile » et « Réessayer ». */
    const val HARD_MS = 30_000L

    /** Précision faible pendant ce temps : l'aide revient (à l'ouverture, les capteurs l'annoncent souvent un instant). */
    const val DROP_MS = 2_000L

    /** Appli quittée sur la boussole au moins ce temps : au retour, la calibration est refaite. */
    const val AWAY_MS = 60_000L

    /** Faut-il recalibrer après [awayMs] hors de l'écran ? Négatif : la montre a redémarré entre-temps. */
    fun again(awayMs: Long): Boolean = awayMs !in 0 until AWAY_MS

    /**
     * L'aide revient quand la précision retombe à « faible » après coup, sauf si « Continuer quand même » a été touché
     * pendant cette même imprécision.
     */
    fun reopen(low: Boolean, dismissed: Boolean, acknowledged: Boolean): Boolean = low && dismissed && !acknowledged

    /**
     * Le geste, un ∞ couché (plus facile à faire qu'un 8 debout) : position du point qui le dessine, [turn] de 0 à 1 pour
     * un tour complet. x de −1 à 1, y de −0,5 à 0,5.
     */
    fun infinity(turn: Float): Pair<Float, Float> {
        val a = turn * 2 * Math.PI
        return sin(a).toFloat() to (sin(a) * cos(a)).toFloat()
    }
}
