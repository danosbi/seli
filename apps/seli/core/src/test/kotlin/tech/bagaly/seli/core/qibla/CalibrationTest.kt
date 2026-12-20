package tech.bagaly.seli.core.qibla

import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Règles de la calibration communes à la montre et au téléphone (demande du 16/12). */
class CalibrationTest {

    @Test
    fun `precision annoncee par le capteur - trois niveaux, ou rien`() {
        assertEquals(CompassLevel.GOOD, CompassLevel.of(3))
        assertEquals(CompassLevel.MEDIUM, CompassLevel.of(2))
        assertEquals(CompassLevel.LOW, CompassLevel.of(1))
        assertEquals(CompassLevel.LOW, CompassLevel.of(0), "peu fiable")
        assertNull(CompassLevel.of(-1), "pas de contact")
        assertNull(CompassLevel.of(null))
        assertEquals(listOf(1, 2, 3), CompassLevel.entries.map { it.steps })
    }

    @Test
    fun `l'aide revient seulement sur une nouvelle imprecision`() {
        assertTrue(Calibration.reopen(low = true, dismissed = true, acknowledged = false))
        assertFalse(Calibration.reopen(low = false, dismissed = true, acknowledged = false))
        assertFalse(Calibration.reopen(low = true, dismissed = true, acknowledged = true))
        assertFalse(Calibration.reopen(low = true, dismissed = false, acknowledged = false))
    }

    @Test
    fun `retour dans l'appli - calibration refaite apres une minute, ou apres un redemarrage`() {
        assertFalse(Calibration.again(5_000))
        assertFalse(Calibration.again(59_999))
        assertTrue(Calibration.again(60_000))
        assertTrue(Calibration.again(5_880_000))
        assertTrue(Calibration.again(-1))
    }

    @Test
    fun `inclinaisons - a plat une seule, dans tous les sens quatorze, le 8 rempli a dix`() {
        val flat = (0 until 360 step 5).map { a ->
            // À plat, à 15 degrés près : le haut reste vers l'écran.
            val r = Math.toRadians(a.toDouble())
            Calibration.posture((0.26 * kotlin.math.cos(r)).toFloat(), (0.26 * kotlin.math.sin(r)).toFloat(), 0.97f)
        }.toSet()
        assertEquals(1, flat.size)
        val all = buildSet { for (x in -1..1) for (y in -1..1) for (z in -1..1) if (x != 0 || y != 0 || z != 0) add(Calibration.posture(x.toFloat(), y.toFloat(), z.toFloat())) }
        assertEquals(14, all.size)
        assertEquals(0.1f, Calibration.progress(1))
        assertEquals(1f, Calibration.progress(10))
        assertEquals(1f, Calibration.progress(14))
    }

    @Test
    fun `etapes - le geste, puis l'attente du recalage, ou bougez si l'on s'arrete`() {
        assertEquals(CalibrationStep.GESTURE, Calibration.step(9, still = false))
        assertEquals(CalibrationStep.GESTURE, Calibration.step(9, still = true))
        assertEquals(CalibrationStep.WORKING, Calibration.step(10, still = false))
        assertEquals(CalibrationStep.MOVE, Calibration.step(10, still = true))
    }

    @Test
    fun `mouvement - a partir de 12 degres d'inclinaison, pas le tremblement de la main`() {
        fun up(degrees: Double) = Math.toRadians(degrees).let { floatArrayOf(kotlin.math.sin(it).toFloat(), 0f, kotlin.math.cos(it).toFloat()) }
        assertTrue(Calibration.moved(null, up(0.0)))
        assertFalse(Calibration.moved(up(0.0), up(8.0)))
        assertTrue(Calibration.moved(up(0.0), up(14.0)))
        assertTrue(Calibration.moved(up(0.0), up(180.0)))
    }

    @Test
    fun `chargeur - en charge et champ tres fort seulement`() {
        assertTrue(Calibration.onCharger(plugged = true, measured = 4_000f))
        assertFalse(Calibration.onCharger(plugged = true, measured = 48f))
        assertFalse(Calibration.onCharger(plugged = false, measured = 180f))
        assertFalse(Calibration.onCharger(plugged = true, measured = null))
    }

    @Test
    fun `le geste - un 8 couche, plus large que haut, ferme et croise au centre`() {
        val points = (0..100).map { Calibration.infinity(it / 100f) }
        assertEquals(1f, points.maxOf { abs(it.first) }, 0.01f)
        assertEquals(0.5f, points.maxOf { abs(it.second) }, 0.01f)
        listOf(0f, 0.5f, 1f).forEach { t ->
            val (x, y) = Calibration.infinity(t)
            assertEquals(0f, x, 0.001f)
            assertEquals(0f, y, 0.001f)
        }
    }

    @Test
    fun `champ perturbe - hors de 25 a 65 microteslas, sans fausse alerte la ou le champ terrestre en est proche`() {
        // Nord du Canada, 57 µT attendus : 66 µT (16 % d'écart) sort des valeurs terrestres.
        assertTrue(Qibla.isDisturbed(66f, 57f, wasDisturbed = false))
        assertFalse(Qibla.isDisturbed(64f, 57f, wasDisturbed = false))
        // Sud du Brésil : 23 µT attendus et mesurés, rien d'anormal.
        assertFalse(Qibla.isDisturbed(23f, 23f, wasDisturbed = false))
        // Bamako, 33 µT.
        assertFalse(Qibla.isDisturbed(33f, 33.5f, wasDisturbed = false))
        assertTrue(Qibla.isDisturbed(24f, 33.5f, wasDisturbed = false))
    }
}
