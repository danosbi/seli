package tech.bagaly.seli.phone

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Vibrator
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.qibla.Calibration
import tech.bagaly.seli.phone.ui.QiblaScreen
import tech.bagaly.seli.phone.ui.theme.PhoneTheme
import java.time.ZoneId

/** « Calibrer la boussole » sur le téléphone (16/12) : les mêmes étapes que sur la montre (QiblaCalibrationTest). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w400dp-h1600dp")
class PhoneQiblaTest {

    @get:Rule
    val compose = createComposeRule()

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val consigne = "Dessinez un grand ∞ avec le téléphone en le penchant dans tous les sens, pas seulement à plat."
    private val manager get() = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
    private lateinit var sensors: ShadowSensorManager

    @Before
    fun boussole() {
        sensors = shadowOf(manager)
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD))
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun calibrating() = shown("Continuer quand même") || shown("Boussole calibrée")

    private fun open() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PhoneTheme { QiblaScreen(paris) } }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun advance(ms: Long) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun accuracy(value: Int) {
        val event = SensorEventBuilder.newBuilder(manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD), floatArrayOf(20f, 0f, -40f)).setAccuracy(value).build()
        compose.runOnIdle { sensors.sendSensorEventToListeners(event) }
    }

    @Test
    fun `la consigne du telephone reste, passage tout seul quand la precision est bonne`() {
        open()
        repeat(15) { advance(1_000) }
        assertTrue(shown(consigne))
        accuracy(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
        advance(100)
        assertTrue(shown("Précision\u00a0: moyenne"))
        assertTrue(shown("Précision moyenne\u00a0: la direction peut être imprécise"))
        val vibrator = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Vibrator::class.java))
        assertNull(vibrator.pattern)
        accuracy(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        advance(100)
        advance(1_000)
        assertTrue(shown("Boussole calibrée"))
        // Vibration nette, la même que sur la montre (20/12).
        assertArrayEquals(Calibration.DONE_VIBRATION, vibrator.pattern)
        advance(1_600)
        assertFalse(calibrating())
        // La précision reste affichée sur la boussole.
        assertTrue(shown("Précision\u00a0: bonne"))
    }

    @Test
    fun `trente secondes - calibration difficile, Reessayer et Continuer quand meme`() {
        open()
        accuracy(SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        advance(29_000)
        assertFalse(shown("Calibration difficile"))
        advance(1_500)
        assertTrue(shown("Calibration difficile\u00a0: éloignez-vous des objets métalliques."))
        compose.onNodeWithText("Réessayer").performScrollTo().performClick()
        advance(1_000)
        assertFalse(shown("Calibration difficile"))
        compose.onNodeWithText("Continuer quand même").performScrollTo().performClick()
        advance(5_000)
        assertFalse(calibrating())
        assertTrue(shown("Précision faible\u00a0: la direction peut être fausse"))
        assertFalse(shown("Face à la Qibla"))
    }

    @Test
    fun `la precision retombe a faible - l'aide revient`() {
        open()
        compose.onNodeWithText("Continuer quand même").performScrollTo().performClick()
        advance(500)
        accuracy(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
        advance(3_000)
        assertFalse(calibrating())
        assertTrue(shown("Précision moyenne\u00a0: faites un ∞"))
        accuracy(SensorManager.SENSOR_STATUS_UNRELIABLE)
        advance(100)
        advance(2_500)
        assertTrue(calibrating())
        assertTrue(shown(consigne))
    }
}
