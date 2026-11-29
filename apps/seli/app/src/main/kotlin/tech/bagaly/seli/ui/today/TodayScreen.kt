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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Tone
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.theme.SeliColors
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Aperçu « Aujourd'hui » de J1 : sert à vérifier le calcul sur l'émulateur. L'écran complet
 * (compte à rebours, 7 jours, Qibla, réglages) arrive au jalon J2.
 */
@Composable
fun TodayScreen(settings: SeliSettings, onChangePlace: () -> Unit) {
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
    val snapshot = remember(settings, now) { SeliDay.snapshot(now, settings) }
    val place = settings.place

    ListScreen {
        item { ListHeader { Text(place?.name ?: "", maxLines = 1) } }
        if (snapshot == null) {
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
                    )
                }
            }
            item {
                val next = snapshot.next
                Text(
                    text = stringResource(R.string.today_next, labels.prayer(next), labels.time(next.time, place!!.zoneId)) +
                        "\n" + stringResource(R.string.in_time, labels.duration(Duration.between(now, next.instant))),
                    color = SeliColors.GoldLight,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            val friday = snapshot.date.dayOfWeek == java.time.DayOfWeek.FRIDAY
            PrayerKind.entries.forEach { kind ->
                item {
                    val time = snapshot.today[kind]
                    val isNext = snapshot.next.kind == kind && snapshot.next.date == snapshot.date
                    val past = time.instant <= now
                    val color = when {
                        isNext -> SeliColors.GoldLight
                        past -> SeliColors.Dim
                        else -> SeliColors.Sand
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                labels.prayer(kind, friday),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = color,
                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                            )
                            // « Chourouq (fin du Fajr) » : ce n'est pas une prière (cahier 4.4).
                            if (kind == PrayerKind.SUNRISE) {
                                Text(
                                    stringResource(R.string.prayer_sunrise_detail),
                                    color = SeliColors.Dim,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            labels.time(time, place!!.zoneId),
                            softWrap = false,
                            color = color,
                            fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
            if (snapshot.today.times.values.any { it.approximate }) {
                item { Note(stringResource(R.string.approx_note)) }
            }
        }
        item {
            FilledTonalButton(
                onClick = onChangePlace,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.today_change_place)) },
            )
        }
    }
}
