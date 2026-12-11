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
 */
@Composable
fun QiblaScreen(settings: SeliSettings) {
    val place = settings.place ?: return
    val context = LocalContext.current
    val bearing = remember(place) { Qibla.bearing(place.latitude, place.longitude) }
    val distance = remember(place) { Qibla.distanceKm(place.latitude, place.longitude) }
    val declination = remember(place) {
        GeomagneticField(place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
    }
    val locale = LocalConfiguration.current.locales[0]
    val compass = rememberHeading(context, declination)
    val heading = compass.heading
    val aligned = heading != null && Qibla.isAligned(bearing, heading)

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
                // Déjà dit par la boussole, juste au-dessus.
                modifier = Modifier.clearAndSetSemantics {},
                text = if (aligned) alignedLabel else stringResource(R.string.qibla_bearing, bearing.roundToInt() % 360),
                style = MaterialTheme.typography.titleMedium,
                color = if (aligned) SeliColors.GoldLight else SeliColors.Sand,
                textAlign = TextAlign.Center,
            )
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

private class CompassState(val available: Boolean, val heading: Double?)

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

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (rotation != null) {
            manager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
        } else {
            manager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            manager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
        }
        onPauseOrDispose { manager.unregisterListener(listener) }
    }
    return CompassState(available, heading)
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
