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

    /**
     * Vibration de « Boussole calibrée » (demande de Daouda, 20/12) : une courte puis une longue, 0,75 s en tout. Le clic
     * tactile du système passait inaperçu, la montre en plein mouvement. Alternance attente / vibration, en ms.
     */
    val DONE_VIBRATION = longArrayOf(0, 200, 150, 400)

    /** Au-delà, « Calibration difficile » et « Réessayer ». */
    const val HARD_MS = 30_000L

    /** Précision faible pendant ce temps : l'aide revient (à l'ouverture, les capteurs l'annoncent souvent un instant). */
    const val DROP_MS = 2_000L

    /**
     * Inclinaisons différentes à prendre pour remplir le ∞ : 10 sur 14. Mesuré le 16/12 au soir sur la Pixel Watch 3 de
     * Daouda : la précision est passée de faible à bonne à la dixième ; tournée à plat, la montre n'en voit qu'une ou deux.
     */
    const val POSTURES = 10

    /** Les 14 directions que le « haut » peut prendre dans le boîtier : six faces, huit coins. */
    private val DIRECTIONS: List<DoubleArray> = buildList {
        for (axis in 0..2) for (sign in listOf(1.0, -1.0)) add(DoubleArray(3).also { it[axis] = sign })
        val c = 1 / kotlin.math.sqrt(3.0)
        for (x in listOf(c, -c)) for (y in listOf(c, -c)) for (z in listOf(c, -c)) add(doubleArrayOf(x, y, z))
    }

    /** Inclinaison la plus proche, d'après la direction du haut dans les axes du boîtier ; tourner à plat ne la change pas. */
    fun posture(x: Float, y: Float, z: Float): Int =
        DIRECTIONS.indices.maxBy { i -> DIRECTIONS[i].let { (a, b, c) -> a * x + b * y + c * z } }

    /** Part du ∞ remplie après [seen] inclinaisons différentes. */
    fun progress(seen: Int): Float = (seen.toFloat() / POSTURES).coerceIn(0f, 1f)

    /** Au-delà, en microteslas, et la montre en charge : c'est l'aimant du chargeur (4 000 µT mesurés, champ terrestre 65 au plus). */
    private const val CHARGER_FIELD = 100f

    fun onCharger(plugged: Boolean, measured: Float?): Boolean = plugged && measured != null && measured > CHARGER_FIELD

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
