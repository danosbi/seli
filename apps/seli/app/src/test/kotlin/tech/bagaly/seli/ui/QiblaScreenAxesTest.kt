package tech.bagaly.seli.ui

import android.hardware.SensorManager
import android.view.Surface
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import tech.bagaly.seli.ui.qibla.screenAxes
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.assertEquals

/** Boussole de la Qibla, écran retourné (montre à l'autre poignet) : le cap est celui du haut de l'écran. */
@RunWith(RobolectricTestRunner::class)
class QiblaScreenAxesTest {

    /** Montre à plat, haut du boîtier tourné vers [heading] : le cap lu à l'écran, dans la rotation donnée. */
    private fun screenHeading(heading: Double, rotation: Int): Int {
        val a = Math.toRadians(heading)
        val device = floatArrayOf(
            cos(a).toFloat(), sin(a).toFloat(), 0f,
            -sin(a).toFloat(), cos(a).toFloat(), 0f,
            0f, 0f, 1f,
        )
        val (x, y) = screenAxes(rotation)
        val screen = FloatArray(9)
        SensorManager.remapCoordinateSystem(device, x, y, screen)
        val out = SensorManager.getOrientation(screen, FloatArray(3))
        return (Math.toDegrees(out[0].toDouble()).roundToInt() + 360) % 360
    }

    @Test
    fun `écran à l'endroit, cap inchangé`() {
        assertEquals(30, screenHeading(30.0, Surface.ROTATION_0))
    }

    @Test
    fun `écran retourné, cap à l'opposé du boîtier`() {
        assertEquals(210, screenHeading(30.0, Surface.ROTATION_180))
    }

    @Test
    fun `quarts de tour`() {
        // Rotation 90 : le haut de l'écran est le côté droit du boîtier (doc de remapCoordinateSystem) ; 270 : le gauche.
        assertEquals(120, screenHeading(30.0, Surface.ROTATION_90))
        assertEquals(300, screenHeading(30.0, Surface.ROTATION_270))
    }
}
