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
