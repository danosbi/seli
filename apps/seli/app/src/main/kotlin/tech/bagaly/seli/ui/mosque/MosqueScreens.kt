package tech.bagaly.seli.ui.mosque

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.DatePickerDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerDefaults
import androidx.wear.compose.material3.TimePickerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.mosque.FitWarning
import tech.bagaly.seli.core.mosque.MosqueDay
import tech.bagaly.seli.core.mosque.MosqueFit
import tech.bagaly.seli.core.mosque.MosqueFitResult
import tech.bagaly.seli.core.mosque.MosquePlan
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.rememberPhoneAppDisplay
import tech.bagaly.seli.ui.SettingRow
import tech.bagaly.seli.ui.SwitchRow
import tech.bagaly.seli.ui.theme.SeliColors
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * « Caler sur ma mosquée » (décision du 12/12) : l'utilisateur recopie les heures d'adhan d'un ou deux jours de sa
 * mosquée, Seli cherche le calcul qui les reproduit ([MosqueFit]) et propose de l'appliquer.
 *
 * L'état vit le temps du parcours (saisie → heure → résultat), lié à l'écran de saisie.
 */
class MosqueViewModel : ViewModel() {
    /** Les jours saisis (un ou deux), pré-remplis avec les heures de Seli. */
    var days by mutableStateOf<List<MosqueDay>>(emptyList())
        private set

    /** Résultat du dernier calcul ; null tant qu'il n'est pas fait ou après une modification. */
    var outcome by mutableStateOf<Outcome?>(null)
        private set

    /** Le calcul (quelques centaines de calculs d'une journée) tourne hors du fil de l'interface. */
    sealed interface Outcome {
        data object Computing : Outcome
        data class Done(val result: MosqueFitResult?) : Outcome
    }

    fun start(settings: SeliSettings, today: LocalDate) {
        if (days.isNotEmpty()) return
        prefill(settings, today)?.let { days = listOf(it) }
    }

    /** La deuxième date ([MosquePlan.usefulDates]), tout de suite, pour qui a déjà le calendrier de l'année. */
    fun addSecondDay(settings: SeliSettings, date: LocalDate) {
        if (days.size != 1) return
        prefill(settings, date)?.let { days = days + it; outcome = null }
    }

    /** Heures recopiées par l'utilisateur : gardées si la date est corrigée après coup. */
    private val edited = mutableSetOf<Pair<Int, PrayerKind>>()

    fun setDate(settings: SeliSettings, index: Int, date: LocalDate) {
        val old = days.getOrNull(index) ?: return
        if (old.date == date) return
        val day = prefill(settings, date) ?: return
        val typed = old.times.filterKeys { index to it in edited }
        days = days.toMutableList().also { it[index] = day.copy(times = day.times + typed) }
        outcome = null
    }

    fun set(index: Int, kind: PrayerKind, time: LocalTime) {
        val day = days.getOrNull(index) ?: return
        days = days.toMutableList().also { it[index] = day.copy(times = day.times + (kind to time.truncatedTo(ChronoUnit.MINUTES))) }
        edited += index to kind
        outcome = null
    }

    /** Rappel de la deuxième date, posé avec « Appliquer » ; on peut le refuser ici ou le couper dans les Réglages. */
    var remind by mutableStateOf(true)

    /** Tenir compte de la journée recopiée au calage précédent ([MosquePlan.kept]). */
    var useKept by mutableStateOf(true)
        private set

    fun keep(on: Boolean) {
        useKept = on
        outcome = null
    }

    /** La journée gardée qui complète celle saisie ; null s'il y en a déjà deux. */
    fun kept(settings: SeliSettings): MosqueDay? = days.singleOrNull()?.let { MosquePlan.kept(settings, it.date) }

    /** Les journées qui servent au calcul. */
    fun inputs(settings: SeliSettings): List<MosqueDay> = days + listOfNotNull(kept(settings).takeIf { useKept })

    fun fit(settings: SeliSettings) {
        val place = settings.place ?: return
        if (outcome != null) return
        val input = inputs(settings)
        outcome = Outcome.Computing
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { MosqueFit.fit(place, input, settings.calc) }
            // Saisie modifiée pendant le calcul : ce résultat ne vaut plus.
            if (inputs(settings) == input) outcome = Outcome.Done(result)
        }
    }

    private fun prefill(settings: SeliSettings, date: LocalDate): MosqueDay? {
        val place = settings.place ?: return null
        // Les heures calculées sans l'heure de la Joumou'a : la mosquée affiche aussi le Dhohr le vendredi.
        val day = PrayerCalculator.compute(date, place, settings.calc) ?: return null
        return MosqueDay(date, PrayerKind.entries.associateWith { day[it].instant.atZone(place.zoneId).toLocalTime().truncatedTo(ChronoUnit.MINUTES) })
    }
}

/** Saisie : la date (aujourd'hui par défaut, 16/12), les six heures de chaque jour, puis « Trouver le calcul ». */
@Composable
fun MosqueScreen(vm: MosqueViewModel, settings: SeliSettings, onDate: (Int) -> Unit, onTime: (Int, PrayerKind) -> Unit, onFind: () -> Unit) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    LaunchedEffect(Unit) { settings.place?.let { vm.start(settings, LocalDate.now(it.zoneId)) } }
    // Une phrase sans bouton sur l'import du calendrier de l'année (PhoneAppRule.Place.MOSQUE, décision du 14/12).
    val phone = rememberPhoneAppDisplay(tech.bagaly.seli.core.sync.PhoneAppRule.Place.MOSQUE)
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.mosque_title), textAlign = TextAlign.Center) } }
        item { Note(stringResource(R.string.mosque_intro)) }
        // Le calendrier de l'année, importé par l'appli du téléphone, évite de recopier les heures (décision du 13/12).
        when (phone) {
            tech.bagaly.seli.core.sync.PhoneAppRule.Display.INSTALLED -> item { Note(stringResource(R.string.mosque_timetable_installed)) }
            tech.bagaly.seli.core.sync.PhoneAppRule.Display.PROPOSE -> item { Note(stringResource(R.string.mosque_timetable_phone)) }
            else -> Unit
        }
        val today = settings.place?.let { LocalDate.now(it.zoneId) }
        vm.days.forEachIndexed { index, day ->
            item { ListHeader { Text(stringResource(if (index == 0) R.string.mosque_date_question else R.string.mosque_second_date), textAlign = TextAlign.Center) } }
            item { SettingRow(if (day.date == today) stringResource(R.string.week_today) else labels.longDate(day.date), if (day.date == today) labels.longDate(day.date) else stringResource(R.string.mosque_date_change)) { onDate(index) } }
            PrayerKind.entries.forEach { kind ->
                item { SettingRow(labels.prayer(kind), day.times[kind]?.let(labels::clock)) { onTime(index, kind) } }
            }
        }
        // Journée du calage précédent, à l'autre saison : les deux ensemble donnent un calcul plus juste.
        vm.kept(settings)?.let { kept ->
            item {
                SwitchRow(stringResource(R.string.mosque_with_kept, labels.dayMonth(kept.date)), vm.useKept, vm::keep, detail = stringResource(R.string.mosque_with_kept_detail))
            }
        }
        item { Note(stringResource(R.string.mosque_prefilled)) }
        item {
            Button(onClick = onFind, modifier = Modifier.fillMaxWidth(), enabled = vm.days.isNotEmpty()) {
                Text(stringResource(R.string.mosque_find))
            }
        }
        if (vm.days.any { it.date.dayOfWeek == java.time.DayOfWeek.FRIDAY }) item { Note(stringResource(R.string.mosque_friday_note)) }
    }
}

/** Choix de la date, un an en arrière ou en avant ; l'ordre jour / mois suit la langue. */
@Composable
fun MosqueDateScreen(vm: MosqueViewModel, settings: SeliSettings, index: Int, done: () -> Unit) {
    val today = remember { settings.place?.let { LocalDate.now(it.zoneId) } ?: LocalDate.now() }
    val initial = remember { vm.days.getOrNull(index)?.date ?: today }
    ScreenScaffold(timeText = {}) {
        DatePicker(
            initialDate = initial,
            onDatePicked = { vm.setDate(settings, index, it); done() },
            minValidDate = minOf(initial, today.minusYears(1)),
            maxValidDate = maxOf(initial, today.plusYears(1)),
            colors = DatePickerDefaults.datePickerColors(inactivePickerContentColor = SeliColors.Gray),
        )
    }
}

/** Choix d'une heure, au format 12 ou 24 h de la montre. */
@Composable
fun MosqueTimeScreen(vm: MosqueViewModel, index: Int, kind: PrayerKind, done: () -> Unit) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val initial = remember { vm.days.getOrNull(index)?.times?.get(kind) ?: LocalTime.NOON }
    ScreenScaffold(timeText = {}) {
        TimePicker(
            initialTime = initial,
            onTimePicked = { vm.set(index, kind, it); done() },
            colors = TimePickerDefaults.timePickerColors(unselectedPickerContentColor = SeliColors.Gray),
            timePickerType = if (labels.is24Hour()) TimePickerType.HoursMinutes24H else TimePickerType.HoursMinutesAmPm12H,
        )
    }
}

/** Résultat : le calcul trouvé, ce qu'il change, l'écart restant et les doutes ; « Appliquer » ou un deuxième jour. */
@Composable
fun MosqueResultScreen(
    vm: MosqueViewModel,
    settings: SeliSettings,
    onApply: (MosqueFitResult) -> Unit,
    onAddDay: (LocalDate) -> Unit,
) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val today = remember { settings.place?.let { LocalDate.now(it.zoneId) } ?: LocalDate.now() }
    LaunchedEffect(vm.days, vm.useKept) { vm.fit(settings) }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.mosque_result_title), textAlign = TextAlign.Center) } }
        when (val o = vm.outcome) {
            null, MosqueViewModel.Outcome.Computing -> item { CircularProgressIndicator() }
            is MosqueViewModel.Outcome.Done -> {
                val r = o.result
                if (r == null) {
                    item { Note(stringResource(R.string.mosque_none)) }
                } else {
                    item {
                        Text(
                            methodLabel(r, labels),
                            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    resultLines(r, labels, context).forEach { line -> item { Note(line) } }
                    r.warnings.forEach { w -> item { Note(warning(w, labels, context), Modifier) } }
                    // Une seule date : elle suffit. La prochaine date utile, facultative, avec un rappel (16/12).
                    val useful = vm.inputs(settings).singleOrNull()?.let { MosquePlan.usefulDates(it.date, today) }.orEmpty()
                    val next = useful.lastOrNull()
                    if (next != null && next > today) item {
                        SwitchRow(
                            stringResource(R.string.mosque_remind, labels.dayMonth(next)), vm.remind, { vm.remind = it },
                            detail = stringResource(R.string.mosque_remind_detail, labels.dayMonth(next)),
                        )
                    }
                    item {
                        Button(onClick = { onApply(r) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.mosque_apply)) }
                    }
                    if (next != null) {
                        item { Note(stringResource(R.string.mosque_add_day_why, labels.dayMonth(next))) }
                        item { Note(stringResource(R.string.mosque_add_day_year)) }
                        // L'année passée ou la prochaine, selon le calendrier qu'on a (demande du 16/12 au soir).
                        useful.forEach { date ->
                            item {
                                FilledTonalButton(onClick = { onAddDay(date) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.mosque_add_day, labels.dayMonthYear(date)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** La méthode trouvée, ou « Personnalisée · Fajr 16° · Icha 15° » si aucune méthode connue ne s'en approche. */
internal fun methodLabel(r: MosqueFitResult, labels: Labels): String {
    val c = r.settings
    return if (c.method == Method.CUSTOM) labels.methodName(Method.CUSTOM) + " · " + labels.methodDetail(Method.CUSTOM, c.customFajrAngle, c.customIshaAngle)
    else labels.methodName(c.method)
}

/** Ce que le calage règle, en plus de la méthode : Asr, intervalles, ajustements, écart restant. */
internal fun resultLines(r: MosqueFitResult, labels: Labels, context: android.content.Context): List<String> {
    val c = r.settings
    val asr = context.getString(if (c.asr == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.asr_standard)
    return listOfNotNull(
        context.getString(R.string.mosque_asr, asr),
        c.fajrBeforeSunrise?.let { context.getString(R.string.mosque_fajr_interval, it) },
        c.ishaAfterMaghrib?.let { context.getString(R.string.mosque_isha_interval, it) },
        labels.adjustSummary(c.adjustments).takeIf { it.isNotEmpty() }?.let { context.getString(R.string.mosque_adjust, it) },
        if (r.maxGap == 0) context.getString(R.string.mosque_gap_none) else context.getString(R.string.mosque_gap, r.maxGap),
    )
}

internal fun warning(w: FitWarning, labels: Labels, context: android.content.Context): String = when (w) {
    is FitWarning.SunriseGap -> context.getString(R.string.mosque_warn_sunrise, w.minutes)
    is FitWarning.LikelyIqama -> context.getString(R.string.mosque_warn_iqama, labels.prayer(w.prayer), w.minutes)
    is FitWarning.PoorFit -> context.getString(R.string.mosque_warn_poor, w.minutes)
}
