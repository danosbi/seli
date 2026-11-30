package tech.bagaly.seli.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.eve.EveAnswer
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.eve.EveTopic
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Tone
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.theme.SeliColors
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Écran « Aujourd'hui » (cahier 10, écran 2) : prochaine prière en grand + compte à rebours, date
 * hégirienne et pastille, contenu Ramadan (cahier 6.2), les six horaires du jour, puis le menu.
 */
@Composable
fun TodayScreen(
    settings: SeliSettings,
    onWeek: () -> Unit,
    onQibla: () -> Unit,
    onSettings: () -> Unit,
    onFaceHelp: () -> Unit = {},
    onRamadanCalendar: () -> Unit = {},
    onEveAnswer: (java.time.LocalDate, EveAnswer) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        // Rafraîchi chaque minute, seulement tant que l'écran est affiché.
        while (true) {
            val next = Instant.now().truncatedTo(ChronoUnit.MINUTES).plusSeconds(60)
            delay(Duration.between(Instant.now(), next).toMillis().coerceAtLeast(1_000))
            now = Instant.now()
        }
    }
    // Au retour dans l'appli (après avoir relié le cadran, par exemple), tout est recalculé tout de suite.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        now = Instant.now()
        onPauseOrDispose { }
    }
    val snapshot = remember(settings, now) { SeliDay.snapshot(now, settings) }
    // Cadran Seli installé avant l'appli : il n'affiche pas les prières tant qu'on ne l'a pas relié (J3).
    val faceHelp = remember(now) { tech.bagaly.seli.surfaces.FaceLink.needsHelp(context) }
    val zone = settings.place?.zoneId
    val eve = remember(settings, now) { EveQuestion.pending(now, settings) }
    // Calendrier du Ramadan : pendant le mois et dans les deux semaines qui le précèdent.
    val showRamadanCalendar = remember(snapshot) {
        settings.ramadanMode == tech.bagaly.seli.core.settings.RamadanMode.AUTO && snapshot?.date?.let { d ->
            (0L..14L).any { settings.hijriOf(d.plusDays(it))?.month == tech.bagaly.seli.core.hijri.HijriDate.RAMADAN }
        } == true
    }

    ListScreen {
        item { ListHeader { Text(settings.place?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        eve?.let { e ->
            // Question de la veille (cahier 6.1) : aussi dans la notification, répondre ici suffit.
            item {
                Text(
                    stringResource(if (e.topic == EveTopic.RAMADAN) R.string.eve_q_ramadan else R.string.eve_q_eid),
                    style = MaterialTheme.typography.titleSmall,
                    color = SeliColors.GoldLight,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val answers = buildList {
                add(EveAnswer.TOMORROW to R.string.eve_yes)
                add(EveAnswer.DAY_AFTER to R.string.eve_day_after)
                if (e.topic == EveTopic.RAMADAN) add(EveAnswer.TODAY to R.string.eve_today)
                add(EveAnswer.NOT_YET to R.string.eve_not_yet)
            }
            answers.forEach { (answer, label) ->
                item {
                    FilledTonalButton(
                        onClick = { onEveAnswer(e.date, answer) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        }
        if (faceHelp) {
            item {
                FilledTonalButton(
                    onClick = onFaceHelp,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.face_help_title)) },
                    secondaryLabel = { Text(stringResource(R.string.face_help_card)) },
                )
            }
        }
        if (snapshot == null || zone == null) {
            item { Note(stringResource(R.string.today_polar)) }
        } else {
            snapshot.hijri?.let { item { Note(labels.hijri(it)) } }
            snapshot.badge?.let { badge ->
                item {
                    Text(
                        text = labels.badge(badge),
                        color = when (badge.tone) {
                            Tone.GOLD -> SeliColors.GoldLight
                            Tone.NEUTRAL -> SeliColors.Sand
                            Tone.GRAY -> SeliColors.Gray
                        },
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val primary = Surface.of(snapshot).primary
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "${labels.moment(primary)} ${labels.time(primary, zone)}",
                        color = SeliColors.GoldLight,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                    )
                    Text(
                        stringResource(R.string.in_time, labels.duration(Duration.between(now, primary.instant))),
                        color = SeliColors.Sand,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            snapshot.ramadan?.let { r ->
                // « Fin du suhoor : Fajr hh:mm » : le jeûne commence au Fajr ; l'imsak n'est qu'une marge.
                item {
                    val fajr = stringResource(R.string.prayer_fajr) + " " + labels.time(PrayerTime(r.fajr, r.fajrApproximate), zone)
                    Note(stringResource(R.string.label_value, stringResource(R.string.suhoor_end), fajr))
                }
                if (r.imsakMinutes > 0) {
                    item {
                        val imsak = labels.time(PrayerTime(r.imsak, r.fajrApproximate), zone)
                        Note(stringResource(R.string.label_value, stringResource(R.string.imsak), imsak))
                    }
                }
                item { Note(stringResource(R.string.label_value, stringResource(R.string.iftar), labels.time(PrayerTime(r.iftar), zone))) }
                if (settings.place?.countryCode == "FR") {
                    item { Note(stringResource(R.string.ramadan_france_note)) }
                }
            }
            val friday = snapshot.date.dayOfWeek == DayOfWeek.FRIDAY
            PrayerKind.entries.forEach { kind ->
                item {
                    val time = snapshot.today[kind]
                    val isNext = snapshot.next.kind == kind && snapshot.next.date == snapshot.date
                    PrayerRow(
                        name = labels.prayer(kind, friday),
                        detail = if (kind == PrayerKind.SUNRISE) stringResource(R.string.prayer_sunrise_detail) else null,
                        time = labels.time(time, zone),
                        color = when {
                            isNext -> SeliColors.GoldLight
                            time.instant <= now -> SeliColors.Dim
                            else -> SeliColors.Sand
                        },
                        bold = isNext,
                    )
                }
            }
            if (snapshot.today.times.values.any { it.approximate }) {
                item { Note(stringResource(R.string.approx_note)) }
            }
        }
        if (showRamadanCalendar) item { MenuButton(stringResource(R.string.menu_ramadan_calendar), onRamadanCalendar) }
        item { MenuButton(stringResource(R.string.menu_week), onWeek) }
        item { MenuButton(stringResource(R.string.menu_qibla), onQibla) }
        item { MenuButton(stringResource(R.string.menu_settings), onSettings) }
    }
}

/** Une ligne « nom … heure » ; [detail] sous le nom (« fin du Fajr » pour le Chourouq, cahier 4.4). */
@Composable
fun PrayerRow(name: String, detail: String?, time: String, color: Color, bold: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = color,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            )
            if (detail != null) {
                Text(detail, color = SeliColors.Dim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(time, softWrap = false, color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun MenuButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), label = { Text(label) })
}

/** Comment relier le cadran Seli à l'appli quand il a été installé avant elle. */
@Composable
fun FaceHelpScreen() {
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.face_help_title), textAlign = TextAlign.Center) } }
        item { Note(stringResource(R.string.face_help_why)) }
        item { Text(stringResource(R.string.face_help_simple), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        item { Note(stringResource(R.string.face_help_manual)) }
    }
}
