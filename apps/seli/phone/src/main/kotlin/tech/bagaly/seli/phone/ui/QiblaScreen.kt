package tech.bagaly.seli.phone.ui

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.qibla.Qibla
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.ui.theme.SeliColors
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Qibla sur le téléphone (décision de Daouda du 13/12) : la même boussole que la montre (cap corrigé de la déclinaison
 * magnétique, flèche vers la Kaaba, vibration face à la Qibla, champ perturbé signalé), sur un grand écran tenu à plat.
 * Lieu : la ville réglée sur la montre, aucune position demandée. Les capteurs ne tournent que tant que l'onglet est
 * affiché, et l'écran reste allumé pendant ce temps.
 * Calibration : une carte au-dessus de la boussole quand le téléphone la dit imprécise (pas d'écran à passer comme sur
 * la montre : le téléphone se calibre souvent seul en bougeant).
 */
@Composable
fun QiblaScreen(place: Place?) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenTitle(stringResource(R.string.qibla_title))
        if (place == null) {
            Note(stringResource(R.string.home_no_place))
        } else {
            Compass(place)
        }
    }
}

@Composable
private fun ColumnScope.Compass(place: Place) {
    val context = LocalContext.current
    val view = LocalView.current
    val bearing = remember(place) { Qibla.bearing(place.latitude, place.longitude) }
    val distance = remember(place) { Qibla.distanceKm(place.latitude, place.longitude) }
    val field = remember(place) { GeomagneticField(place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis()) }
    // Force du champ terrestre attendue ici, en microteslas (le modèle la donne en nanoteslas).
    val expectedStrength = field.fieldStrength / 1000f
    val compass = rememberPhoneHeading(context, field.declination)

    // L'écran ne s'éteint pas pendant qu'on cherche la direction.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Précision basse passagère (à l'ouverture, les capteurs annoncent souvent « peu fiable ») : comptée après 2 s.
    val rawLow = compass.available && isLow(compass.accuracy)
    var low by remember { mutableStateOf(false) }
    LaunchedEffect(rawLow) {
        if (rawLow) delay(2_000)
        low = rawLow
    }
    // « Boussole calibrée » montré 3 s après une calibration, puis la carte disparaît.
    var justCalibrated by remember { mutableStateOf(false) }
    LaunchedEffect(low) {
        if (!low && justCalibrated) {
            delay(3_000)
            justCalibrated = false
        }
        if (low) justCalibrated = true
    }
    var disturbed by remember { mutableStateOf(false) }
    val rawDisturbed = !rawLow && Qibla.isDisturbed(compass.fieldStrength, expectedStrength, disturbed)
    LaunchedEffect(rawDisturbed) {
        if (rawDisturbed != disturbed) delay(1_500)
        disturbed = rawDisturbed
    }

    val heading = compass.heading
    // Téléphone penché ou debout : le cap n'est plus sûr, ni « Face à la Qibla » ni vibration.
    val tilted = compass.tilted
    // Boussole imprécise : la flèche reste indicative, mais « Face à la Qibla » n'est pas affirmé (essai du 13/12 sur le
    // téléphone de Daouda : « Face à la Qibla » avec une précision « peu fiable »).
    val aligned = heading != null && !disturbed && !tilted && !rawLow && Qibla.isAligned(bearing, heading)
    LaunchedEffect(aligned) {
        // CONFIRM n'existe qu'à partir d'Android 11 ; avant, une vibration de touche.
        val kind = if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        if (aligned) view.performHapticFeedback(kind)
    }

    Note(stringResource(R.string.phone_qibla_place, place.name ?: stringResource(R.string.timetable_city_unnamed)))
    if (compass.available && (low || justCalibrated)) Calibration(compass.accuracy, low)

    val degrees = bearing.roundToInt() % 360
    val a11y = stringResource(R.string.qibla_a11y, degrees)
    val alignedLabel = stringResource(R.string.qibla_aligned)
    val north = stringResource(R.string.qibla_north)
    val measurer = rememberTextMeasurer()
    Canvas(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .aspectRatio(1f)
            .padding(horizontal = 24.dp)
            .align(Alignment.CenterHorizontally)
            // TalkBack : la boussole dit la direction, et annonce l'arrivée face à la Qibla.
            .semantics {
                contentDescription = if (aligned) alignedLabel else a11y
                if (aligned) liveRegion = LiveRegionMode.Polite
            },
    ) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(SeliColors.NightHigh, radius = r)
        drawCircle(if (aligned) SeliColors.GoldLight else SeliColors.NightLine, radius = r, style = Stroke(width = 4.dp.toPx()))
        // Repère fixe en haut : la flèche doit venir s'y aligner.
        val notch = Path().apply {
            moveTo(c.x - 10.dp.toPx(), c.y - r - 2.dp.toPx())
            lineTo(c.x + 10.dp.toPx(), c.y - r - 2.dp.toPx())
            lineTo(c.x, c.y - r + 12.dp.toPx())
            close()
        }
        drawPath(notch, SeliColors.GoldLight)
        // Le cadran tourne avec le téléphone : le nord est à −cap ; sans boussole, nord en haut.
        rotate(-(heading ?: 0.0).toFloat(), c) {
            val layout = measurer.measure(north, TextStyle(color = SeliColors.Sand, fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
            drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - r + 16.dp.toPx()))
        }
        rotate((bearing - (heading ?: 0.0)).toFloat(), c) {
            val w = r * 0.2f
            val arrow = Path().apply {
                moveTo(c.x, c.y - r + 22.dp.toPx())
                lineTo(c.x + w, c.y + r * 0.45f)
                lineTo(c.x, c.y + r * 0.28f)
                lineTo(c.x - w, c.y + r * 0.45f)
                close()
            }
            drawPath(arrow, if (aligned) SeliColors.GoldLight else SeliColors.Gold)
        }
    }
    Text(
        // Déjà dit par la boussole ; sauf la perturbation et le téléphone penché, annoncés dès qu'ils sont repérés.
        text = when {
            disturbed -> stringResource(R.string.qibla_disturbed)
            tilted -> stringResource(R.string.phone_qibla_tilted)
            aligned -> alignedLabel
            else -> stringResource(R.string.qibla_bearing, degrees)
        },
        modifier = Modifier.fillMaxWidth().then(
            if (disturbed || tilted) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier.clearAndSetSemantics {},
        ),
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (aligned) SeliColors.GoldLight else SeliColors.Sand,
        textAlign = TextAlign.Center,
    )
    if (disturbed) Note(stringResource(R.string.qibla_disturbed_how))
    val km = NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0]).format(distance.roundToInt())
    Note(stringResource(R.string.qibla_distance, km))
    if (compass.available) {
        Bullet(stringResource(R.string.phone_qibla_flat))
        if (!aligned) Bullet(stringResource(R.string.qibla_turn))
    } else {
        Note(stringResource(R.string.phone_qibla_no_sensor))
    }
    Note(stringResource(R.string.qibla_note))
}

/** Carte « Calibrer la boussole » : le 8 qui se dessine, la consigne, la précision en direct. */
@Composable
private fun Calibration(accuracy: Int?, low: Boolean) {
    val calibrated = accuracy == SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    val turn by rememberInfiniteTransition(label = "huit").animateFloat(
        initialValue = 0f,
        targetValue = (4 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3_000, easing = LinearEasing)),
        label = "point",
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SeliColors.NightHigh).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!calibrated) {
            // Décor : la consigne est dite à côté.
            Canvas(Modifier.size(width = 40.dp, height = 68.dp).clearAndSetSemantics {}) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = minOf(size.width / 2f, size.height / 4f) - 3.dp.toPx()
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
                drawPath(eight, SeliColors.Outline, style = Stroke(width = 2.dp.toPx()))
                drawCircle(SeliColors.GoldLight, radius = 4.dp.toPx(), center = at(turn.toDouble()))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.qibla_calibrate_title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (low) Note(stringResource(R.string.phone_qibla_low))
            if (!calibrated) Note(stringResource(R.string.phone_qibla_calibrate_how))
            // La précision change sous les yeux pendant le 8 ; TalkBack l'annonce à chaque palier.
            precisionLabel(accuracy)?.let { label ->
                Text(
                    if (calibrated) stringResource(R.string.qibla_calibrated) else stringResource(R.string.qibla_precision, stringResource(label)),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (calibrated) SeliColors.GoldLight else SeliColors.Sand,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

private fun isLow(accuracy: Int?): Boolean =
    accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE || accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW

private fun precisionLabel(accuracy: Int?): Int? = when (accuracy) {
    SensorManager.SENSOR_STATUS_UNRELIABLE -> R.string.qibla_precision_unreliable
    SensorManager.SENSOR_STATUS_ACCURACY_LOW -> R.string.qibla_precision_low
    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.qibla_precision_medium
    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.qibla_precision_high
    else -> null
}

private class PhoneCompass(val available: Boolean, val heading: Double?, val accuracy: Int?, val fieldStrength: Float?, val tilted: Boolean)

/** Inclinaison au-delà de laquelle le cap d'un téléphone n'est plus sûr (téléphone debout ou très penché). */
private const val MAX_TILT_DEGREES = 50.0

/**
 * Cap du téléphone par rapport au nord géographique, en degrés, lissé ; null tant qu'inconnu. Même lecture des
 * capteurs que la montre (QiblaScreen de l'appli de la montre), plus l'inclinaison.
 */
@Composable
private fun rememberPhoneHeading(context: android.content.Context, declination: Float): PhoneCompass {
    val view = LocalView.current
    val manager = remember { context.getSystemService(SensorManager::class.java) }
    val rotation = remember { manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val accel = remember { manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val magnet = remember { manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }
    val available = manager != null && (rotation != null || (accel != null && magnet != null))
    var heading by remember { mutableStateOf<Double?>(null) }
    var accuracy by remember { mutableStateOf<Int?>(null) }
    var strength by remember { mutableStateOf<Float?>(null) }
    var tilted by remember { mutableStateOf(false) }

    // Capteurs actifs seulement quand l'écran est au premier plan.
    LifecycleResumeEffect(manager, declination) {
        if (!available) return@LifecycleResumeEffect onPauseOrDispose { }
        val matrix = FloatArray(9)
        val onScreen = FloatArray(9)
        val orientation = FloatArray(3)
        var gravity: FloatArray? = null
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
                        strength = strength?.let { it + (now - it) * 0.2f } ?: now
                        if (rotation != null) return
                        val g = gravity
                        g != null && SensorManager.getRotationMatrix(matrix, null, g, event.values.clone())
                    }
                }
                if (!ok) return
                val (axisX, axisY) = phoneScreenAxes(view.display?.rotation ?: Surface.ROTATION_0)
                SensorManager.remapCoordinateSystem(matrix, axisX, axisY, onScreen)
                SensorManager.getOrientation(onScreen, orientation)
                val pitch = Math.toDegrees(orientation[1].toDouble())
                val roll = Math.toDegrees(orientation[2].toDouble())
                tilted = abs(pitch) > MAX_TILT_DEGREES || abs(roll) > MAX_TILT_DEGREES
                val magnetic = Math.toDegrees(orientation[0].toDouble())
                val trueHeading = ((magnetic + declination) % 360.0 + 360.0) % 360.0
                heading = Qibla.smoothHeading(heading, trueHeading)
            }

            override fun onAccuracyChanged(sensor: Sensor, value: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || magnet == null) accuracy = value
            }
        }
        if (rotation != null) {
            manager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
            if (magnet != null) manager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            manager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            manager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
        }
        onPauseOrDispose { manager.unregisterListener(listener) }
    }
    return PhoneCompass(available, heading, accuracy, strength, tilted)
}

/** Axes du téléphone qui vont vers la droite et vers le haut de l'écran, selon la rotation de l'affichage. */
internal fun phoneScreenAxes(rotation: Int): Pair<Int, Int> = when (rotation) {
    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
}
