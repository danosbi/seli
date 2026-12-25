package tech.bagaly.seli.phone.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.City
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.jumuah.Jumuah
import tech.bagaly.seli.core.jumuah.JumuahTime
import tech.bagaly.seli.core.mosque.MosquePlan
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import tech.bagaly.seli.core.text.Digits
import tech.bagaly.seli.core.text.Languages
import tech.bagaly.seli.core.text.localDigits
import tech.bagaly.seli.core.text.signed
import tech.bagaly.seli.phone.PhoneLabels
import tech.bagaly.seli.phone.PhonePlaces
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.digits
import tech.bagaly.seli.phone.ui.theme.SeliColors
import java.time.LocalTime

/** Ce qu'ouvre une ligne de réglage. */
private enum class Edit {
    CITY, METHOD, CUSTOM_FAJR, CUSTOM_ISHA, ASR, HIGH_LATITUDE, FAJR_INTERVAL, ISHA_INTERVAL, JUMUAH, JUMUAH_TIME,
    JUMUAH_REMINDER, HIJRI_OFFSET, IMSAK, SPECIAL, REMINDER_KINDS,
    ADJUST_FAJR, ADJUST_SUNRISE, ADJUST_DHUHR, ADJUST_ASR, ADJUST_MAGHRIB, ADJUST_ISHA,
    REMINDER_ADVANCE, IQAMA_FAJR, IQAMA_DHUHR, IQAMA_ASR, IQAMA_MAGHRIB, IQAMA_ISHA, DIGITS,
}

/**
 * Réglages (maquette « Réglages ») : tous ceux de la montre (décision du 12/12), dans le même ordre et avec les mêmes
 * mots. Chaque changement part tout de suite sur la montre ; sans montre reliée, les lignes sont grisées.
 */
@Composable
fun SettingsScreen(
    settings: SeliSettings?,
    canSend: Boolean,
    /** Valeur validée dans une fenêtre : « Enregistré » une fois la montre à jour. Un interrupteur se voit tout seul. */
    confirm: ((SeliSettings) -> SeliSettings) -> Unit,
    openFaces: () -> Unit = {},
    update: ((SeliSettings) -> SeliSettings) -> Unit,
) {
    val context = LocalContext.current
    val res = LocalResources.current
    val labels = remember(context) { PhoneLabels(context) }
    val activity = androidx.activity.compose.LocalActivity.current
    var edit by rememberSaveable { mutableStateOf<Edit?>(null) }
    val on = canSend && settings != null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ScreenTitle(stringResource(R.string.settings_title))
        Note(stringResource(if (canSend) R.string.settings_intro else R.string.settings_offline))
        if (settings == null) return@Column
        val calc = settings.calc

        Section(stringResource(R.string.set_place)) {
            SettingRow(
                stringResource(R.string.settings_city),
                settings.place?.let { p -> listOfNotNull(p.name, p.countryCode).joinToString(", ") }
                    ?.let { if (settings.locationMode == LocationMode.AUTOMATIC) stringResource(R.string.set_place_auto, it) else it },
                on,
            ) { edit = Edit.CITY }
        }

        Section(stringResource(R.string.settings_calc)) {
            SettingRow(stringResource(R.string.set_method), labels.methodName(calc.method), on) { edit = Edit.METHOD }
            if (calc.method == Method.CUSTOM) {
                RowDivider()
                SettingRow(stringResource(R.string.set_custom_fajr), labels.angle(calc.customFajrAngle), on) { edit = Edit.CUSTOM_FAJR }
                RowDivider()
                SettingRow(stringResource(R.string.set_custom_isha), labels.angle(calc.customIshaAngle), on) { edit = Edit.CUSTOM_ISHA }
            }
            RowDivider()
            SettingRow(stringResource(R.string.set_asr), labels.asr(calc.asr), on) { edit = Edit.ASR }
            RowDivider()
            SettingRow(stringResource(R.string.set_high_lat), labels.highLatitude(calc.highLatitude), on) { edit = Edit.HIGH_LATITUDE }
            RowDivider()
            SettingRow(stringResource(R.string.prayer_jumuah), labels.jumuah(settings), on) { edit = Edit.JUMUAH }
        }

        // Iqama (décision du 17/12) : un délai facultatif par prière, comme sur la montre.
        Section(stringResource(R.string.iqama), note = stringResource(R.string.iqama_hint)) {
            IQAMA_EDITS.forEachIndexed { i, (kind, e) ->
                if (i > 0) RowDivider()
                SettingRow(labels.prayer(kind), iqamaLabel(res, settings.iqamaMinutes(kind)), on) { edit = e }
            }
        }

        // L'explication avant la liste qu'elle explique (revue de design du 13/12).
        Section(stringResource(R.string.set_adjust), note = stringResource(R.string.adjust_hint)) {
            listOf(
                PrayerKind.FAJR to Edit.ADJUST_FAJR, PrayerKind.SUNRISE to Edit.ADJUST_SUNRISE, PrayerKind.DHUHR to Edit.ADJUST_DHUHR,
                PrayerKind.ASR to Edit.ADJUST_ASR, PrayerKind.MAGHRIB to Edit.ADJUST_MAGHRIB, PrayerKind.ISHA to Edit.ADJUST_ISHA,
            ).forEachIndexed { i, (kind, e) ->
                if (i > 0) RowDivider()
                val v = calc.adjustment(kind)
                SettingRow(labels.prayer(kind), if (v == 0) stringResource(R.string.adjust_none) else stringResource(R.string.adjust_value, signed(v, labels.locale)), on) { edit = e }
            }
            calc.fajrBeforeSunrise?.let {
                RowDivider()
                SettingRow(stringResource(R.string.interval_fajr), stringResource(R.string.interval_value, it), on) { edit = Edit.FAJR_INTERVAL }
            }
            calc.ishaAfterMaghrib?.let {
                RowDivider()
                SettingRow(stringResource(R.string.interval_isha), stringResource(R.string.interval_value, it), on) { edit = Edit.ISHA_INTERVAL }
            }
            if (calc.fajrBeforeSunrise != null || calc.ishaAfterMaghrib != null) {
                RowDivider()
                TextButton(onClick = { update { it.copy(calc = it.calc.copy(fajrBeforeSunrise = null, ishaAfterMaghrib = null)) } }, enabled = on, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(stringResource(R.string.interval_remove), color = SeliColors.GoldLight)
                }
            }
        }

        Section(stringResource(R.string.settings_hijri)) {
            SettingRow(stringResource(R.string.set_hijri_offset), labels.hijriOffset(settings.safeHijriOffset), on) { edit = Edit.HIJRI_OFFSET }
            RowDivider()
            SwitchRow(stringResource(R.string.set_arafat), settings.arafatFollowsMecca, on) { v -> update { it.copy(arafatFollowsMecca = v) } }
            RowDivider()
            SwitchRow(stringResource(R.string.set_ramadan), settings.ramadanMode == RamadanMode.AUTO, on, labels.ramadan(settings.ramadanMode)) { v ->
                update { it.copy(ramadanMode = if (v) RamadanMode.AUTO else RamadanMode.OFF) }
            }
            RowDivider()
            SwitchRow(stringResource(R.string.set_eve_question), settings.eveQuestion, on, stringResource(R.string.set_eve_question_detail)) { v ->
                update { it.copy(eveQuestion = v) }
            }
            RowDivider()
            SettingRow(stringResource(R.string.set_imsak), labels.imsak(settings.safeImsakMinutes), on) { edit = Edit.IMSAK }
            RowDivider()
            SettingRow(stringResource(R.string.set_special), labels.specialDays(settings.specialDays), on) { edit = Edit.SPECIAL }
            RowDivider()
            SwitchRow(stringResource(R.string.set_monday_thursday), settings.mondayThursdayFast, on) { v -> update { it.copy(mondayThursdayFast = v) } }
        }

        Section(stringResource(R.string.settings_reminders)) {
            // Activés : la ligne suivante dit pour quelles prières (le même texte deux fois de suite, revue de design du 13/12).
            SwitchRow(stringResource(R.string.reminders_switch), settings.remindersEnabled, on, labels.reminders(settings).takeIf { !settings.remindersEnabled }) { v ->
                update { it.copy(remindersEnabled = v) }
            }
            if (settings.remindersEnabled) {
                RowDivider()
                SettingRow(stringResource(R.string.reminders_which), labels.reminders(settings), on) { edit = Edit.REMINDER_KINDS }
                RowDivider()
                SettingRow(stringResource(R.string.reminders_advance), labels.reminderAdvance(settings.safeReminderAdvance), on) { edit = Edit.REMINDER_ADVANCE }
            }
            RowDivider()
            SwitchRow(stringResource(R.string.reminders_strong), settings.strongVibration, on, stringResource(R.string.reminders_strong_detail)) { v ->
                update { it.copy(strongVibration = v) }
            }
            RowDivider()
            SwitchRow(stringResource(R.string.reminders_imsak), settings.imsakReminder, on, stringResource(R.string.reminders_imsak_detail)) { v ->
                update { it.copy(imsakReminder = v) }
            }
            // Calage sur une seule date : rappel de la deuxième, comme dans les réglages de la montre (16/12).
            val mosqueDate = settings.place?.takeIf { settings.remindersEnabled }?.let { MosquePlan.reminderDate(settings, java.time.LocalDate.now(it.zoneId)) }
            if (mosqueDate != null) {
                RowDivider()
                SwitchRow(
                    stringResource(R.string.mosque_remind, labels.dayMonth(mosqueDate)), settings.mosqueRemindOn != null, on,
                    stringResource(R.string.mosque_remind_detail, labels.dayMonth(mosqueDate)),
                ) { v -> update { it.copy(mosqueRemindOn = if (v) mosqueDate else null) } }
            }
        }
        if (Languages.hasDigits(labels.locale)) {
            // Chiffres de cette appli (arabe, ourdou) : sans la montre, qui a son propre réglage (décision du 23/12).
            Section(stringResource(R.string.settings_display)) {
                SettingRow(stringResource(R.string.set_digits), res.getString(digitsLabel(context.digits)), true) { edit = Edit.DIGITS }
            }
        }
        Section(stringResource(R.string.faces_title)) { SettingRow(stringResource(R.string.faces_see_all), null, onClick = openFaces) }
        Note(stringResource(R.string.settings_watch_only))
        Spacer(Modifier.heightIn(min = 8.dp))

        val close = { edit = null }
        when (edit) {
            Edit.CITY -> CityDialog(
                title = stringResource(R.string.settings_city),
                note = stringResource(R.string.settings_position_note),
                onPicked = { p -> confirm { it.copy(place = p, locationMode = LocationMode.CITY) } },
                onDismiss = close,
            )
            Edit.DIGITS -> ChoiceDialog(
                title = stringResource(R.string.set_digits),
                options = Digits.entries.map { it to res.getString(digitsLabel(it)) },
                selected = context.digits,
                details = { if (it == Digits.AUTO) null else "12:30".localDigits(Languages.withDigits(labels.locale, it)) },
                onPick = { d -> context.digits = d; activity?.recreate() },
                onDismiss = close,
            )
            Edit.METHOD -> ChoiceDialog(
                title = stringResource(R.string.set_method),
                options = Method.entries.map { it to labels.methodName(it) },
                selected = calc.method,
                details = { labels.methodDetail(it, calc.customFajrAngle, calc.customIshaAngle) },
                onPick = { m -> confirm { it.copy(calc = it.calc.copy(method = m), methodConfirmed = true) } },
                onDismiss = close,
            )
            Edit.CUSTOM_FAJR, Edit.CUSTOM_ISHA -> {
                val fajr = edit == Edit.CUSTOM_FAJR
                val range = CalcSettings.CUSTOM_ANGLE_RANGE
                StepperDialog(
                    title = stringResource(if (fajr) R.string.set_custom_fajr else R.string.set_custom_isha),
                    initial = ((if (fajr) calc.customFajrAngle else calc.customIshaAngle) * 2).toInt(),
                    range = (range.start * 2).toInt()..(range.endInclusive * 2).toInt(),
                    format = { labels.angle(it / 2.0) },
                    onPick = { v -> confirm { it.copy(calc = if (fajr) it.calc.copy(customFajrAngle = v / 2.0) else it.calc.copy(customIshaAngle = v / 2.0)) } },
                    onDismiss = close,
                )
            }
            Edit.ASR -> ChoiceDialog(
                title = stringResource(R.string.set_asr),
                options = AsrSchool.entries.map { it to labels.asr(it) },
                selected = calc.asr,
                details = { if (it == AsrSchool.STANDARD) res.getString(R.string.asr_standard_detail) else null },
                onPick = { a -> confirm { it.copy(calc = it.calc.copy(asr = a)) } },
                onDismiss = close,
            )
            Edit.HIGH_LATITUDE -> ChoiceDialog(
                title = stringResource(R.string.set_high_lat),
                options = HighLatitudeMode.entries.map { it to labels.highLatitude(it) },
                selected = calc.highLatitude,
                hint = stringResource(R.string.hl_hint),
                onPick = { h -> confirm { it.copy(calc = it.calc.copy(highLatitude = h)) } },
                onDismiss = close,
            )
            Edit.FAJR_INTERVAL, Edit.ISHA_INTERVAL -> {
                val fajr = edit == Edit.FAJR_INTERVAL
                StepperDialog(
                    title = stringResource(if (fajr) R.string.interval_fajr else R.string.interval_isha),
                    initial = (if (fajr) calc.fajrBeforeSunrise else calc.ishaAfterMaghrib) ?: 90,
                    range = CalcSettings.INTERVAL_RANGE,
                    format = { res.getString(R.string.interval_value, it) },
                    onPick = { v -> confirm { it.copy(calc = if (fajr) it.calc.copy(fajrBeforeSunrise = v) else it.calc.copy(ishaAfterMaghrib = v)) } },
                    onDismiss = close,
                )
            }
            Edit.ADJUST_FAJR, Edit.ADJUST_SUNRISE, Edit.ADJUST_DHUHR, Edit.ADJUST_ASR, Edit.ADJUST_MAGHRIB, Edit.ADJUST_ISHA -> {
                val kind = PrayerKind.entries[edit!!.ordinal - Edit.ADJUST_FAJR.ordinal]
                StepperDialog(
                    title = labels.prayer(kind),
                    initial = calc.adjustment(kind),
                    range = CalcSettings.MIN_ADJUSTMENT..CalcSettings.MAX_ADJUSTMENT,
                    format = { if (it == 0) res.getString(R.string.adjust_none) else res.getString(R.string.adjust_value, signed(it, labels.locale)) },
                    onPick = { v -> confirm { it.copy(calc = it.calc.copy(adjustments = (it.calc.adjustments + (kind to v)).filterValues { m -> m != 0 })) } },
                    onDismiss = close,
                    hint = stringResource(R.string.adjust_hint),
                )
            }
            Edit.JUMUAH -> ChoiceDialog(
                title = stringResource(R.string.prayer_jumuah),
                options = listOf(false to stringResource(R.string.jumuah_like_dhuhr), true to stringResource(R.string.jumuah_mosque)),
                selected = settings.jumuah != null,
                details = { mosque -> if (mosque) settings.jumuah?.let { labels.clock(it.time) } else null },
                hint = stringResource(R.string.jumuah_hint),
                onPick = { mosque ->
                    if (!mosque) confirm { it.copy(jumuah = null) }
                    edit = if (mosque) Edit.JUMUAH_TIME else Edit.JUMUAH_REMINDER
                },
                onDismiss = { if (edit == Edit.JUMUAH) edit = null },
            )
            Edit.JUMUAH_TIME -> TimeDialog(
                title = stringResource(R.string.jumuah_mosque),
                initial = settings.jumuah?.time ?: LocalTime.of(13, 30),
                is24Hour = labels.is24Hour(),
                onPick = { t ->
                    settings.place?.let { p -> confirm { it.copy(jumuah = JumuahTime(t, p)) } }
                    edit = Edit.JUMUAH_REMINDER
                },
                onDismiss = { if (edit == Edit.JUMUAH_TIME) edit = null },
            )
            Edit.JUMUAH_REMINDER -> ChoiceDialog(
                title = stringResource(R.string.jumuah_reminder_title),
                options = Jumuah.ADVANCES.map { it to labels.jumuahAdvance(it, settings) },
                selected = settings.safeJumuahAdvance,
                hint = if (!settings.remindersEnabled || PrayerKind.DHUHR !in settings.reminderKinds) stringResource(R.string.jumuah_reminder_off) else null,
                onPick = { a -> confirm { it.copy(jumuahAdvance = a) } },
                onDismiss = close,
            )
            Edit.HIJRI_OFFSET -> StepperDialog(
                title = stringResource(R.string.set_hijri_offset),
                initial = settings.safeHijriOffset,
                range = HijriCalendar.OFFSET_RANGE,
                format = labels::hijriOffset,
                onPick = { v -> confirm { it.copy(hijriOffset = v) } },
                onDismiss = close,
            )
            Edit.IMSAK -> StepperDialog(
                title = stringResource(R.string.set_imsak),
                initial = settings.safeImsakMinutes,
                range = SeliSettings.IMSAK_RANGE,
                format = labels::imsak,
                onPick = { v -> confirm { it.copy(imsakMinutes = v) } },
                onDismiss = close,
            )
            Edit.SPECIAL -> ChoiceDialog(
                title = stringResource(R.string.set_special),
                options = SpecialDaysSetting.entries.map { it to labels.specialDays(it) },
                selected = settings.specialDays,
                hint = stringResource(R.string.special_all_hint),
                onPick = { v -> confirm { it.copy(specialDays = v) } },
                onDismiss = close,
            )
            Edit.REMINDER_ADVANCE -> ChoiceDialog(
                title = stringResource(R.string.reminders_advance),
                options = SeliSettings.REMINDER_ADVANCES.map { it to labels.reminderAdvance(it) },
                selected = settings.safeReminderAdvance,
                onPick = { a -> confirm { it.copy(reminderAdvance = a) } },
                onDismiss = close,
            )
            Edit.IQAMA_FAJR, Edit.IQAMA_DHUHR, Edit.IQAMA_ASR, Edit.IQAMA_MAGHRIB, Edit.IQAMA_ISHA -> {
                val kind = IQAMA_EDITS.first { it.second == edit }.first
                StepperDialog(
                    title = stringResource(R.string.iqama_title, labels.prayer(kind)),
                    initial = settings.iqamaMinutes(kind),
                    range = Iqama.RANGE,
                    format = { iqamaLabel(res, it) },
                    onPick = { v -> confirm { it.copy(iqama = (it.iqama + (kind to v)).filterValues { m -> m != 0 }) } },
                    onDismiss = close,
                )
            }
            Edit.REMINDER_KINDS -> ReminderKindsDialog(settings.reminderKinds, labels, { kinds -> confirm { it.copy(reminderKinds = kinds) } }, close)
            null -> Unit
        }
    }
}

private val IQAMA_EDITS = listOf(
    PrayerKind.FAJR to Edit.IQAMA_FAJR, PrayerKind.DHUHR to Edit.IQAMA_DHUHR, PrayerKind.ASR to Edit.IQAMA_ASR,
    PrayerKind.MAGHRIB to Edit.IQAMA_MAGHRIB, PrayerKind.ISHA to Edit.IQAMA_ISHA,
)

private fun iqamaLabel(res: android.content.res.Resources, minutes: Int): String =
    if (minutes == 0) res.getString(R.string.iqama_none) else res.getString(R.string.iqama_value, minutes)

/** Les prières qui font vibrer la montre (plusieurs choix). */
@Composable
private fun ReminderKindsDialog(initial: Set<PrayerKind>, labels: PhoneLabels, onPick: (Set<PrayerKind>) -> Unit, onDismiss: () -> Unit) {
    // Gardé en tournant l'écran (rangs des prières cochées).
    var ordinals by rememberSaveable { mutableStateOf(initial.map { it.ordinal }) }
    val kinds = ordinals.map { PrayerKind.entries[it] }.toSet()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminders_which)) },
        text = {
            Column {
                PrayerKind.entries.filter { it.isPrayer }.forEach { k ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(value = k in kinds, role = Role.Checkbox) { v -> ordinals = (if (v) kinds + k else kinds - k).map { it.ordinal } },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = k in kinds, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(labels.prayer(k), fontSize = 15.sp)
                    }
                }
                if (kinds.isEmpty()) Note(stringResource(R.string.reminders_none_selected))
            }
        },
        confirmButton = { TextButton(onClick = { onPick(kinds); onDismiss() }) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        containerColor = SeliColors.NightHigh,
    )
}

/** Lieu gardé en tournant l'écran : latitude, longitude, fuseau, nom, pays. */
private val PlaceSaver = androidx.compose.runtime.saveable.Saver<tech.bagaly.seli.core.geo.Place?, List<Any?>>(
    save = { p -> p?.let { listOf(it.latitude, it.longitude, it.zoneId.id, it.name, it.countryCode) } ?: emptyList() },
    restore = { l ->
        if (l.size < 5) null else runCatching {
            tech.bagaly.seli.core.geo.Place(l[0] as Double, l[1] as Double, java.time.ZoneId.of(l[2] as String), l[3] as String?, l[4] as String?)
        }.getOrNull()
    },
)

/**
 * Recherche d'une ville au clavier (liste hors ligne de la montre), ou position du téléphone. Sert pour la ville de la
 * montre (Réglages) et pour celle d'un calendrier de mosquée (13/12).
 */
@Composable
internal fun CityDialog(title: String, note: String, onPicked: (tech.bagaly.seli.core.geo.Place) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val places = remember(context) { PhonePlaces(context) }
    val cityLabels = PhoneLabels(LocalContext.current)
    val french = cityLabels.isFrench
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<City>>(emptyList()) }
    var locating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<Int?>(null) }
    // Position trouvée, montrée avant d'être envoyée (demande de Daouda du 12/12 : la voir, sinon choisir à la main).
    // Gardée en tournant l'écran (revue du 12/12).
    var found by rememberSaveable(stateSaver = PlaceSaver) { mutableStateOf<tech.bagaly.seli.core.geo.Place?>(null) }
    val scope = rememberCoroutineScope()

    // Recherche pour la saisie affichée : tant que la liste des villes se charge (3 s la première fois sur un téléphone
    // réel), « Aucune ville trouvée » ne s'affiche pas (essai du 13/12 sur le téléphone de Daouda).
    var searched by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { places.index() }
    LaunchedEffect(query) {
        val q = query.trim()
        // Hors du fil principal, et seulement quand la saisie s'arrête un instant : le clavier ne rame plus (14/12).
        if (q.length >= 2) delay(150)
        results = if (q.length < 2) emptyList() else withContext(Dispatchers.Default) { places.index().search(q) }
        searched = q
    }
    // L'écran reste allumé pendant la recherche de la position (20 s au plus), puis s'éteint normalement (14/12).
    val view = LocalView.current
    DisposableEffect(view, locating) {
        view.keepScreenOn = locating
        onDispose { view.keepScreenOn = false }
    }
    fun locate() {
        locating = true
        failed = null
        scope.launch {
            val place = places.fromPhone(french)
            locating = false
            // Localisation coupée : le dire, comme sur la montre (16/12).
            if (place == null) failed = if (places.locationOn()) R.string.settings_position_failed else R.string.settings_position_disabled else found = place
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate() else failed = R.string.settings_position_denied
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                found?.let { place ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .background(SeliColors.NightLine)
                            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(stringResource(R.string.onb_location_found), fontSize = 13.sp, color = SeliColors.Gray)
                        val name = place.name
                        if (name != null) {
                            Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = SeliColors.GoldLight)
                            place.countryCode?.let { code ->
                                val country = java.util.Locale.Builder().setRegion(code).build()
                                    .getDisplayCountry(cityLabels.locale)
                                Text(country, fontSize = 13.sp, color = SeliColors.Gray)
                            }
                        } else {
                            Text(stringResource(R.string.onb_location_no_city), fontSize = 14.sp)
                        }
                    }
                    PrimaryButton(stringResource(R.string.onb_keep_position), Modifier.fillMaxWidth()) {
                        onPicked(place)
                        onDismiss()
                    }
                    Note(stringResource(R.string.settings_or_search))
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    label = { Text(stringResource(R.string.onb_city_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val q = query.trim()
                if (q.length >= 2 && searched != q) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = SeliColors.Gold, strokeWidth = 2.dp)
                } else if (q.length >= 2 && results.isEmpty()) {
                    Note(stringResource(R.string.onb_city_no_result, q))
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results) { city ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    city.toPlace(french)?.let(onPicked)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(city.displayName(french), fontSize = 15.sp)
                            Text(listOfNotNull(city.region, city.countryCode).joinToString(", "), fontSize = 12.sp, color = SeliColors.Gray)
                        }
                    }
                }
                if (found == null) TextButton(onClick = { permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, enabled = !locating) {
                    Text(stringResource(R.string.settings_phone_position), color = SeliColors.GoldLight)
                }
                // Une roue seule ne disait rien pendant les 15 s d'attente (essai du 14/12 sur le téléphone de Daouda) :
                // un texte, annoncé par TalkBack.
                if (locating) Row(
                    Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = SeliColors.Gold, strokeWidth = 2.dp)
                    Text(stringResource(R.string.settings_locating), fontSize = 14.sp)
                }
                failed?.let { Note(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                Note(note)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        containerColor = SeliColors.NightHigh,
    )
}

private fun digitsLabel(digits: Digits): Int = when (digits) {
    Digits.AUTO -> R.string.digits_auto
    Digits.EASTERN -> R.string.digits_eastern
    Digits.WESTERN -> R.string.digits_western
}
