package tech.bagaly.seli.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.mosque.MosqueDay
import tech.bagaly.seli.core.mosque.MosqueFit
import tech.bagaly.seli.core.mosque.MosqueFitResult
import tech.bagaly.seli.core.mosque.MosquePlan
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.phone.PhoneLabels
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.ui.theme.SeliColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** « Caler sur ma mosquée » : une journée recopiée, ou le calendrier de l'année (maquettes « Ma mosquée »). */
@Composable
fun MosqueScreen(
    settings: SeliSettings?,
    canSend: Boolean,
    sending: Boolean,
    apply: ((SeliSettings) -> SeliSettings, () -> Unit) -> Unit,
    timetable: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var yearly by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenTitle(stringResource(R.string.mosque_title))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SeliColors.NightHigh).padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(false to R.string.mosque_tab_day, true to R.string.mosque_tab_year).forEach { (value, label) ->
                val selected = yearly == value
                Text(
                    stringResource(label),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) SeliColors.Green else SeliColors.NightHigh)
                        .selectable(selected = selected, role = Role.Tab) { yearly = value }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 12.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) SeliColors.Sand else SeliColors.Gray,
                )
            }
        }
        when {
            settings == null -> Note(stringResource(R.string.watch_needed))
            settings.place == null -> Note(stringResource(R.string.mosque_no_place))
            yearly -> timetable()
            else -> MosqueDayContent(settings, canSend, sending, apply)
        }
    }
}

/** Saisie d'une ou deux journées, puis calcul le plus proche ([MosqueFit]), comme sur la montre. */
class MosqueDayViewModel : ViewModel() {
    var days by mutableStateOf<List<MosqueDay>>(emptyList())
        private set

    var computing by mutableStateOf(false)
        private set

    /** Résultat du dernier calcul (null : aucun calcul ne convient) ; [done] faux tant qu'il n'est pas fait. */
    var result by mutableStateOf<MosqueFitResult?>(null)
        private set
    var done by mutableStateOf(false)
        private set

    var sent by mutableStateOf(false)
        private set

    /** Lieu des journées saisies : un autre lieu les remet à zéro (revue du 12/12). */
    private var place: tech.bagaly.seli.core.geo.Place? = null

    /**
     * Calcul des horaires pré-remplis, et vrai dès qu'un horaire a été recopié : un calcul changé ailleurs (calage
     * envoyé depuis le calendrier, Réglages, la montre) refait le pré-remplissage tant que rien n'a été recopié ; sinon
     * la page gardait les anciens horaires sous « Pré-rempli avec les horaires de Seli » (essai réel du 15/12).
     */
    private var prefilledWith: tech.bagaly.seli.core.calc.CalcSettings? = null
    /** Heures recopiées : gardées si la date est corrigée après coup. */
    private val edited = mutableSetOf<Pair<Int, PrayerKind>>()

    /** Rappel de la deuxième date sur la montre, envoyé avec le calcul ; on peut le refuser ici ou le couper dans Réglages. */
    var remind by mutableStateOf(true)

    /** Tenir compte de la journée recopiée au calage précédent ([MosquePlan.kept]). */
    var useKept by mutableStateOf(true)
        private set

    fun keep(on: Boolean) {
        useKept = on
        reset()
    }

    /** La journée gardée qui complète celle saisie ; null s'il y en a déjà deux. */
    fun kept(settings: SeliSettings): MosqueDay? = days.singleOrNull()?.let { MosquePlan.kept(settings, it.date) }

    /** Les journées qui servent au calcul. */
    fun inputs(settings: SeliSettings): List<MosqueDay> = days + listOfNotNull(kept(settings).takeIf { useKept })

    fun start(settings: SeliSettings, today: LocalDate) {
        if (settings.place != place) {
            place = settings.place
            days = emptyList()
            edited.clear()
            reset()
        } else if (edited.isEmpty() && days.isNotEmpty() && settings.calc != prefilledWith) {
            days = days.mapNotNull { prefill(settings, it.date) }
            prefilledWith = settings.calc
            reset()
        }
        if (days.isEmpty()) {
            prefill(settings, today)?.let { days = listOf(it) }
            prefilledWith = settings.calc
        }
    }

    fun setDate(settings: SeliSettings, index: Int, date: LocalDate) {
        val old = days.getOrNull(index) ?: return
        if (old.date == date) return
        val day = prefill(settings, date) ?: return
        val typed = old.times.filterKeys { index to it in edited }
        days = days.toMutableList().also { it[index] = day.copy(times = day.times + typed) }
        reset()
    }

    fun set(index: Int, kind: PrayerKind, time: LocalTime) {
        val day = days.getOrNull(index) ?: return
        days = days.toMutableList().also { it[index] = day.copy(times = day.times + (kind to time.truncatedTo(ChronoUnit.MINUTES))) }
        edited += index to kind
        reset()
    }

    /** La deuxième date ([MosquePlan.usefulDates]), tout de suite, pour qui a déjà le calendrier de l'année. */
    fun addSecondDay(settings: SeliSettings, date: LocalDate) {
        if (days.size != 1) return
        prefill(settings, date)?.let { days = days + it }
        reset()
    }

    fun removeDay(index: Int) {
        if (days.size < 2) return
        days = days.filterIndexed { i, _ -> i != index }
        val left = edited.filter { it.first != index }.map { (i, k) -> (if (i > index) i - 1 else i) to k }
        edited.clear()
        edited += left
        reset()
    }

    fun fit(settings: SeliSettings) {
        val place = settings.place ?: return
        val input = inputs(settings)
        computing = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.Default) { MosqueFit.fit(place, input, settings.calc) }
            if (inputs(settings) == input) {
                result = r
                done = true
            }
            computing = false
        }
    }

    fun markSent() {
        sent = true
    }

    private fun reset() {
        done = false
        result = null
        sent = false
    }

    private fun prefill(settings: SeliSettings, date: LocalDate): MosqueDay? {
        val place = settings.place ?: return null
        // Sans l'heure de la Joumou'a : la mosquée affiche aussi le Dhohr le vendredi.
        val day = PrayerCalculator.compute(date, place, settings.calc) ?: return null
        return MosqueDay(date, PrayerKind.entries.associateWith { day[it].instant.atZone(place.zoneId).toLocalTime().truncatedTo(ChronoUnit.MINUTES) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.MosqueDayContent(settings: SeliSettings, canSend: Boolean, sending: Boolean, apply: ((SeliSettings) -> SeliSettings, () -> Unit) -> Unit) {
    val vm: MosqueDayViewModel = viewModel()
    val context = LocalContext.current
    val labels = remember(context) { PhoneLabels(context) }
    val place = settings.place ?: return
    androidx.compose.runtime.LaunchedEffect(place, settings.calc) { vm.start(settings, Instant.now().atZone(place.zoneId).toLocalDate()) }
    // Dialogues gardés en tournant l'écran : case éditée codée « jour × 10 + prière ».
    var editingCode by rememberSaveable { mutableStateOf<Int?>(null) }
    val editing: Pair<Int, PrayerKind>? = editingCode?.let { it / 10 to PrayerKind.entries[it % 10] }
    var dateOf by rememberSaveable { mutableStateOf<Int?>(null) }

    val today = Instant.now().atZone(place.zoneId).toLocalDate()
    Note(stringResource(R.string.mosque_intro))
    vm.days.forEachIndexed { index, day ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // La date, sans jamais l'imposer : aujourd'hui par défaut (16/12).
            Text(stringResource(if (index == 0) R.string.mosque_date_question else R.string.mosque_second_date), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SeliColors.NightHigh)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.mosque_date_change)) { dateOf = index }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(labels.longDate(day.date), modifier = Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                // L'année n'est dite que si ce n'est pas celle en cours.
                Text(
                    if (day.date == today) stringResource(R.string.home_today) else if (day.date.year != today.year) labels.number(day.date.year) else stringResource(R.string.timetable_city_change),
                    fontSize = 14.sp, color = SeliColors.Gray,
                )
            }
            PrayerKind.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { kind ->
                        val time = day.times[kind]
                        val name = labels.prayer(kind)
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SeliColors.NightHigh)
                                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.mosque_change_time)) { editingCode = index * 10 + kind.ordinal }
                                .semantics(mergeDescendants = true) {}
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(name, fontSize = 13.sp, color = SeliColors.Gray)
                            Text(
                                time?.let(labels::clock) ?: "–",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, SeliColors.NightLine, RoundedCornerShape(8.dp))
                                    .background(SeliColors.Night, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            if (day.date.dayOfWeek == java.time.DayOfWeek.FRIDAY) Note(stringResource(R.string.mosque_friday_note))
            if (vm.days.size > 1) {
                TextButton(onClick = { vm.removeDay(index) }) { Text(stringResource(R.string.mosque_remove_day), color = SeliColors.GoldLight) }
            }
        }
    }
    // Journée du calage précédent, à l'autre saison : les deux ensemble donnent un calcul plus juste.
    vm.kept(settings)?.let { kept ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SeliColors.NightHigh)) {
            SwitchRow(stringResource(R.string.mosque_with_kept, labels.dayMonth(kept.date)), vm.useKept, detail = stringResource(R.string.mosque_with_kept_detail), onChange = vm::keep)
        }
    }
    Note(stringResource(R.string.mosque_prefilled))

    if (!vm.done) {
        PrimaryButton(stringResource(R.string.mosque_find), Modifier.fillMaxWidth(), enabled = !vm.computing) { vm.fit(settings) }
        if (vm.computing) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), color = SeliColors.Gold)
    } else {
        val r = vm.result
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SeliColors.NightHigh)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (r == null) {
                Text(stringResource(R.string.mosque_none), fontSize = 15.sp)
            } else {
                Text(stringResource(R.string.mosque_result_title), fontSize = 13.sp, color = SeliColors.Gray)
                Text(labels.methodLabel(r), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = SeliColors.GoldLight)
                labels.resultLines(r).forEach { Text(it, fontSize = 14.sp) }
                RowDivider()
                Text(labels.gap(r), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = SeliColors.OkText)
            }
        }
        r?.warnings?.forEach { w ->
            Text(
                labels.warning(w),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SeliColors.NightLine).padding(12.dp),
                fontSize = 13.sp,
                color = SeliColors.GoldLight,
            )
        }
        // Une seule date : elle suffit. La prochaine date utile, facultative, avec un rappel sur la montre (16/12).
        val useful = if (r == null) emptyList() else vm.inputs(settings).singleOrNull()?.let { MosquePlan.usefulDates(it.date, today) }.orEmpty()
        val next = useful.lastOrNull()
        if (next != null) Column(
            Modifier.fillMaxWidth().border(1.dp, SeliColors.Outline, RoundedCornerShape(16.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(R.string.mosque_second_title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (next > today) SwitchRow(
                stringResource(R.string.mosque_remind, labels.dayMonth(next)), vm.remind,
                detail = stringResource(R.string.mosque_remind_detail, labels.dayMonth(next)),
            ) { vm.remind = it }
            Note(stringResource(R.string.mosque_add_day_why, labels.dayMonth(next)))
            Note(stringResource(R.string.mosque_add_day_year))
            // L'année passée ou la prochaine, selon le calendrier qu'on a (demande du 16/12 au soir).
            useful.forEach { date ->
                SecondaryButton(stringResource(R.string.mosque_add_day, labels.dayMonthYear(date))) { vm.addSecondDay(settings, date) }
            }
        }
        Note(stringResource(R.string.mosque_special_note))
        settings.timetable?.lastDate?.let { last ->
            if (!last.isBefore(LocalDate.now())) Note(stringResource(R.string.mosque_timetable_first, labels.inlineDate(last)))
        }
        if (r != null) {
            if (vm.sent) {
                Text(stringResource(R.string.sent_to_watch), color = SeliColors.OkText, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            } else {
                PrimaryButton(stringResource(R.string.send_to_watch), Modifier.fillMaxWidth(), enabled = canSend && !sending) {
                    // « Envoyé » seulement une fois la montre a confirmé (revue du 12/12).
                    val days = vm.inputs(settings)
                    val remind = vm.remind
                    apply({ MosquePlan.applied(it, days, r, remind, today) }, vm::markSent)
                }
                if (!canSend) Note(stringResource(R.string.watch_needed))
            }
        }
    }

    editing?.let { (index, kind) ->
        val day = vm.days.getOrNull(index)
        if (day != null) {
            TimeDialog(
                title = labels.prayer(kind),
                initial = day.times[kind] ?: LocalTime.NOON,
                is24Hour = labels.is24Hour(),
                onPick = { vm.set(index, kind, it) },
                onDismiss = { editingCode = null },
            )
        }
    }
    dateOf?.let { index ->
        val day = vm.days.getOrNull(index)
        if (day != null) {
            val state = rememberDatePickerState(initialSelectedDateMillis = day.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { dateOf = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { ms -> vm.setDate(settings, index, Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) }
                        dateOf = null
                    }) { Text(stringResource(R.string.confirm)) }
                },
                dismissButton = { TextButton(onClick = { dateOf = null }) { Text(stringResource(R.string.cancel)) } },
            ) { DatePicker(state = state) }
        }
    }
}
