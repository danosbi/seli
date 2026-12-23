package tech.bagaly.seli.ui.qibla

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.Surface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.curvedText
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import tech.bagaly.seli.BuildConfig
import tech.bagaly.seli.R
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.qibla.Calibration
import tech.bagaly.seli.core.qibla.CalibrationStep
import tech.bagaly.seli.core.qibla.CompassLevel
import tech.bagaly.seli.core.qibla.Qibla
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.diag.CompassJournal
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.theme.SeliColors

/**
 * Qibla (cahier 10, écran 4) : boussole corrigée de la déclinaison magnétique (`GeomagneticField`),
 * angle en degrés, conseil de calibration, mention « direction approximative ». Sans capteur : angle seul.
 * Les capteurs ne tournent que tant que l'écran est affiché.
 * « Calibrer la boussole » passe avant la boussole à chaque ouverture (décision du 12/12, refaite le 16/12 après l'essai
 * sur la Pixel Watch 3) : précision en direct sur un anneau, puis la Qibla toute seule dès qu'elle est bonne, ou
 * « Continuer quand même ». Il revient si la boussole devient imprécise pendant l'usage. La précision reste affichée
 * en haut de la boussole. L'écran reste allumé (navigation, [tech.bagaly.seli.ui.KeepScreenOn]).
 * Champ magnétique perturbé (métal, appareils : la direction change d'une pièce à l'autre) : avertissement.
 * Revenir dans l'appli longtemps après l'avoir quittée sur la boussole compte comme une ouverture (essai du 16/12 au soir :
 * une boussole rouverte 1 h 40 plus tard, sans calibration).
 */
@Composable
fun QiblaScreen(settings: SeliSettings) {
    val place = settings.place ?: return
    var visit by rememberSaveable { mutableIntStateOf(0) }
    var leftAt by rememberSaveable { mutableLongStateOf(0L) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (leftAt > 0 && Calibration.again(SystemClock.elapsedRealtime() - leftAt)) visit++
        leftAt = 0
        onPauseOrDispose { leftAt = SystemClock.elapsedRealtime() }
    }
    key(visit) { QiblaVisit(place) }
}

/** Version d'essai seulement : précision imposée (l'émulateur annonce toujours la meilleure), pour les captures. */
internal var trialAccuracy by mutableStateOf<Int?>(null)

/** Une ouverture de la Qibla : calibration, puis boussole. */
@Composable
private fun QiblaVisit(place: Place) {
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
    val journal = remember { CompassJournal.open(context) }
    val compass = rememberHeading(context, declination, journal)
    val level = CompassLevel.of(compass.accuracy)
    val rawLow = compass.available && level == CompassLevel.LOW
    // Une précision faible passagère (à l'ouverture, les capteurs l'annoncent souvent) ne compte qu'après 2 s.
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
    // Perturbation : écart durable (1,5 s) entre le champ mesuré et le champ terrestre attendu.
    var disturbed by remember { mutableStateOf(false) }
    val rawDisturbed = !rawLow && isDisturbed(compass.fieldStrength, expectedStrength, disturbed)
    LaunchedEffect(rawDisturbed) {
        if (rawDisturbed != disturbed) delay(1_500)
        disturbed = rawDisturbed
    }
    LaunchedEffect(level, dismissed) { journal?.note("precision=$level ecran=${if (dismissed) "boussole" else "calibration"}") }
    if (compass.available && !dismissed) {
        CalibrationScreen(level, disturbed, compass, Calibration.onCharger(plugged(), compass.fieldStrength), journal) {
            dismissed = true
            acknowledged = level == CompassLevel.LOW
        }
        return
    }
    val heading = compass.heading
    // Champ perturbé ou précision faible : la direction n'est pas sûre, donc ni « Face à la Qibla » ni vibration.
    val aligned = heading != null && !disturbed && !rawLow && Qibla.isAligned(bearing, heading)

    val view = androidx.compose.ui.platform.LocalView.current
    // Courte vibration quand la montre arrive face à la Qibla.
    LaunchedEffect(aligned) {
        if (aligned) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
    }
    val a11y = stringResource(R.string.qibla_a11y, bearing.roundToInt() % 360)
    val alignedLabel = stringResource(R.string.qibla_aligned)
    val northLabel = stringResource(R.string.qibla_north)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // La boussole au centre à l'ouverture, l'état juste en dessous (revue du 02/12 : l'état était au ras du bord).
    // La précision en haut, à la place de l'heure : visible en permanence (16/12).
    val title = stringResource(R.string.qibla_title)
    ListScreen(initialCenterItemIndex = 1, top = if (compass.available) ({ LevelArc(level, title) }) else null) {
        item { if (compass.available) Spacer(Modifier.height(4.dp)) else ListHeader { Text(title) } }
        item {
            // TalkBack : la boussole dit la direction, et annonce l'arrivée face à la Qibla (avec la vibration) (BC103).
            Canvas(
                modifier = Modifier.size(132.dp).semantics {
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
            // Refaire la calibration à tout moment.
            item {
                CompactButton(
                    onClick = { dismissed = false },
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    label = { Text(stringResource(R.string.qibla_calibrate_title)) },
                )
            }
        } else {
            item { Note(stringResource(R.string.qibla_no_sensor)) }
        }
        item { Note(stringResource(R.string.qibla_note)) }
    }
}

/** Couleur d'un niveau de précision : vert, orange, rouge ; grise tant que la montre n'annonce rien. */
internal fun levelColor(level: CompassLevel?): Color = when (level) {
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

/** Précision en permanence en haut de la boussole, avec quoi faire quand elle n'est pas bonne ; [screen] : titre lu. */
@Composable
private fun LevelArc(level: CompassLevel?, screen: String) {
    val text = when (level) {
        CompassLevel.MEDIUM -> stringResource(R.string.qibla_medium_hint)
        CompassLevel.LOW -> stringResource(R.string.qibla_low_note)
        else -> levelText(level)
    }
    val color = levelColor(level)
    val style = MaterialTheme.typography.arcSmall
    Box(Modifier.fillMaxSize()) {
        CurvedLayout(Modifier.fillMaxSize().padding(4.dp).clearAndSetSemantics {}) {
            curvedText(text, style = style, color = color, maxSweepAngle = 200f)
        }
        // Zone lue par TalkBack : le haut de l'écran seulement. Sur tout l'écran, elle cachait la boussole au lecteur.
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth(0.6f).height(34.dp).semantics {
                paneTitle = screen
                contentDescription = text
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
}

/**
 * « Calibrer la boussole » : un ∞ couché qui se dessine, la consigne, la précision sur un anneau au bord de l'écran (visible
 * pendant le geste). Bonne et stable une seconde : vibration, « Boussole calibrée », puis la Qibla. Sinon « Continuer quand
 * même », avec ce que vaut la précision du moment ; après 30 s, « Calibration difficile » et « Réessayer ».
 */
@Composable
private fun CalibrationScreen(
    level: CompassLevel?,
    disturbed: Boolean,
    compass: CompassState,
    onCharger: Boolean,
    journal: CompassJournal?,
    onDone: () -> Unit,
) {
    val posture = compass.posture
    val context = LocalContext.current
    val done by rememberUpdatedState(onDone)
    var calibrated by remember { mutableStateOf(false) }
    // Retour en direct (16/12 au soir) : le ∞ se remplit à chaque nouvelle inclinaison, même si la précision reste faible.
    var seen by remember { mutableStateOf(emptySet<Int>()) }
    LaunchedEffect(posture) { if (posture != null) seen = seen + posture }
    // ∞ rempli et toujours pas calibrée : l'écran dit que la montre se recale, ou qu'il faut bouger (20/12, il paraissait figé).
    var still by remember { mutableStateOf(false) }
    LaunchedEffect(compass.moves) {
        still = false
        delay(Calibration.STILL_MS)
        still = true
    }
    val step = Calibration.step(seen.size, still)
    LaunchedEffect(step, onCharger, seen.size) { journal?.note("etape=$step inclinaisons=${seen.size} chargeur=$onCharger") }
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
    // Le temps passé sur le chargeur ne compte pas : rien ne peut s'y calibrer.
    LaunchedEffect(attempt, onCharger) {
        if (hard || onCharger) return@LaunchedEffect
        delay(Calibration.HARD_MS)
        hard = true
    }
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    // L'anneau prend le bord : ni heure, ni barre de défilement.
    ScreenScaffold(scrollState = state, timeText = {}, scrollIndicator = {}) { padding ->
        // La liste s'arrête à l'anneau : rien ne passe dessous.
        ScalingLazyColumn(state = state, contentPadding = padding, modifier = Modifier.fillMaxSize().padding(RING_ROOM).clip(CircleShape)) {
            item { InfinityGesture(if (calibrated) 1f else Calibration.progress(seen.size), Modifier.size(width = 84.dp, height = 46.dp)) }
            item {
                Text(
                    stringResource(
                        when {
                            calibrated -> R.string.qibla_calibrated
                            onCharger -> R.string.qibla_charger
                            step == CalibrationStep.WORKING -> R.string.qibla_working
                            step == CalibrationStep.MOVE -> R.string.qibla_keep_moving
                            else -> R.string.qibla_calibrate_how
                        },
                    ),
                    style = if (calibrated) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
                    color = if (calibrated) SeliColors.LevelGood else SeliColors.Sand,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(0.92f).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (calibrated) return@ScalingLazyColumn
            // La précision change sous les yeux pendant le geste ; TalkBack l'annonce à chaque palier.
            item {
                Text(
                    levelText(level),
                    style = MaterialTheme.typography.titleSmall,
                    color = levelColor(level),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (disturbed && !onCharger) item { Note(stringResource(R.string.qibla_disturbed) + ". " + stringResource(R.string.qibla_disturbed_how)) }
            if (hard) {
                if (!onCharger) item { Note(stringResource(R.string.qibla_hard), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                item {
                    FilledTonalButton(
                        onClick = {
                            hard = false
                            attempt++
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.onb_retry)) },
                    )
                }
            }
            item {
                FilledTonalButton(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.qibla_anyway)) },
                    secondaryLabel = when (level) {
                        CompassLevel.LOW -> R.string.qibla_low_note
                        CompassLevel.MEDIUM -> R.string.qibla_medium_note
                        else -> null
                    }?.let { note -> { Text(stringResource(note), maxLines = Int.MAX_VALUE) } },
                )
            }
        }
        LevelRing(level, calibrated, working = !calibrated && !onCharger && step == CalibrationStep.WORKING)
    }
}

/**
 * Vibration nette à la fin de la calibration (20/12). L'usage est déclaré : sans lui, Android prend une vibration de moins
 * d'une seconde pour un clic tactile, et la coupe avec les vibrations tactiles.
 */
private fun vibrateCalibrated(context: Context) {
    val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
    if (!vibrator.hasVibrator()) return
    vibrator.vibrate(
        VibrationEffect.createWaveform(Calibration.DONE_VIBRATION, -1),
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA),
    )
}

/** Place de l'anneau au bord de l'écran. */
private val RING_ROOM = 10.dp

/**
 * Anneau au bord de l'écran, en trois parts : faible, moyenne, bonne. [working] : la part suivante bat doucement, la montre se
 * recale. Décor : le niveau est écrit au centre.
 */
@Composable
private fun LevelRing(level: CompassLevel?, calibrated: Boolean, working: Boolean) {
    val color = if (calibrated) SeliColors.LevelGood else levelColor(level)
    val steps = if (calibrated) 3 else level?.steps ?: 0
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
        val w = 6.dp.toPx()
        val inset = w / 2 + 2.dp.toPx()
        val gap = 8f
        repeat(3) { i ->
            drawArc(
                color = when {
                    i < steps -> color
                    i == steps && beat != null -> lerp(SeliColors.NightHigh, SeliColors.Gold, beat.value)
                    else -> SeliColors.NightHigh
                },
                startAngle = -90f + i * 120f + gap / 2,
                sweepAngle = 120f - gap,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - 2 * inset, size.height - 2 * inset),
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
        val half = size.width / 2f - 5.dp.toPx()
        fun at(t: Float): Offset = Calibration.infinity(t).let { (x, y) -> Offset(size.width / 2f + x * half, size.height / 2f + y * half) }
        val path = Path().apply {
            moveTo(at(0f).x, at(0f).y)
            for (i in 1..96) at(i / 96f).let { lineTo(it.x, it.y) }
            close()
        }
        drawPath(path, SeliColors.Dim, style = Stroke(width = 3.dp.toPx()))
        val steps = (filled * 96).toInt()
        if (steps > 0) {
            val part = Path().apply {
                moveTo(at(0f).x, at(0f).y)
                for (i in 1..steps) at(i / 96f).let { lineTo(it.x, it.y) }
            }
            drawPath(part, SeliColors.Gold, style = Stroke(width = 3.dp.toPx() * 1.6f, cap = StrokeCap.Round))
        }
        drawCircle(SeliColors.GoldLight, radius = 5.dp.toPx(), center = at(turn))
    }
}

/** Champ magnétique perturbé : règle commune avec le téléphone ([Qibla.isDisturbed]). */
internal fun isDisturbed(measured: Float?, expected: Float, wasDisturbed: Boolean): Boolean =
    Qibla.isDisturbed(measured, expected, wasDisturbed)

/** [moves] : nombre de changements d'inclinaison nets ; il ne bouge plus quand la montre est immobile. */
private class CompassState(
    val available: Boolean,
    val heading: Double?,
    val accuracy: Int?,
    val fieldStrength: Float?,
    val posture: Int?,
    val moves: Int,
)

/** Cap de la montre par rapport au nord géographique, en degrés, lissé ; null tant qu'inconnu. */
@Composable
private fun rememberHeading(context: Context, declination: Float, journal: CompassJournal?): CompassState {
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
    var moves by remember { mutableIntStateOf(0) }

    // Capteurs actifs seulement quand l'écran est au premier plan (revue experte du 30/11 : économie de batterie).
    androidx.lifecycle.compose.LifecycleResumeEffect(manager, declination) {
        if (!available) return@LifecycleResumeEffect onPauseOrDispose { }
        val matrix = FloatArray(9)
        val onScreen = FloatArray(9)
        val orientation = FloatArray(3)
        var gravity: FloatArray? = null
        var field: FloatArray? = null
        var upNow: FloatArray? = null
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
                    Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> {
                        journal?.sample(event.timestamp / 1_000_000, accuracy, event.values, upNow)
                        return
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
                // Troisième ligne de la matrice : la direction du haut dans les axes du boîtier.
                posture = Calibration.posture(matrix[6], matrix[7], matrix[8])
                val up = floatArrayOf(matrix[6], matrix[7], matrix[8])
                upNow = up
                if (Calibration.moved(still, up)) {
                    still = up
                    moves++
                }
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
        // Test interne seulement : la mesure brute et la correction du système.
        if (journal != null) {
            journal.note("ouverture, Seli ${BuildConfig.VERSION_NAME}")
            manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED)
                ?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
        onPauseOrDispose {
            manager.unregisterListener(listener)
            journal?.note("fermeture")
            journal?.flush()
        }
    }
    val shown = if (BuildConfig.DEBUG) trialAccuracy ?: accuracy else accuracy
    return CompassState(available, heading, shown, strength, posture, moves)
}

/** Montre en charge, suivi en direct : elle quitte son chargeur pendant la calibration. */
@Composable
private fun plugged(): Boolean {
    val context = LocalContext.current
    var plugged by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        fun read(i: Intent?) {
            plugged = (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = read(i)
        }
        read(context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        onDispose { context.unregisterReceiver(receiver) }
    }
    return plugged
}

/** Axes du boîtier qui vont vers la droite et vers le haut de l'écran, selon la rotation de l'affichage. */
internal fun screenAxes(rotation: Int): Pair<Int, Int> = when (rotation) {
    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
}

/** Lissage circulaire (évite le saut 359° → 0°), commun avec le téléphone. */
private fun smooth(previous: Double?, next: Double): Double = Qibla.smoothHeading(previous, next)
