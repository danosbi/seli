package tech.bagaly.seli.phone.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.qibla.Calibration
import tech.bagaly.seli.core.qibla.CalibrationStep
import tech.bagaly.seli.core.qibla.CompassLevel
import tech.bagaly.seli.core.qibla.Qibla
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.ui.theme.SeliColors

/**
 * Qibla sur le téléphone (décision de Daouda du 13/12) : la même boussole que la montre (cap corrigé de la déclinaison
 * magnétique, flèche vers la Kaaba, vibration face à la Qibla, champ perturbé signalé), sur un grand écran tenu à plat.
 * Lieu : la ville réglée sur la montre, aucune position demandée. Les capteurs ne tournent que tant que l'onglet est
 * affiché, et l'écran reste allumé pendant ce temps (PhoneActivity).
 * Calibration : la même page que sur la montre avant la boussole (16/12 ; c'était une carte qui disparaissait) : le ∞, la
 * précision en direct, passage tout seul à « bonne », « Continuer quand même ». La précision reste ensuite affichée.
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
            // Revenir longtemps après compte comme une ouverture : calibration refaite, comme sur la montre (16/12 au soir).
            var visit by rememberSaveable { mutableIntStateOf(0) }
            var leftAt by rememberSaveable { mutableLongStateOf(0L) }
            LifecycleResumeEffect(Unit) {
                if (leftAt > 0 && Calibration.again(SystemClock.elapsedRealtime() - leftAt)) visit++
                leftAt = 0
                onPauseOrDispose { leftAt = SystemClock.elapsedRealtime() }
            }
            key(visit) { Compass(place) }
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

    val level = CompassLevel.of(compass.accuracy)
    // Précision faible passagère (à l'ouverture, les capteurs l'annoncent souvent) : comptée après 2 s.
    val rawLow = compass.available && level == CompassLevel.LOW
    var low by remember { mutableStateOf(false) }
    LaunchedEffect(rawLow) {
        if (rawLow) delay(Calibration.DROP_MS)
        low = rawLow
    }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    // « Continuer quand même » alors que la précision est faible : pas de retour avant qu'elle soit redevenue meilleure.
    var acknowledged by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(low) {
        if (Calibration.reopen(low, dismissed, acknowledged)) dismissed = false
        if (!low) acknowledged = false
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
        if (aligned) view.performHapticFeedback(confirmHaptic)
    }

    Note(stringResource(R.string.phone_qibla_place, place.name ?: stringResource(R.string.timetable_city_unnamed)))
    if (compass.available && !dismissed) {
        CalibrationPage(level, disturbed, compass) {
            dismissed = true
            acknowledged = level == CompassLevel.LOW
        }
        return
    }
    // La précision, en permanence, avec quoi faire quand elle n'est pas bonne.
    if (compass.available) LevelLine(
        level,
        when (level) {
            CompassLevel.MEDIUM -> stringResource(R.string.qibla_medium_hint)
            CompassLevel.LOW -> stringResource(R.string.qibla_low_note)
            else -> levelText(level)
        },
        Modifier.align(Alignment.CenterHorizontally),
    )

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
        // Refaire la calibration à tout moment.
        SecondaryButton(stringResource(R.string.qibla_calibrate_title), Modifier.fillMaxWidth()) { dismissed = false }
    } else {
        Note(stringResource(R.string.phone_qibla_no_sensor))
    }
    Note(stringResource(R.string.qibla_note))
}

/** Couleur d'un niveau de précision : vert, orange, rouge ; grise tant que le téléphone n'annonce rien. */
private fun levelColor(level: CompassLevel?): Color = when (level) {
    CompassLevel.GOOD -> SeliColors.LevelGood
    CompassLevel.MEDIUM -> SeliColors.LevelMedium
    CompassLevel.LOW -> SeliColors.LevelLow
    null -> SeliColors.Gray
}

@Composable
private fun levelText(level: CompassLevel?): String = when (level) {
    CompassLevel.GOOD -> stringResource(R.string.qibla_precision, stringResource(R.string.qibla_precision_high))
    CompassLevel.MEDIUM -> stringResource(R.string.qibla_precision, stringResource(R.string.qibla_precision_medium))
    CompassLevel.LOW -> stringResource(R.string.qibla_precision, stringResource(R.string.qibla_precision_low))
    null -> stringResource(R.string.qibla_measuring)
}

/** Point de couleur et précision écrite ; TalkBack annonce chaque palier. */
@Composable
private fun LevelLine(level: CompassLevel?, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(SeliColors.NightHigh).padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(10.dp).clearAndSetSemantics {}) { drawCircle(levelColor(level)) }
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = levelColor(level))
    }
}

/**
 * « Calibrer la boussole », la même page que sur la montre ; seul le geste change : le téléphone, pas le poignet. La
 * consigne reste jusqu'à la fin de la calibration (elle disparaissait, essai de Daouda du 16/12).
 */
@Composable
private fun ColumnScope.CalibrationPage(level: CompassLevel?, disturbed: Boolean, compass: PhoneCompass, onDone: () -> Unit) {
    val posture = compass.posture
    val context = LocalContext.current
    val done by rememberUpdatedState(onDone)
    var calibrated by remember { mutableStateOf(false) }
    // Retour en direct (16/12 au soir) : le ∞ se remplit à chaque nouvelle inclinaison, même si la précision reste faible.
    var seen by remember { mutableStateOf(emptySet<Int>()) }
    LaunchedEffect(posture) { if (posture != null) seen = seen + posture }
    // ∞ rempli et toujours pas calibrée : la boussole se recale, ou il faut bouger, comme sur la montre (20/12).
    var still by remember { mutableStateOf(false) }
    LaunchedEffect(compass.moves) {
        still = false
        delay(Calibration.STILL_MS)
        still = true
    }
    val step = Calibration.step(seen.size, still)
    LaunchedEffect(level == CompassLevel.GOOD) {
        if (level != CompassLevel.GOOD || calibrated) return@LaunchedEffect
        delay(Calibration.STABLE_MS)
        calibrated = true
    }
    LaunchedEffect(calibrated) {
        if (!calibrated) return@LaunchedEffect
        vibrateCalibrated(context)
        delay(Calibration.DONE_MS)
        done()
    }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    var hard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        if (hard) return@LaunchedEffect
        delay(Calibration.HARD_MS)
        hard = true
    }
    Text(
        stringResource(R.string.qibla_calibrate_title),
        modifier = Modifier.fillMaxWidth().semantics { heading() },
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
    Box(Modifier.align(Alignment.CenterHorizontally).size(240.dp), contentAlignment = Alignment.Center) {
        LevelRing(if (calibrated) CompassLevel.GOOD else level, working = !calibrated && step == CalibrationStep.WORKING)
        InfinityGesture(if (calibrated) 1f else Calibration.progress(seen.size), Modifier.size(width = 150.dp, height = 82.dp))
    }
    if (calibrated) {
        Text(
            stringResource(R.string.qibla_calibrated),
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = SeliColors.LevelGood,
            textAlign = TextAlign.Center,
        )
        return
    }
    LevelLine(level, levelText(level), Modifier.align(Alignment.CenterHorizontally))
    Text(
        stringResource(
            when (step) {
                CalibrationStep.GESTURE -> R.string.phone_qibla_calibrate_how
                CalibrationStep.WORKING -> R.string.qibla_working
                CalibrationStep.MOVE -> R.string.qibla_keep_moving
            },
        ),
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        fontSize = 16.sp,
        lineHeight = 23.sp,
        textAlign = TextAlign.Center,
    )
    if (disturbed) {
        Note(stringResource(R.string.qibla_disturbed) + ". " + stringResource(R.string.qibla_disturbed_how), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    if (hard) {
        Text(
            stringResource(R.string.qibla_hard),
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(stringResource(R.string.onb_retry), Modifier.fillMaxWidth()) {
            hard = false
            attempt++
        }
    }
    SecondaryButton(stringResource(R.string.qibla_anyway), Modifier.fillMaxWidth(), onClick = onDone)
    when (level) {
        CompassLevel.LOW -> R.string.qibla_low_note
        CompassLevel.MEDIUM -> R.string.qibla_medium_note
        else -> null
    }?.let { Note(stringResource(it), Modifier.align(Alignment.CenterHorizontally)) }
}

/** Vibration nette à la fin de la calibration, la même que sur la montre (20/12) ; usage déclaré, voir la montre. */
private fun vibrateCalibrated(context: Context) {
    @Suppress("DEPRECATION") // VibratorManager n'existe qu'à partir d'Android 12.
    val vibrator = context.getSystemService(Vibrator::class.java) ?: return
    if (!vibrator.hasVibrator()) return
    val effect = VibrationEffect.createWaveform(Calibration.DONE_VIBRATION, -1)
    if (Build.VERSION.SDK_INT >= 33) {
        vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
    }
}

/** CONFIRM n'existe qu'à partir d'Android 11 ; avant, une vibration de touche. */
private val confirmHaptic: Int =
    if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY

/** Anneau en trois parts : faible, moyenne, bonne. Décor : le niveau est écrit dessous. */
@Composable
private fun LevelRing(level: CompassLevel?, working: Boolean) {
    val steps = level?.steps ?: 0
    // La part suivante bat doucement pendant que la boussole se recale.
    val beat = if (working) {
        rememberInfiniteTransition(label = "recalage").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
            label = "battement",
        )
    } else {
        null
    }
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = 8.dp.toPx()
        val gap = 8f
        repeat(3) { i ->
            drawArc(
                color = when {
                    i < steps -> levelColor(level)
                    i == steps && beat != null -> lerp(SeliColors.NightLine, SeliColors.Gold, beat.value)
                    else -> SeliColors.NightLine
                },
                startAngle = -90f + i * 120f + gap / 2,
                sweepAngle = 120f - gap,
                useCenter = false,
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                style = Stroke(width = w, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * Le geste à faire : un ∞ couché, avec un point qui le parcourt ; il se remplit avec les inclinaisons prises. Décor : la
 * consigne est dite juste en dessous.
 */
@Composable
private fun InfinityGesture(progress: Float, modifier: Modifier) {
    val filled by animateFloatAsState(progress, label = "rempli")
    val turn by rememberInfiniteTransition(label = "infini").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3_000, easing = LinearEasing)),
        label = "point",
    )
    Canvas(modifier.clearAndSetSemantics {}) {
        val half = size.width / 2f - 8.dp.toPx()
        fun at(t: Float): Offset = Calibration.infinity(t).let { (x, y) -> Offset(size.width / 2f + x * half, size.height / 2f + y * half) }
        val path = Path().apply {
            moveTo(at(0f).x, at(0f).y)
            for (i in 1..96) at(i / 96f).let { lineTo(it.x, it.y) }
            close()
        }
        drawPath(path, SeliColors.Outline, style = Stroke(width = 4.dp.toPx()))
        val steps = (filled * 96).toInt()
        if (steps > 0) {
            val part = Path().apply {
                moveTo(at(0f).x, at(0f).y)
                for (i in 1..steps) at(i / 96f).let { lineTo(it.x, it.y) }
            }
            drawPath(part, SeliColors.Gold, style = Stroke(width = 4.dp.toPx() * 1.6f, cap = StrokeCap.Round))
        }
        drawCircle(SeliColors.GoldLight, radius = 8.dp.toPx(), center = at(turn))
    }
}

private class PhoneCompass(val available: Boolean, val heading: Double?, val accuracy: Int?, val fieldStrength: Float?, val tilted: Boolean, val posture: Int?, val moves: Int)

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
    var posture by remember { mutableStateOf<Int?>(null) }
    var tilted by remember { mutableStateOf(false) }
    var moves by remember { mutableIntStateOf(0) }

    // Capteurs actifs seulement quand l'écran est au premier plan.
    LifecycleResumeEffect(manager, declination) {
        if (!available) return@LifecycleResumeEffect onPauseOrDispose { }
        val matrix = FloatArray(9)
        val onScreen = FloatArray(9)
        val orientation = FloatArray(3)
        var gravity: FloatArray? = null
        var still: FloatArray? = null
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
                // Troisième ligne de la matrice : la direction du haut dans les axes du boîtier.
                posture = Calibration.posture(matrix[6], matrix[7], matrix[8])
                val up = floatArrayOf(matrix[6], matrix[7], matrix[8])
                if (Calibration.moved(still, up)) {
                    still = up
                    moves++
                }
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
    return PhoneCompass(available, heading, accuracy, strength, tilted, posture, moves)
}

/** Axes du téléphone qui vont vers la droite et vers le haut de l'écran, selon la rotation de l'affichage. */
internal fun phoneScreenAxes(rotation: Int): Pair<Int, Int> = when (rotation) {
    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
}
