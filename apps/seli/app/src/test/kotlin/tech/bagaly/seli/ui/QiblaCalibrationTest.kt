package tech.bagaly.seli.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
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
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.qibla.QiblaScreen
import tech.bagaly.seli.ui.qibla.calibrationWanted
import tech.bagaly.seli.ui.qibla.isLowAccuracy
import tech.bagaly.seli.ui.theme.SeliTheme
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** « Calibrer la boussole » (décision du 12/12) : à chaque ouverture de la Qibla, comme Mawaqit,
 * puis quand la boussole devient imprécise. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w227dp-h3000dp")
class QiblaCalibrationTest {

    @get:Rule
    val compose = createComposeRule()

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)
    private lateinit var sensors: ShadowSensorManager

    @Before
    fun boussole() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
        sensors = shadowOf(manager)
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD))
    }

    @Test
    fun `regle - a chaque ouverture, puis boussole imprecise`() {
        assertTrue(calibrationWanted(dismissed = false, lowAccuracy = false, lowAcknowledged = false))
        assertFalse(calibrationWanted(dismissed = true, lowAccuracy = false, lowAcknowledged = false))
        assertTrue(calibrationWanted(dismissed = true, lowAccuracy = true, lowAcknowledged = false))
        // « C'est fait » touché pendant l'imprécision : pas de retour avant une nouvelle imprécision.
        assertFalse(calibrationWanted(dismissed = true, lowAccuracy = true, lowAcknowledged = true))
    }

    @Test
    fun `precision - peu fiable et basse demandent une calibration`() {
        assertTrue(isLowAccuracy(SensorManager.SENSOR_STATUS_UNRELIABLE))
        assertTrue(isLowAccuracy(SensorManager.SENSOR_STATUS_ACCURACY_LOW))
        assertFalse(isLowAccuracy(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM))
        assertFalse(isLowAccuracy(SensorManager.SENSOR_STATUS_ACCURACY_HIGH))
        assertFalse(isLowAccuracy(SensorManager.SENSOR_STATUS_NO_CONTACT))
        assertFalse(isLowAccuracy(null))
    }

    @Test
    fun `ouverture - calibration, puis la boussole apres C'est fait`() {
        compose.setContent { SeliTheme { QiblaScreen(settings) } }
        compose.onNodeWithText("Calibrer la boussole").assertExists()
        compose.onNodeWithText("Dessinez un 8 dans l'air avec le poignet, deux ou trois fois.").assertExists()
        compose.onNodeWithText("La boussole de la montre est imprécise.").assertDoesNotExist()
        compose.onNodeWithText("C'est fait").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Calibrer la boussole").assertDoesNotExist()
        compose.onNodeWithText("La Mecque à", substring = true).assertExists()
    }

    @Test
    fun `sans boussole - l'angle seul, sans calibration`() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
        sensors.removeSensor(manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR))
        sensors.removeSensor(manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD))
        compose.setContent { SeliTheme { QiblaScreen(settings) } }
        compose.onNodeWithText("Calibrer la boussole").assertDoesNotExist()
        compose.onNodeWithText("Pas de boussole sur cette montre", substring = true).performScrollTo().assertExists()
    }

    @Test
    fun `boussole imprecise apres C'est fait - retour apres 2 s, ferme seul quand elle redevient precise`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { SeliTheme { QiblaScreen(settings) } }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("C'est fait").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Calibrer la boussole").assertDoesNotExist()
        magnetometre(SensorManager.SENSOR_STATUS_UNRELIABLE)
        avance(1_000)
        compose.onNodeWithText("Calibrer la boussole").assertDoesNotExist()
        avance(1_500)
        compose.onNodeWithText("Calibrer la boussole").assertExists()
        compose.onNodeWithText("La boussole de la montre est imprécise.").assertExists()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        avance(500)
        compose.onNodeWithText("Calibrer la boussole").assertDoesNotExist()
        compose.onNodeWithText("La Mecque à", substring = true).assertExists()
    }

    @Test
    fun `C'est fait pendant l'imprecision - la boussole reste affichee`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { SeliTheme { QiblaScreen(settings) } }
        compose.mainClock.advanceTimeByFrame()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        avance(1_000)
        avance(1_500)
        compose.onNodeWithText("La boussole de la montre est imprécise.").assertExists()
        compose.onNodeWithText("C'est fait").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Calibrer la boussole").assertDoesNotExist()
        compose.onNodeWithText("La Mecque à", substring = true).assertExists()
    }

    /** Avance l'horloge, puis laisse les effets lancés entre-temps démarrer (sinon leur attente n'avance pas). */
    private fun avance(ms: Long) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    /** Une mesure du magnétomètre avec la précision donnée. */
    private fun magnetometre(accuracy: Int) {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
        val event = SensorEventBuilder.newBuilder(manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD), floatArrayOf(20f, 0f, -40f))
            .setAccuracy(accuracy)
            .build()
        compose.runOnIdle { sensors.sendSensorEventToListeners(event) }
    }
}
