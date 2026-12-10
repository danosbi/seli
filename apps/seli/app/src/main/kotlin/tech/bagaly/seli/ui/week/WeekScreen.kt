package tech.bagaly.seli.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.day.WeekDay
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.spokenAs
import tech.bagaly.seli.ui.theme.SeliColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Tableau « 7 jours » (cahier 10, écran 3) : une carte par jour, les six heures sur deux colonnes (recette du 04/12 au
 * soir, point 11 : en trois colonnes, les noms étaient coupés), une prière par ligne en texte agrandi.
 */
@Composable
fun WeekScreen(settings: SeliSettings) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val zone = settings.place?.zoneId ?: ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val days = remember(settings, today) { SeliTimeline.week(today, settings) }
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }

    ListScreen {
        item { ListHeader { Text(stringResource(R.string.week_title)) } }
        days.forEach { day ->
            item { DayCard(day, day.date == today, labels, settings, zone, dateFormat) }
        }
        if (days.any { d -> d.times?.times?.values?.any { it.approximate } == true }) {
            item { Note(stringResource(R.string.approx_note)) }
        }
    }
}

@Composable
private fun DayCard(day: WeekDay, isToday: Boolean, labels: Labels, settings: SeliSettings, zone: ZoneId, dateFormat: DateTimeFormatter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isToday) SeliColors.Green else SeliColors.NightHigh, RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val title = if (isToday) stringResource(R.string.week_today) else dateFormat.format(day.date)
        // TalkBack : le jour et sa date hégirienne en une annonce, et un titre (on passe d'un jour à l'autre) (BC103).
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, modifier = Modifier.spokenAs(title, if (isToday) title else labels.dayDate(day.date)), style = MaterialTheme.typography.labelMedium, color = SeliColors.Sand)
            // Même forme que le cadran, les complications et la tuile (« Joumada II », point 12 du 04/12 au soir).
            day.hijri?.let { Text(labels.hijri(it), style = MaterialTheme.typography.bodySmall, color = if (isToday) SeliColors.Sand else SeliColors.Gray /* Gray sur Green : 4,3:1 (BC17) */, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
        }
        val times = day.times
        if (times == null) {
            Note(stringResource(R.string.today_polar))
            return@Column
        }
        if (settings.ramadanMode == RamadanMode.AUTO && day.hijri?.month == HijriDate.RAMADAN) {
            val fajr = times[PrayerKind.FAJR]
            val imsak = PrayerTime(fajr.instant.minusSeconds(settings.safeImsakMinutes * 60L), fajr.approximate)
            // Marge d'imsak à 0 : la colonne s'appelle « Fajr » (cahier 6.2, revue du 02/12).
            val fasting = stringResource(
                if (settings.safeImsakMinutes == 0) R.string.week_ramadan_fajr else R.string.week_ramadan,
                labels.time(imsak, zone), labels.time(times[PrayerKind.MAGHRIB], zone),
            )
            Text(
                fasting,
                modifier = Modifier.spokenAs(fasting, labels.spokenText(fasting)),
                style = MaterialTheme.typography.bodySmall,
                color = SeliColors.GoldLight,
                textAlign = TextAlign.Center,
            )
        }
        val friday = day.date.dayOfWeek == DayOfWeek.FRIDAY
        // Texte agrandi : une ligne par prière, le nom à gauche, l'heure à droite (les noms étaient coupés,
        // « Chou… », et l'heure en 12 h débordait ; revue du 02/12).
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= LARGE_FONT_SCALE) {
            PrayerKind.entries.forEach { kind ->
                Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                    Text(labels.prayer(kind, friday), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = SeliColors.Sand.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val time = labels.time(times[kind], zone)
                    Text(time, modifier = Modifier.spokenAs(time, labels.spoken(time)), style = MaterialTheme.typography.labelSmall, color = SeliColors.Sand, maxLines = 1, softWrap = false)
                }
            }
            return@Column
        }
        // Deux colonnes, dans l'ordre de la journée : Fajr · Chourouq, Dhohr · Asr, Maghrib · Icha.
        // TalkBack : nom et heure forment un seul élément, « Fajr 07:20 » (BC101, décision du 09/12 au soir) ; séparés,
        // ils étaient lus ligne par ligne (« Fajr », « Chourouq », puis les heures).
        PrayerKind.entries.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { kind ->
                    Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(labels.prayer(kind, friday), style = MaterialTheme.typography.labelSmall, color = SeliColors.Sand.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val time = labels.time(times[kind], zone)
                        Text(time, modifier = Modifier.spokenAs(time, labels.spoken(time)), style = MaterialTheme.typography.labelSmall, color = SeliColors.Sand, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** À partir de cette taille de texte, les cartes listent une prière par ligne. */
private const val LARGE_FONT_SCALE = 1.15f
