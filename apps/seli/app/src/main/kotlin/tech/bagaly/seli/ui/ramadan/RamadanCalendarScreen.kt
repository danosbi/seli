package tech.bagaly.seli.ui.ramadan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.spokenAs
import tech.bagaly.seli.ui.theme.SeliColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Calendrier du Ramadan (cahier 2 : « Idem + calendrier du Ramadan ») : chaque jour de jeûne avec l'imsak
 * et l'iftar. Le mois suit la date hégirienne de l'appli (décalage et observation locale compris).
 */
@Composable
fun RamadanCalendarScreen(settings: SeliSettings, date: LocalDate? = null) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val zone = settings.place?.zoneId ?: return
    // [date] : jour courant imposé (tests) ; sinon aujourd'hui au lieu.
    val today = date ?: LocalDate.now(zone)
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    val days = remember(settings, today) {
        // Premier jour du Ramadan en cours ou à venir, puis tous les jours du mois.
        val start = (-31L..60L).map { today.plusDays(it) }.firstOrNull { d ->
            settings.hijriOf(d)?.let { it.month == HijriDate.RAMADAN && it.day == 1 } == true &&
                !d.isBefore(today.minusDays(30))
        } ?: return@remember emptyList()
        SeliTimeline.week(start, settings, days = 31).filter { settings.hijriOf(it.date)?.month == HijriDate.RAMADAN }
    }
    val margin = settings.safeImsakMinutes

    ListScreen {
        item { ListHeader { Text(stringResource(R.string.menu_ramadan_calendar)) } }
        days.forEach { day ->
            item {
                val times = day.times
                val isToday = day.date == today
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isToday) SeliColors.Green else SeliColors.NightHigh, RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        // TalkBack : une annonce par jour (BC103).
                        .semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val n = settings.hijriOf(day.date)?.day ?: 0
                    val number = stringResource(R.string.ramadan_day, n)
                    Text(number, modifier = Modifier.spokenAs(number, labels.spokenText(number)), style = MaterialTheme.typography.labelMedium, color = SeliColors.GoldLight)
                    val date = dateFormat.format(day.date)
                    Text(date, modifier = Modifier.spokenAs(date, labels.dayDate(day.date)), style = MaterialTheme.typography.bodySmall, color = if (isToday) SeliColors.Sand else SeliColors.Gray /* Gray sur Green : 4,3:1 (BC17) */)
                    if (times != null) {
                        val fajr = times[PrayerKind.FAJR]
                        val imsak = PrayerTime(fajr.instant.minusSeconds(margin * 60L), fajr.approximate)
                        val row = stringResource(
                            if (margin == 0) R.string.week_ramadan_fajr else R.string.ramadan_calendar_row,
                            labels.time(imsak, zone), labels.time(times[PrayerKind.MAGHRIB], zone),
                        )
                        Text(
                            row,
                            modifier = Modifier.spokenAs(row, labels.spokenText(row)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SeliColors.Sand,
                        )
                    }
                }
            }
        }
        if (days.isNotEmpty()) item { Note(stringResource(R.string.imsak_hint_short)) }
    }
}
