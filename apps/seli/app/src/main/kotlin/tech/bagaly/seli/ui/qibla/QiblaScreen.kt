package tech.bagaly.seli.ui.qibla

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tech.bagaly.seli.R
import tech.bagaly.seli.core.qibla.Qibla
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.theme.SeliColors
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * Qibla (cahier 10, écran 4) : boussole corrigée de la déclinaison magnétique (`GeomagneticField`),
 * angle en degrés, conseil de calibration, mention « direction approximative ». Sans capteur : angle seul.
 * Les capteurs ne tournent que tant que l'écran est affiché.
 * « Calibrer la boussole » (décision du 12/12, comme Mawaqit) passe avant la boussole à chaque ouverture : la précision
 * annoncée par la montre s'y affiche en direct ; à « bonne », vibration, « Boussole calibrée », et la boussole s'ouvre
 * seule (« C'est fait » reste pour passer). Il revient si la boussole devient imprécise pendant l'usage.
 * Champ magnétique perturbé (métal, appareils : la direction change d'une pièce à l'autre) : avertissement.
 */
@Composable
fun QiblaScreen(settings: SeliSettings) {
    val place = settings.place ?: return
    val context = LocalContext.current
    val bearing = remember(place) { Qibla.bearing(place.latitude, place.longitude) }
    val distance = remember(place) { Qibla.distanceKm(place.latitude, place.longitude) }
    val field = remember(place) {
        GeomagneticField(place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis())
    }
    val declination = field.declination
    // Force du champ terrestre attendue ici, en microteslas (le modèle la donne en nanoteslas).
    val expectedStrength = field.fieldStrength / 1000f
    val locale = LocalConfiguration.current.locales[0]
    val compass = rememberHeading(context, declination)
    // Une précision basse passagère (à l'ouverture, les capteurs annoncent souvent « peu fiable ») ne compte qu'après 2 s.
    val rawLow = compass.available && isLowAccuracy(compass.accuracy)
    var lowAccuracy by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(rawLow) {
        if (rawLow) kotlinx.coroutines.delay(2_000)
        lowAccuracy = rawLow
    }
    var dismissed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // « C'est fait » alors que la boussole est encore imprécise : pas de retour avant qu'elle soit redevenue précise.
    var lowAcknowledged by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(lowAccuracy) {
        if (reopenCalibration(lowAccuracy, dismissed, lowAcknowledged)) dismissed = false
        if (!lowAccuracy) lowAcknowledged = false
    }
    // Perturbation : écart durable (1,5 s) entre le champ mesuré et le champ terrestre attendu.
    var disturbed by remember { mutableStateOf(false) }
    val rawDisturbed = !rawLow && isDisturbed(compass.fieldStrength, expectedStrength, disturbed)
    androidx.compose.runtime.LaunchedEffect(rawDisturbed) {
        if (rawDisturbed != disturbed) kotlinx.coroutines.delay(1_500)
        disturbed = rawDisturbed
    }
    if (compass.available && !dismissed) {
        CalibrationScreen(compass.accuracy, lowAccuracy) {
            dismissed = true
            lowAcknowledged = lowAccuracy
        }
        return
    }
    val heading = compass.heading
    // Champ perturbé : la direction n'est pas sûre, donc ni « Face à la Qibla » ni vibration.
    val aligned = heading != null && !disturbed && Qibla.isAligned(bearing, heading)

    val view = androidx.compose.ui.platform.LocalView.current
    // Courte vibration quand la montre arrive face à la Qibla.
    androidx.compose.runtime.LaunchedEffect(aligned) {
        if (aligned) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
    }
    val a11y = stringResource(R.string.qibla_a11y, bearing.roundToInt() % 360)
    val alignedLabel = stringResource(R.string.qibla_aligned)
    val northLabel = stringResource(R.string.qibla_north)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // La boussole au centre à l'ouverture, l'état juste en dessous (revue du 02/12 : l'état était au ras du bord).
    ListScreen(initialCenterItemIndex = 1) {
        item { ListHeader { Text(stringResource(R.string.qibla_title)) } }
        item {
            // TalkBack : la boussole dit la direction, et annonce l'arrivée face à la Qibla (avec la vibration) (BC103).
            Canvas(
                modifier = Modifier.size(140.dp).semantics {
                    contentDescription = if (aligned) alignedLabel else a11y
                    if (aligned) liveRegion = LiveRegionMode.Polite
                },
            ) {
                val r = size.minDimension / 2f
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(SeliColors.NightHigh, radius = r)
                drawCircle(if (aligned) SeliColors.GoldLight else SeliColors.Dim, radius = r, style = Stroke(width = 3.dp.toPx()))
                // Le cadran tourne avec la montre : le nord est à −cap ; sans boussole, nord en haut.
                val north = -(heading ?: 0.0).toFloat()
                // Repère fixe en haut : la flèche doit venir s'y aligner (revue du 02/12).
                val notch = Path().apply {
                    moveTo(c.x - 6.dp.toPx(), c.y - r - 1.dp.toPx())
                    lineTo(c.x + 6.dp.toPx(), c.y - r - 1.dp.toPx())
                    lineTo(c.x, c.y - r + 7.dp.toPx())
                    close()
                }
                drawPath(notch, SeliColors.GoldLight)
                // Le nord, légendé « N » (un point blanc seul passait pour la cible).
                rotate(north, c) {
                    val layout = measurer.measure(
                        northLabel,
                        androidx.compose.ui.text.TextStyle(color = SeliColors.Sand, fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)),
                    )
                    drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - r + 9.dp.toPx()))
                }
                rotate((bearing - (heading ?: 0.0)).toFloat(), c) {
                    // Flèche centrée : pointe vers le bord, empennage sous le centre.
                    val w = r * 0.22f
                    val arrow = Path().apply {
                        moveTo(c.x, c.y - r + 14.dp.toPx())
                        lineTo(c.x + w, c.y + r * 0.45f)
                        lineTo(c.x, c.y + r * 0.28f)
                        lineTo(c.x - w, c.y + r * 0.45f)
                        close()
                    }
                    drawPath(arrow, if (aligned) SeliColors.GoldLight else SeliColors.Gold)
                }
            }
        }
        item {
            Text(
                // Déjà dit par la boussole, juste au-dessus ; sauf la perturbation, annoncée dès qu'elle est repérée.
                modifier = if (disturbed) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier.clearAndSetSemantics {},
                text = when {
                    disturbed -> stringResource(R.string.qibla_disturbed)
                    aligned -> alignedLabel
                    else -> stringResource(R.string.qibla_bearing, bearing.roundToInt() % 360)
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (aligned) SeliColors.GoldLight else SeliColors.Sand,
                textAlign = TextAlign.Center,
            )
        }
        // Juste sous la ligne « Champ magnétique perturbé ».
        if (disturbed) {
            item {
                Note(stringResource(R.string.qibla_disturbed_how))
            }
        }
        item {
            val km = NumberFormat.getIntegerInstance(locale).format(distance.roundToInt())
            Note(stringResource(R.string.qibla_distance, km))
        }
        if (compass.available) {
            if (!aligned) item { Note(stringResource(R.string.qibla_turn)) }
            item { Note(stringResource(R.string.qibla_calibrate)) }
        } else {
            item { Note(stringResource(R.string.qibla_no_sensor)) }
        }
        item { Note(stringResource(R.string.qibla_note)) }
    }
}

/** « Calibrer la boussole » : un 8 qui se dessine, la consigne, la précision en direct, « C'est fait ». */
@Composable
private fun CalibrationScreen(accuracy: Int?, lowAccuracy: Boolean, onDone: () -> Unit) {
    val calibrated = accuracy == SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    val view = LocalView.current
    val done by androidx.compose.runtime.rememberUpdatedState(onDone)
    // Précision « bonne » : vibration, « Boussole calibrée » le temps de le lire, puis la boussole.
    androidx.compose.runtime.LaunchedEffect(calibrated) {
        if (!calibrated) return@LaunchedEffect
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        kotlinx.coroutines.delay(1_500)
        done()
    }
    val turn by androidx.compose.animation.core.rememberInfiniteTransition(label = "huit").animateFloat(
        initialValue = 0f,
        targetValue = (4 * Math.PI).toFloat(),
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(3_000, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "point",
    )
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.qibla_calibrate_title), textAlign = TextAlign.Center) } }
        if (lowAccuracy && !calibrated) item { Note(stringResource(R.string.qibla_calibrate_low)) }
        item {
            // Décor : la consigne est dite juste en dessous.
            Canvas(modifier = Modifier.size(width = 44.dp, height = 76.dp).clearAndSetSemantics {}) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = minOf(size.width / 2f, size.height / 4f) - 3.dp.toPx()
                // Un 8 d'un seul trait : le cercle du haut dans un sens, celui du bas dans l'autre, depuis le croisement.
                fun at(u: Double): Offset {
                    val top = u < 2 * Math.PI
                    val angle = if (top) Math.PI / 2 + u else -Math.PI / 2 - (u - 2 * Math.PI)
                    val cy = if (top) c.y - r else c.y + r
                    return Offset(c.x + r * kotlin.math.cos(angle).toFloat(), cy + r * kotlin.math.sin(angle).toFloat())
                }
                val eight = Path().apply {
                    moveTo(c.x, c.y)
                    for (i in 1..96) at(i * 4 * Math.PI / 96).let { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(eight, SeliColors.Dim, style = Stroke(width = 2.dp.toPx()))
                drawCircle(SeliColors.GoldLight, radius = 4.dp.toPx(), center = at(turn.toDouble()))
            }
        }
        item { Note(stringResource(R.string.qibla_calibrate_how)) }
        // La précision change sous les yeux pendant le 8 ; TalkBack l'annonce à chaque palier.
        accuracyLabel(accuracy)?.let { label ->
            item {
                Text(
                    text = if (calibrated) stringResource(R.string.qibla_calibrated) else stringResource(R.string.qibla_precision, stringResource(label)),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (calibrated) SeliColors.GoldLight else SeliColors.Sand,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        item {
            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.qibla_calibrate_done)) },
            )
        }
    }
}

/**
 * Retour de l'écran de calibration (décision du 12/12) : la boussole devient imprécise après sa fermeture, sauf si
 * « C'est fait » a été touché pendant cette même imprécision.
 */
internal fun reopenCalibration(lowAccuracy: Boolean, dismissed: Boolean, lowAcknowledged: Boolean): Boolean =
    lowAccuracy && dismissed && !lowAcknowledged

/** Libellé de la précision annoncée par la montre ; null si elle n'en annonce pas. */
internal fun accuracyLabel(accuracy: Int?): Int? = when (accuracy) {
    SensorManager.SENSOR_STATUS_UNRELIABLE -> R.string.qibla_precision_unreliable
    SensorManager.SENSOR_STATUS_ACCURACY_LOW -> R.string.qibla_precision_low
    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.qibla_precision_medium
    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.qibla_precision_high
    else -> null
}

/**
 * Champ magnétique perturbé : la force mesurée s'écarte de celle du champ terrestre attendu ici (béton armé, radiateur,
 * fils électriques, appareils : c'est ce qui fait changer la direction d'une pièce à l'autre). Au-delà de 25 % d'écart ;
 * une fois signalé, jusqu'à revenir sous 15 %, pour ne pas clignoter à la limite.
 */
internal fun isDisturbed(measured: Float?, expected: Float, wasDisturbed: Boolean): Boolean {
    if (measured == null || expected <= 0f) return false
    val gap = kotlin.math.abs(measured - expected) / expected
    return gap > if (wasDisturbed) 0.15f else 0.25f
}

/** Précision annoncée par le capteur : « peu fiable » ou « basse » demandent une calibration. */
internal fun isLowAccuracy(accuracy: Int?): Boolean =
    accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE || accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW

private class CompassState(val available: Boolean, val heading: Double?, val accuracy: Int?, val fieldStrength: Float?)

/** Cap de la montre par rapport au nord géographique, en degrés, lissé ; null tant qu'inconnu. */
@Composable
private fun rememberHeading(context: Context, declination: Float): CompassState {
    val view = LocalView.current
    val manager = remember { context.getSystemService(SensorManager::class.java) }
    val rotation = remember { manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val accel = remember { manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val magnet = remember { manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }
    val available = manager != null && (rotation != null || (accel != null && magnet != null))
    var heading by remember { mutableStateOf<Double?>(null) }
    var accuracy by remember { mutableStateOf<Int?>(null) }
    var strength by remember { mutableStateOf<Float?>(null) }

    // Capteurs actifs seulement quand l'écran est au premier plan (revue experte du 30/11 : économie de batterie).
    androidx.lifecycle.compose.LifecycleResumeEffect(manager, declination) {
        if (!available) return@LifecycleResumeEffect onPauseOrDispose { }
        val matrix = FloatArray(9)
        val onScreen = FloatArray(9)
        val orientation = FloatArray(3)
        var gravity: FloatArray? = null
        var field: FloatArray? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ok = when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(matrix, event.values); true
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        gravity = event.values.clone(); false
                    }
                    else -> {
                        // Le magnétomètre donne la précision de la boussole, même avec le capteur de rotation.
                        accuracy = event.accuracy
                        val v = event.values
                        val now = kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                        // Lissée : un pic isolé (bouton, aimant qui passe) ne compte pas.
                        strength = strength?.let { it + (now - it) * 0.2f } ?: now
                        if (rotation != null) return
                        field = event.values.clone()
                        val g = gravity
                        val m = field
                        g != null && m != null && SensorManager.getRotationMatrix(matrix, null, g, m)
                    }
                }
                if (!ok) return
                // Les capteurs restent liés au boîtier : écran retourné (montre à l'autre poignet, couronne de l'autre
                // côté), sans cette rotation le nord serait montré à l'opposé.
                val (axisX, axisY) = screenAxes(view.display?.rotation ?: Surface.ROTATION_0)
                SensorManager.remapCoordinateSystem(matrix, axisX, axisY, onScreen)
                SensorManager.getOrientation(onScreen, orientation)
                val magnetic = Math.toDegrees(orientation[0].toDouble())
                val trueHeading = ((magnetic + declination) % 360.0 + 360.0) % 360.0
                heading = smooth(heading, trueHeading)
            }

            override fun onAccuracyChanged(sensor: Sensor, value: Int) {
                // Sans magnétomètre déclaré, la précision du capteur de rotation en tient lieu.
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || magnet == null) accuracy = value
            }
        }
        if (rotation != null) {
            manager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
            // Seulement pour sa précision : le magnétomètre tourne déjà pour le capteur de rotation.
            if (magnet != null) manager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            manager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            manager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
        }
        onPauseOrDispose { manager.unregisterListener(listener) }
    }
    return CompassState(available, heading, accuracy, strength)
}

/** Axes du boîtier qui vont vers la droite et vers le haut de l'écran, selon la rotation de l'affichage. */
internal fun screenAxes(rotation: Int): Pair<Int, Int> = when (rotation) {
    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
}

/** Lissage circulaire (évite le saut 359° → 0°). */
private fun smooth(previous: Double?, next: Double, factor: Double = 0.2): Double {
    if (previous == null) return next
    var delta = next - previous
    if (delta > 180) delta -= 360
    if (delta < -180) delta += 360
    return ((previous + factor * delta) % 360.0 + 360.0) % 360.0
}
