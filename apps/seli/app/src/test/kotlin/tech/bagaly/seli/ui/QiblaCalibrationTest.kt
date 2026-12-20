package tech.bagaly.seli.ui

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.VibrationAttributes
import android.os.VibratorManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.wear.compose.material3.AppScaffold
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
import org.robolectric.shadows.ShadowSystemClock
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.qibla.Calibration
import tech.bagaly.seli.core.qibla.Qibla
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.qibla.QiblaScreen
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.diag.CompassJournal
import java.io.File
import java.time.Duration
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * « Calibrer la boussole » à chaque ouverture de la Qibla (décision du 12/12, refaite le 16/12) : consigne qui reste,
 * précision en direct, passage tout seul à « bonne », « Continuer quand même », 30 s, retour si la précision retombe.
 */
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
    fun `perturbation - au-dela de 25 % d'ecart, retour sous 15 %`() {
        val paris = 47.5f
        assertFalse(Qibla.isDisturbed(null, paris, wasDisturbed = false))
        assertFalse(Qibla.isDisturbed(55f, paris, wasDisturbed = false)) // 16 %
        assertTrue(Qibla.isDisturbed(62f, paris, wasDisturbed = false)) // 31 %
        assertTrue(Qibla.isDisturbed(32f, paris, wasDisturbed = false)) // −33 %
        assertTrue(Qibla.isDisturbed(56f, paris, wasDisturbed = true)) // 18 % : toujours signalé
        assertFalse(Qibla.isDisturbed(53f, paris, wasDisturbed = true)) // 12 % : fini
    }

    private val consigne = "Dessinez un grand ∞ en penchant la montre dans tous les sens, pas seulement à plat. C'est plus facile en la tenant dans la main."

    private fun enCalibration() = compose.onAllNodesWithText("Continuer quand même").fetchSemanticsNodes().isNotEmpty() ||
        compose.onAllNodesWithText("Boussole calibrée").fetchSemanticsNodes().isNotEmpty()

    private fun ouvrir() {
        compose.mainClock.autoAdvance = false
        compose.setContent { SeliTheme { AppScaffold { QiblaScreen(settings) } } }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun continuer() {
        compose.onNodeWithText("Continuer quand même").performScrollTo().performClick()
        avance(500)
    }

    @Test
    fun `ouverture - la consigne reste tant que rien n'est calibre, Continuer quand meme ouvre la boussole`() {
        ouvrir()
        repeat(20) { avance(1_000) }
        compose.onNodeWithText(consigne).assertExists()
        compose.onNodeWithText("Mesure de la précision…").assertExists()
        continuer()
        assertFalse(enCalibration())
        compose.onNodeWithText("La Mecque à", substring = true).assertExists()
    }

    @Test
    fun `appli quittee sur la boussole - calibration refaite au retour apres une minute, pas avant`() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { SeliTheme { AppScaffold { QiblaScreen(settings) } } }
        }
        compose.mainClock.advanceTimeByFrame()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        avance(100)
        avance(1_000)
        avance(1_600)
        assertFalse(enCalibration())
        fun absence(secondes: Long) {
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED }
            ShadowSystemClock.advanceBy(Duration.ofSeconds(secondes))
            compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            avance(100)
        }
        absence(20)
        assertFalse(enCalibration())
        absence(6_000)
        assertTrue(enCalibration())
        // L'ancienne précision ne compte plus : on attend une nouvelle mesure.
        compose.onNodeWithText("Mesure de la précision…").assertExists()
        avance(5_000)
        assertTrue(enCalibration())
    }

    @Test
    fun `montre sur son chargeur - retirez-la, puis la consigne normale des qu'elle l'a quitte`() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        fun charge(branchee: Int) = compose.runOnIdle {
            app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PLUGGED, branchee))
        }
        val chargeur = "Retirez la montre de son chargeur\u00a0: son aimant fausse la boussole."
        charge(BatteryManager.BATTERY_PLUGGED_AC)
        ouvrir()
        // En charge sans aimant (champ normal) : rien de particulier.
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        avance(100)
        compose.onNodeWithText(consigne).assertExists()
        repeat(20) { magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_LOW, floatArrayOf(-3900f, -290f, -650f)) }
        avance(100)
        compose.onNodeWithText(chargeur).assertExists()
        compose.onNodeWithText(consigne).assertDoesNotExist()
        avance(31_000)
        compose.onNodeWithText("Calibration difficile", substring = true).assertDoesNotExist()
        charge(0)
        avance(100)
        compose.onNodeWithText(chargeur).assertDoesNotExist()
        compose.onNodeWithText(consigne).assertExists()
    }

    @Test
    fun `sans boussole - l'angle seul, sans calibration`() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
        sensors.removeSensor(manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR))
        sensors.removeSensor(manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD))
        compose.setContent { SeliTheme { AppScaffold { QiblaScreen(settings) } } }
        assertFalse(enCalibration())
        compose.onNodeWithText("Calibrer la boussole").assertDoesNotExist()
        compose.onNodeWithText("Pas de boussole sur cette montre", substring = true).performScrollTo().assertExists()
    }

    @Test
    fun `precision en direct, puis bonne pendant une seconde - Boussole calibree et la boussole toute seule`() {
        ouvrir()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        avance(100)
        compose.onNodeWithText("Précision\u00a0: faible").assertExists()
        compose.onNodeWithText("Précision faible\u00a0: la direction peut être fausse").assertExists()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
        avance(100)
        compose.onNodeWithText("Précision\u00a0: moyenne").assertExists()
        compose.onNodeWithText("Précision moyenne\u00a0: la direction peut être imprécise").assertExists()
        // Bonne un instant seulement : pas encore calibrée.
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        avance(600)
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
        avance(1_000)
        compose.onNodeWithText("Boussole calibrée").assertDoesNotExist()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        avance(100)
        avance(1_000)
        compose.onNodeWithText("Boussole calibrée").assertExists()
        avance(1_600)
        assertFalse(enCalibration())
        compose.onNodeWithText("La Mecque à", substring = true).assertExists()
        compose.onNodeWithContentDescription("Précision\u00a0: bonne").assertExists()
    }

    @Test
    fun `trente secondes sans y arriver - calibration difficile, Reessayer repart pour trente secondes`() {
        ouvrir()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        avance(29_000)
        compose.onNodeWithText("Calibration difficile", substring = true).assertDoesNotExist()
        avance(1_500)
        compose.onNodeWithText("Calibration difficile\u00a0: éloignez-vous des objets métalliques.").assertExists()
        compose.onNodeWithText("Continuer quand même").assertExists()
        compose.onNodeWithText("Réessayer").performScrollTo().performClick()
        avance(1_000)
        compose.onNodeWithText("Calibration difficile", substring = true).assertDoesNotExist()
        avance(30_000)
        compose.onNodeWithText("Calibration difficile", substring = true).assertExists()
    }

    @Test
    fun `la precision retombe a faible - l'aide revient apres 2 s, moyenne dite sur la boussole`() {
        ouvrir()
        continuer()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
        avance(3_000)
        assertFalse(enCalibration())
        compose.onNodeWithContentDescription("Précision moyenne\u00a0: faites un ∞").assertExists()
        magnetometre(SensorManager.SENSOR_STATUS_UNRELIABLE)
        avance(1_000)
        assertFalse(enCalibration())
        avance(1_500)
        assertTrue(enCalibration())
        compose.onNodeWithText(consigne).assertExists()
    }

    @Test
    fun `Continuer quand meme avec une precision faible - la boussole reste, l'avertissement aussi`() {
        ouvrir()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        avance(3_000)
        continuer()
        avance(5_000)
        assertFalse(enCalibration())
        compose.onNodeWithContentDescription("Précision faible\u00a0: la direction peut être fausse").assertExists()
        compose.onNodeWithText("Face à la Qibla").assertDoesNotExist()
        // Refaire la calibration quand on veut.
        compose.onNodeWithText("Calibrer la boussole").performScrollTo().performClick()
        avance(500)
        assertTrue(enCalibration())
    }

    @Test
    fun `champ perturbe - avertissement apres 1,5 s, retire quand le champ redevient normal`() {
        ouvrir()
        continuer()
        // Paris : champ terrestre d'environ 47 µT ; 108 µT, c'est un radiateur ou une table en métal.
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH, floatArrayOf(90f, 0f, -60f))
        avance(1_000)
        compose.onNodeWithText("Champ magnétique perturbé", substring = true).assertDoesNotExist()
        avance(1_000)
        compose.onNodeWithText("Champ magnétique perturbé", substring = true).assertExists()
        // Direction pas sûre : pas de « Face à la Qibla », même si la flèche pointe vers le haut.
        compose.onNodeWithText("Face à la Qibla").assertDoesNotExist()
        // Lissage : quelques mesures normales ramènent la force sous 15 % d'écart.
        repeat(30) { magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
        avance(1_000)
        avance(1_000)
        compose.onNodeWithText("Champ magnétique perturbé", substring = true).assertDoesNotExist()
    }

    @Test
    fun `boussole calibree - une vibration nette, pas avant une seconde de bonne precision`() {
        val vibrator = shadowOf(
            ApplicationProvider.getApplicationContext<Context>().getSystemService(VibratorManager::class.java).defaultVibrator,
        )
        ouvrir()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
        avance(3_000)
        assertNull(vibrator.pattern)
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        avance(100)
        avance(500)
        assertNull(vibrator.pattern)
        avance(600)
        compose.onNodeWithText("Boussole calibrée").assertExists()
        assertContentEquals(Calibration.DONE_VIBRATION, vibrator.pattern)
        assertEquals(VibrationAttributes.USAGE_MEDIA, (vibrator.vibrationAttributesFromLastVibration as? VibrationAttributes)?.usage)
    }

    private val recalage = "La boussole se recale… Continuez le geste, cela peut prendre plus d'une minute."
    private val bougez = "Bougez encore\u00a0: la boussole ne se recale qu'en mouvement."

    @Test
    fun `infini rempli mais precision toujours faible - l'ecran dit que la boussole se recale, ou de bouger`() {
        ouvrir()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        avance(100)
        compose.onNodeWithText(consigne).assertExists()
        toutesLesInclinaisons()
        avance(100)
        compose.onNodeWithText(consigne).assertDoesNotExist()
        compose.onNodeWithText(recalage).assertExists()
        compose.onNodeWithText("Précision\u00a0: faible").assertExists()
        // Immobile trois secondes : le système ne se recale plus.
        avance(3_100)
        compose.onNodeWithText(bougez).assertExists()
        toutesLesInclinaisons()
        avance(100)
        compose.onNodeWithText(recalage).assertExists()
        magnetometre(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        avance(100)
        avance(1_000)
        compose.onNodeWithText("Boussole calibrée").assertExists()
    }

    @Test
    fun `journal de la boussole - ecrit en test interne, sans position, efface une fois coupe`() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val file = File(app.getExternalFilesDir(null), CompassJournal.NAME)
        fun attendre(fini: () -> Boolean) { repeat(100) { if (!fini()) Thread.sleep(20) } }
        val journal = CompassJournal.open(app, enabled = true)!!
        journal.note("precision=LOW ecran=calibration")
        val raw = floatArrayOf(10f, -20f, 30f, 1f, 2f, 3f)
        journal.sample(1_000, 1, raw, floatArrayOf(0f, 0f, 1f))
        journal.sample(1_050, 1, raw, null) // trop tôt : cinq mesures par seconde au plus
        journal.flush()
        attendre { file.exists() && file.readLines().size >= 2 }
        val lines = file.readLines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].endsWith("precision=LOW ecran=calibration"))
        assertEquals("1000;1;10.00;-20.00;30.00;1.00;2.00;3.00;0.00;0.00;1.00", lines[1])
        assertNull(CompassJournal.open(app, enabled = false))
        attendre { !file.exists() }
        assertFalse(file.exists())
    }

    /** La montre penchée tour à tour vers ses 14 directions. */
    private fun toutesLesInclinaisons() {
        val rotation = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
            .getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        for (x in -1..1) for (y in -1..1) for (z in -1..1) {
            if (abs(x) + abs(y) + abs(z) !in listOf(1, 3)) continue
            // Rotation la plus courte qui amène le haut (0, 0, 1) sur cette direction du boîtier.
            val n = sqrt((x * x + y * y + z * z).toFloat())
            val w = 1 + z / n
            val q = if (w < 1e-3f) floatArrayOf(1f, 0f, 0f, 0f) else floatArrayOf(y / n, -x / n, 0f, w)
            val l = sqrt(q.map { it * it }.sum())
            val event = SensorEventBuilder.newBuilder(rotation, FloatArray(4) { q[it] / l }).build()
            compose.runOnIdle { sensors.sendSensorEventToListeners(event) }
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
    }

    /** Avance l'horloge, puis laisse les effets lancés entre-temps démarrer (sinon leur attente n'avance pas). */
    private fun avance(ms: Long) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    /** Une mesure du magnétomètre avec la précision donnée. */
    private fun magnetometre(accuracy: Int, values: FloatArray = floatArrayOf(20f, 0f, -40f)) {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
        val event = SensorEventBuilder.newBuilder(manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD), values)
            .setAccuracy(accuracy)
            .build()
        compose.runOnIdle { sensors.sendSensorEventToListeners(event) }
    }
}
