package tech.bagaly.seli.ui.settings

import android.Manifest
import android.app.LocaleManager
import android.os.LocaleList
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerDefaults
import androidx.wear.compose.material3.TimePickerType
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.jumuah.Jumuah
import tech.bagaly.seli.core.jumuah.JumuahState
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
import tech.bagaly.seli.digits
import tech.bagaly.seli.surfaces.SurfaceUpdater
import tech.bagaly.seli.ui.Choice
import tech.bagaly.seli.ui.ChoiceScreen
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.SettingRow
import tech.bagaly.seli.ui.StepperScreen
import tech.bagaly.seli.ui.SwitchRow
import tech.bagaly.seli.ui.phoneAppRow
import tech.bagaly.seli.ui.rememberPhoneAppDisplay
import tech.bagaly.seli.ui.rememberSavedConfirmation
import tech.bagaly.seli.core.text.signed
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** Les sous-écrans de réglage ouverts depuis la liste. */
enum class SettingsPage {
    PLACE, METHOD, ASR, HIGH_LATITUDE, ADJUSTMENTS, CUSTOM_FAJR, CUSTOM_ISHA, HIJRI_OFFSET, IMSAK, SPECIAL_DAYS,
    REMINDERS, LANGUAGE, ABOUT, JUMUAH, JUMUAH_TIME, JUMUAH_REMINDER, INTERVAL_FAJR, INTERVAL_ISHA, PHONE_APP,
    REMINDER_ADVANCE, IQAMA, DIGITS, FACES,
}

/** Réglages (cahier 10, écran 5) : chaque ligne montre la valeur actuelle. */
@Composable
fun SettingsScreen(
    settings: SeliSettings,
    update: ((SeliSettings) -> SeliSettings) -> Unit,
    openMonthStart: (String) -> Unit = {},
    open: (SettingsPage) -> Unit,
) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val calc = settings.calc
    val phone = rememberPhoneAppDisplay(tech.bagaly.seli.core.sync.PhoneAppRule.Place.SETTINGS)
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.settings_title)) } }
        item {
            val name = settings.place?.name.orEmpty()
            SettingRow(
                stringResource(R.string.set_place),
                stringResource(if (settings.locationMode == LocationMode.AUTOMATIC) R.string.set_place_auto else R.string.set_place_city, name),
            ) { open(SettingsPage.PLACE) }
        }
        item { SettingRow(stringResource(R.string.set_method), labels.methodName(calc.method)) { open(SettingsPage.METHOD) } }
        if (calc.method == Method.CUSTOM) {
            item { SettingRow(stringResource(R.string.set_custom_fajr), angle(calc.customFajrAngle, context.shownLocale())) { open(SettingsPage.CUSTOM_FAJR) } }
            item { SettingRow(stringResource(R.string.set_custom_isha), angle(calc.customIshaAngle, context.shownLocale())) { open(SettingsPage.CUSTOM_ISHA) } }
        }
        item {
            SettingRow(stringResource(R.string.set_asr), stringResource(if (calc.asr == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.asr_standard)) {
                open(SettingsPage.ASR)
            }
        }
        item { SettingRow(stringResource(R.string.set_high_lat), stringResource(highLatitudeLabel(calc.highLatitude))) { open(SettingsPage.HIGH_LATITUDE) } }
        item {
            val summary = listOfNotNull(
                calc.fajrBeforeSunrise?.let { stringResource(R.string.mosque_fajr_interval, it) },
                calc.ishaAfterMaghrib?.let { stringResource(R.string.mosque_isha_interval, it) },
                labels.adjustSummary(calc.adjustments).takeIf { it.isNotEmpty() },
            ).joinToString("\n").ifEmpty { stringResource(R.string.adjust_none) }
            // Toutes les lignes qu'il faut : jamais de « … », même avec cinq prières ajustées en texte agrandi.
            SettingRow(stringResource(R.string.set_adjust), summary, maxLines = Int.MAX_VALUE) { open(SettingsPage.ADJUSTMENTS) }
        }
        item { SettingRow(stringResource(R.string.prayer_jumuah), labels.jumuah(settings), maxLines = Int.MAX_VALUE) { open(SettingsPage.JUMUAH) } }
        item { SettingRow(stringResource(R.string.iqama), labels.iqamaSummary(settings), maxLines = Int.MAX_VALUE) { open(SettingsPage.IQAMA) } }
        item {
            val note = remember(settings) { hijriOffsetNote(settings, Instant.now(), labels, context) }
            val value = listOfNotNull(offsetLabel(settings.safeHijriOffset), note).joinToString("\n")
            SettingRow(stringResource(R.string.set_hijri_offset), value, maxLines = Int.MAX_VALUE) { open(SettingsPage.HIJRI_OFFSET) }
        }
        item {
            SwitchRow(stringResource(R.string.set_arafat), settings.arafatFollowsMecca, { v -> update { it.copy(arafatFollowsMecca = v) } })
        }
        item {
            SwitchRow(
                stringResource(R.string.set_ramadan),
                settings.ramadanMode == RamadanMode.AUTO,
                { v -> update { it.copy(ramadanMode = if (v) RamadanMode.AUTO else RamadanMode.OFF) } },
                detail = stringResource(if (settings.ramadanMode == RamadanMode.AUTO) R.string.ramadan_auto else R.string.ramadan_off),
            )
        }
        item {
            SwitchRow(
                stringResource(R.string.set_eve_question),
                settings.eveQuestion,
                { v -> update { it.copy(eveQuestion = v) } },
                detail = stringResource(R.string.set_eve_question_detail),
            )
        }
        // Réponses données à la question de la veille : on peut les corriger (retour de Daouda du 30/11).
        EveQuestion.recorded(settings).forEach { entry ->
            item { SettingRow(labels.monthStart(entry), labels.longDate(entry.start)) { openMonthStart(entry.key) } }
        }
        item { SettingRow(stringResource(R.string.set_imsak), imsakLabel(settings.safeImsakMinutes)) { open(SettingsPage.IMSAK) } }
        item { SettingRow(stringResource(R.string.set_special), stringResource(specialLabel(settings.specialDays))) { open(SettingsPage.SPECIAL_DAYS) } }
        item {
            SwitchRow(stringResource(R.string.set_monday_thursday), settings.mondayThursdayFast, { v -> update { it.copy(mondayThursdayFast = v) } })
        }
        item { SettingRow(stringResource(R.string.set_reminders), remindersSummary(settings, labels)) { open(SettingsPage.REMINDERS) } }
        item { SettingRow(stringResource(R.string.set_language), languageLabel(currentLanguage(context))) { open(SettingsPage.LANGUAGE) } }
        // Chiffres : seulement en arabe et en ourdou (décision du 23/12).
        if (Languages.hasDigits(labels.locale)) {
            item { SettingRow(stringResource(R.string.set_digits), digitsLabel(context.digits)) { open(SettingsPage.DIGITS) } }
        }
        // Appli du téléphone, toujours sauf iPhone ou pas de téléphone (règle du 14/12) : « Installée sur le téléphone »,
        // ou la page qui propose de l'ouvrir ; c'est ici qu'on revient après « Ne plus proposer ».
        phoneAppRow(phone) { open(SettingsPage.PHONE_APP) }
        item { SettingRow(stringResource(R.string.faces_title), null) { open(SettingsPage.FACES) } }
        item { SettingRow(stringResource(R.string.set_about), null) { open(SettingsPage.ABOUT) } }
    }
}

/** Lieu : position (permission demandée ici) ou ville choisie. */
@Composable
fun PlaceScreen(onLocate: () -> Unit, onCity: () -> Unit, onDenied: () -> Unit, settings: SeliSettings? = null) {
    // Une seule demande à la fois : Android répond « refusé » à la seconde (double toucher, revue du 11/12).
    var asking by remember { androidx.compose.runtime.mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        asking = false
        if (granted) onLocate() else onDenied()
    }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.place_title)) } }
        // Le réglage en cours, en tête (revue du 02/12 : rien ne l'indiquait sur cette page).
        settings?.place?.let { place ->
            item {
                val mode = stringResource(
                    if (settings.locationMode == LocationMode.AUTOMATIC) R.string.set_place_auto else R.string.set_place_city,
                    place.name.orEmpty(),
                )
                Note(stringResource(R.string.place_current, mode))
            }
        }
        item {
            Button(
                onClick = {
                    if (!asking) {
                        asking = true
                        permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_use_location)) },
                secondaryLabel = { Text(stringResource(R.string.onb_use_location_detail), maxLines = Int.MAX_VALUE) },
            )
        }
        item {
            FilledTonalButton(
                onClick = onCity,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_choose_city)) },
                secondaryLabel = { Text(stringResource(R.string.place_city_detail)) },
            )
        }
    }
}

/** Corriger un début de mois noté après la question de la veille, ou revenir au calcul. */
@Composable
fun MonthStartScreen(key: String, settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    // Lu une seule fois : après « Revenir au calcul », l'entrée disparaît des réglages.
    val entry = remember(key) { EveQuestion.recorded(settings).firstOrNull { it.key == key } } ?: return
    val before = remember(key) { settings }
    val options = remember(entry) {
        EveQuestion.corrections(entry, settings).map { Choice<LocalDate?>(it, labels.longDate(it)) }
    } + Choice<LocalDate?>(null, stringResource(R.string.month_start_forget), stringResource(R.string.month_start_forget_detail))
    ChoiceScreen(
        title = labels.monthStart(entry),
        options = options,
        selected = entry.start,
        onSelect = { d ->
            // Toujours à partir des réponses d'avant l'ouverture : l'écran reste ouvert, et un jour choisi après « Revenir
            // au calcul » ne retrouverait plus l'entrée à corriger.
            update { s ->
                val from = s.copy(
                    observedMonthStarts = before.observedMonthStarts, hijriOffset = before.hijriOffset,
                    eveAnsweredKey = before.eveAnsweredKey, eveSnoozeUntil = before.eveSnoozeUntil,
                )
                if (d == null) EveQuestion.forget(key, from) else EveQuestion.correct(key, d, from)
            }
        },
        onDone = done,
        hint = stringResource(R.string.month_start_hint),
    )
}

@Composable
fun AsrSettingScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit) {
    ChoiceScreen(
        title = stringResource(R.string.set_asr),
        options = listOf(
            Choice(AsrSchool.STANDARD, stringResource(R.string.asr_standard), stringResource(R.string.asr_standard_detail)),
            Choice(AsrSchool.HANAFI, stringResource(R.string.asr_hanafi)),
        ),
        selected = settings.calc.asr,
        onSelect = { v -> update { it.copy(calc = it.calc.copy(asr = v)) } },
        onDone = done,
    )
}

@Composable
fun HighLatitudeScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit) {
    ChoiceScreen(
        title = stringResource(R.string.set_high_lat),
        options = HighLatitudeMode.entries.map { Choice(it, stringResource(highLatitudeLabel(it))) },
        selected = settings.calc.highLatitude,
        onSelect = { v -> update { it.copy(calc = it.calc.copy(highLatitude = v)) } },
        onDone = done,
        hint = stringResource(R.string.hl_hint) + "\n\n" + Labels(LocalContext.current).withDigits(R.string.high_latitude_fasting),
    )
}

@Composable
fun SpecialDaysScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit) {
    ChoiceScreen(
        title = stringResource(R.string.set_special),
        options = SpecialDaysSetting.entries.map { Choice(it, stringResource(specialLabel(it))) },
        selected = settings.specialDays,
        onSelect = { v -> update { it.copy(specialDays = v) } },
        onDone = done,
        hint = stringResource(R.string.special_all_hint),
    )
}

/**
 * Joumou'a (décision du 11/12) : à l'heure du Dhohr (défaut) ou à l'heure de la mosquée, et son rappel, à l'heure ou en
 * avance. Facultatif : ouvert depuis les réglages et, sur proposition, depuis la fin de l'accueil.
 */
@Composable
fun JumuahScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit = {}, open: (SettingsPage) -> Unit) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val jumuah = settings.jumuah
    val state = remember(settings) { jumuahState(settings, Instant.now()) }
    val saved = rememberSavedConfirmation(done)
    ListScreen(onConfirm = saved::show) {
        item { ListHeader { Text(stringResource(R.string.prayer_jumuah)) } }
        item {
            RadioButton(
                selected = jumuah == null,
                onSelect = { update { it.copy(jumuah = null) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.jumuah_like_dhuhr)) },
            )
        }
        item {
            RadioButton(
                selected = jumuah != null,
                onSelect = { open(SettingsPage.JUMUAH_TIME) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.jumuah_mosque)) },
                secondaryLabel = { Text(jumuah?.let { labels.clock(it.time) } ?: stringResource(R.string.jumuah_to_set)) },
            )
        }
        // Heure ignorée le prochain vendredi : le dire, plutôt qu'un réglage qui semble ne pas marcher.
        when (state) {
            JumuahState.ELSEWHERE -> item { Note(stringResource(R.string.jumuah_elsewhere)) }
            JumuahState.OUT_OF_RANGE -> item { Note(stringResource(R.string.jumuah_out_of_range)) }
            else -> Unit
        }
        item { SettingRow(stringResource(R.string.jumuah_reminder), jumuahAdvanceLabel(settings.safeJumuahAdvance, settings)) { open(SettingsPage.JUMUAH_REMINDER) } }
        if (!settings.remindersEnabled || PrayerKind.DHUHR !in settings.reminderKinds || !notificationsAllowed(context)) {
            item { Note(stringResource(R.string.jumuah_reminder_off)) }
        }
        item { Note(stringResource(R.string.jumuah_hint)) }
    }
}

/** Ce que devient l'heure réglée le vendredi en cours ou le prochain ; null sans lieu ni horaires. */
internal fun jumuahState(settings: SeliSettings, now: Instant): JumuahState? {
    val place = settings.place ?: return null
    val friday = Jumuah.fridayFrom(now.atZone(place.zoneId).toLocalDate())
    return PrayerCalculator.compute(friday, place, settings.calc)?.let { Jumuah.state(it, place, settings) }
}

/** L'heure proposée d'abord : celle déjà réglée, sinon le Dhohr du prochain vendredi, au quart d'heure le plus proche. */
internal fun jumuahFirstTime(settings: SeliSettings, now: Instant): LocalTime {
    settings.jumuah?.let { return it.time }
    val place = settings.place ?: return LocalTime.of(13, 0)
    val friday = Jumuah.fridayFrom(now.atZone(place.zoneId).toLocalDate())
    val dhuhr = PrayerCalculator.compute(friday, place, settings.calc)?.get(PrayerKind.DHUHR)?.instant ?: return LocalTime.of(13, 0)
    val minutes = dhuhr.atZone(place.zoneId).toLocalTime().let { it.hour * 60 + it.minute }
    return LocalTime.of(0, 0).plusMinutes((minutes + 7) / 15 * 15L)
}

/** Choix de l'heure de la Joumou'a, au format 12 ou 24 h de la montre. */
@Composable
fun JumuahTimeScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val first = remember { jumuahFirstTime(settings, Instant.now()) }
    val saved = rememberSavedConfirmation(done)
    ScreenScaffold(timeText = {}) {
        TimePicker(
            initialTime = first,
            onTimePicked = { picked ->
                val time = picked.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
                update { s -> s.place?.let { s.copy(jumuah = JumuahTime(time, it)) } ?: s }
                saved.show()
            },
            // Sans cela, les minutes sont en violet (couleur par défaut de Wear OS).
            colors = TimePickerDefaults.timePickerColors(unselectedPickerContentColor = tech.bagaly.seli.ui.theme.SeliColors.Gray),
            timePickerType = if (labels.is24Hour()) TimePickerType.HoursMinutes24H else TimePickerType.HoursMinutesAmPm12H,
        )
    }
}

@Composable
fun JumuahReminderScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit) {
    ChoiceScreen(
        title = stringResource(R.string.jumuah_reminder_title),
        options = Jumuah.ADVANCES.map { Choice(it, jumuahAdvanceLabel(it, settings)) },
        selected = settings.safeJumuahAdvance,
        onSelect = { v -> update { it.copy(jumuahAdvance = v) } },
        onDone = done,
    )
}

/** « À l'heure », ou « Comme les autres prières » si elles ont un rappel en avance (17/12). */
@Composable
private fun jumuahAdvanceLabel(minutes: Int, settings: SeliSettings): String = when {
    minutes > 0 -> stringResource(R.string.jumuah_before, minutes)
    settings.safeReminderAdvance > 0 -> stringResource(R.string.jumuah_like_others)
    else -> stringResource(R.string.jumuah_at_time)
}

/** Rappel X minutes avant chaque prière choisie, en plus du rappel à l'heure (décision du 17/12). */
@Composable
fun ReminderAdvanceScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit) {
    ChoiceScreen(
        title = stringResource(R.string.reminders_advance),
        options = SeliSettings.REMINDER_ADVANCES.map { Choice(it, reminderAdvanceLabel(it)) },
        selected = settings.safeReminderAdvance,
        onSelect = { v -> update { it.copy(reminderAdvance = v) } },
        onDone = done,
    )
}

@Composable
private fun reminderAdvanceLabel(minutes: Int): String =
    if (minutes == 0) stringResource(R.string.adjust_none) else stringResource(R.string.jumuah_before, minutes)

/** Iqama (décision du 17/12) : un délai facultatif par prière, chacune ouvre son « − valeur + ». */
@Composable
fun IqamaScreen(settings: SeliSettings, onPrayer: (PrayerKind) -> Unit) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.iqama)) } }
        item { Note(stringResource(R.string.iqama_hint)) }
        Iqama.KINDS.forEach { kind ->
            item { SettingRow(labels.prayer(kind), iqamaLabel(settings.iqamaMinutes(kind))) { onPrayer(kind) } }
        }
    }
}

@Composable
fun IqamaDelayScreen(kind: PrayerKind, settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit = {}) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val none = stringResource(R.string.iqama_none)
    val format = stringResource(R.string.iqama_value)
    StepperScreen(
        onDone = done,
        title = stringResource(R.string.iqama_title, labels.prayer(kind)),
        value = settings.iqamaMinutes(kind),
        range = Iqama.RANGE,
        format = { if (it == 0) none else String.format(context.shownLocale(), format, it) },
        onChange = { v -> update { s -> s.copy(iqama = (s.iqama + (kind to v)).filterValues { it != 0 }) } },
    )
}

@Composable
private fun iqamaLabel(minutes: Int): String = if (minutes == 0) stringResource(R.string.iqama_none) else stringResource(R.string.iqama_value, minutes)

/**
 * Ajustements : « Caler sur ma mosquée » (12/12), puis la liste des six heures, chacune ouvre son « − valeur + ». Les
 * intervalles fixes du Fajr et de l'Icha (posés par le calage) s'y montrent et se retirent.
 */
@Composable
fun AdjustmentsScreen(
    settings: SeliSettings,
    update: ((SeliSettings) -> SeliSettings) -> Unit = {},
    onMosque: () -> Unit = {},
    open: (SettingsPage) -> Unit = {},
    onPrayer: (PrayerKind) -> Unit,
) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val calc = settings.calc
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.set_adjust)) } }
        if (settings.place != null) {
            item { SettingRow(stringResource(R.string.mosque_title), stringResource(R.string.mosque_row_detail), onClick = onMosque) }
        }
        calc.fajrBeforeSunrise?.let { v ->
            item { SettingRow(stringResource(R.string.interval_fajr), stringResource(R.string.interval_value, v)) { open(SettingsPage.INTERVAL_FAJR) } }
        }
        calc.ishaAfterMaghrib?.let { v ->
            item { SettingRow(stringResource(R.string.interval_isha), stringResource(R.string.interval_value, v)) { open(SettingsPage.INTERVAL_ISHA) } }
        }
        PrayerKind.entries.forEach { kind ->
            item {
                val v = calc.adjustments[kind] ?: 0
                SettingRow(labels.prayer(kind), if (v == 0) stringResource(R.string.adjust_none) else stringResource(R.string.adjust_value, signed(v, context.shownLocale()))) {
                    onPrayer(kind)
                }
            }
        }
        if (calc.fajrBeforeSunrise != null || calc.ishaAfterMaghrib != null) {
            item {
                FilledTonalButton(
                    onClick = { update { s -> s.copy(calc = s.calc.copy(fajrBeforeSunrise = null, ishaAfterMaghrib = null)) } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.interval_remove), maxLines = Int.MAX_VALUE) },
                )
            }
        }
        item { Note(stringResource(R.string.adjust_hint)) }
    }
}

/** Intervalle fixe du Fajr (avant le Chourouq) ou de l'Icha (après le Maghrib), de 30 à 180 min. */
@Composable
fun IntervalScreen(fajr: Boolean, settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit = {}) {
    val current = (if (fajr) settings.calc.fajrBeforeSunrise else settings.calc.ishaAfterMaghrib) ?: 90
    val format = stringResource(R.string.interval_value)
    val context = LocalContext.current
    StepperScreen(
        onDone = done,
        title = stringResource(if (fajr) R.string.interval_fajr else R.string.interval_isha),
        value = current,
        range = CalcSettings.INTERVAL_RANGE,
        format = { String.format(context.shownLocale(), format, it) },
        onChange = { v ->
            update { s -> s.copy(calc = if (fajr) s.calc.copy(fajrBeforeSunrise = v) else s.calc.copy(ishaAfterMaghrib = v)) }
        },
    )
}

@Composable
fun AdjustScreen(kind: PrayerKind, settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit = {}) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val none = stringResource(R.string.adjust_none)
    val format = stringResource(R.string.adjust_value)
    StepperScreen(
        onDone = done,
        title = labels.prayer(kind),
        value = settings.calc.adjustments[kind] ?: 0,
        range = CalcSettings.MIN_ADJUSTMENT..CalcSettings.MAX_ADJUSTMENT,
        format = { if (it == 0) none else String.format(context.shownLocale(), format, signed(it, context.shownLocale())) },
        onChange = { v -> update { s -> s.copy(calc = s.calc.copy(adjustments = s.calc.adjustments + (kind to v))) } },
    )
}

@Composable
fun CustomAngleScreen(fajr: Boolean, settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit = {}) {
    val locale = LocalContext.current.shownLocale()
    val current = if (fajr) settings.calc.customFajrAngle else settings.calc.customIshaAngle
    // Pas d'un demi-degré : la valeur est stockée en dixièmes pour le Stepper.
    StepperScreen(
        onDone = done,
        title = stringResource(if (fajr) R.string.set_custom_fajr else R.string.set_custom_isha),
        value = (current * 2).toInt(),
        range = (CalcSettings.CUSTOM_ANGLE_RANGE.start * 2).toInt()..(CalcSettings.CUSTOM_ANGLE_RANGE.endInclusive * 2).toInt(),
        format = { angle(it / 2.0, locale) },
        onChange = { v ->
            update { s -> s.copy(calc = if (fajr) s.calc.copy(customFajrAngle = v / 2.0) else s.calc.copy(customIshaAngle = v / 2.0)) }
        },
    )
}

@Composable
fun HijriOffsetScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit = {}) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val none = stringResource(R.string.offset_none)
    val format = stringResource(R.string.offset_value)
    StepperScreen(
        onDone = done,
        title = stringResource(R.string.set_hijri_offset),
        value = settings.safeHijriOffset,
        range = HijriCalendar.OFFSET_RANGE,
        format = { v -> if (v == 0) none else String.format(context.shownLocale(), format, signed(v, context.shownLocale())) },
        // Aperçu : la date hégirienne affichée maintenant avec ce décalage (bascule au Maghrib comprise) ; et, si le
        // début du mois en cours a été noté par la question de la veille, le décalage est sans effet (décision du 02/12).
        // L'un ou l'autre : les deux ne tiennent pas entre « + » et « − » (revue du 11/12).
        detail = { v ->
            hijriOffsetNote(settings, Instant.now(), labels, context, short = true)
                ?: SeliDay.snapshot(Instant.now(), settings.copy(hijriOffset = v))?.hijri?.let(labels::hijri)
        },
        onChange = { v -> update { it.copy(hijriOffset = v) } },
    )
}

/**
 * « Sans effet ce mois-ci : réponse du … » : le début du mois hégirien en cours a été noté par la question de la veille,
 * le décalage n'y change rien pendant ce mois (décision du 02/12, Q9) ; null sinon.
 */
internal fun hijriOffsetNote(settings: SeliSettings, now: Instant, labels: Labels, context: android.content.Context, short: Boolean = false): String? {
    val current = SeliDay.snapshot(now, settings)?.hijri ?: return null
    val noted = settings.observedMonthStarts[HijriCalendar.key(current.year, current.month)] ?: return null
    // Entre « + » et « − », la phrase entière est coupée en texte agrandi ; elle est dans la liste des réglages.
    if (short) return context.getString(R.string.hijri_offset_no_effect_short)
    return context.getString(R.string.hijri_offset_no_effect, labels.dayDate(noted))
}

@Composable
fun ImsakScreen(settings: SeliSettings, update: ((SeliSettings) -> SeliSettings) -> Unit, done: () -> Unit = {}) {
    val context = LocalContext.current
    val zero = stringResource(R.string.imsak_zero)
    val format = stringResource(R.string.imsak_value)
    StepperScreen(
        onDone = done,
        title = stringResource(R.string.set_imsak),
        value = settings.safeImsakMinutes,
        range = SeliSettings.IMSAK_RANGE,
        format = { if (it == 0) zero else String.format(context.shownLocale(), format, it) },
        onChange = { v -> update { it.copy(imsakMinutes = v) } },
    )
}

/**
 * Rappels (cahier 11, décision du 29/11) : un interrupteur général, puis prière par prière.
 * Le Chourouq est proposé mais désactivé par défaut (ce n'est pas une prière).
 */
@Composable
fun RemindersSettingsScreen(
    settings: SeliSettings,
    update: ((SeliSettings) -> SeliSettings) -> Unit,
    done: () -> Unit = {},
    open: (SettingsPage) -> Unit = {},
) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        update { it.copy(remindersEnabled = granted) }
    }
    var exact by remember { androidx.compose.runtime.mutableStateOf(tech.bagaly.seli.reminders.Reminders.canScheduleExact(context)) }
    var allowed by remember { androidx.compose.runtime.mutableStateOf(notificationsAllowed(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        exact = tech.bagaly.seli.reminders.Reminders.canScheduleExact(context)
        allowed = notificationsAllowed(context)
        onPauseOrDispose { }
    }
    val saved = rememberSavedConfirmation(done)
    ListScreen(onConfirm = saved::show) {
        item { ListHeader { Text(stringResource(R.string.set_reminders)) } }
        // Notifications refusées : le dire, et ouvrir les paramètres de l'appli (après deux refus, Android ne
        // repose plus la question ; revue du 01/12, BC14). Au retour, l'ouverture de l'appli reprogramme tout.
        if (!allowed) {
            item { Note(stringResource(R.string.notifications_denied)) }
            item {
                SettingRow(stringResource(R.string.notifications_allow), null) {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    try {
                        context.startActivity(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        // Écran des détails de l'appli absent sur certaines montres : rien plutôt qu'un plantage.
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(("package:" + context.packageName).toUri()),
                            )
                        }
                    }
                }
            }
        }
        item {
            SwitchRow(stringResource(R.string.reminders_switch), settings.remindersEnabled, { on ->
                if (on) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else update { it.copy(remindersEnabled = false) }
            })
        }
        if (settings.remindersEnabled) {
            // Heure exacte (cahier 18.4) : refusée par défaut depuis Android 14 ; sinon quelques minutes de retard.
            // Rien à dire quand l'heure exacte est autorisée (revue du 02/12 : « Heure exacte : autorisée » était du jargon).
            // Juste sous l'interrupteur des rappels (Daouda, 09/12) : tout en bas de la liste, on ne la voyait pas.
            if (!exact) item {
                // Note entière, sur autant de lignes qu'il faut : coupée à deux lignes à la taille de texte de la Pixel Watch 3
                // de Daouda (BC95, 08/12).
                SettingRow(stringResource(R.string.exact_alarm_ask), stringResource(R.string.exact_alarm_note), maxLines = Int.MAX_VALUE) {
                    openExactAlarmSettings(context)
                }
            }
            item { SettingRow(stringResource(R.string.reminders_advance), reminderAdvanceLabel(settings.safeReminderAdvance)) { open(SettingsPage.REMINDER_ADVANCE) } }
            item {
                // Vibration forte (décision du 09/12) : la montre la fait sentir tout de suite, pour choisir en connaissance.
                // En haut, avant la liste des prières (Daouda, 09/12) : on parcourt la liste, pas toujours jusqu'en bas.
                SwitchRow(
                    stringResource(R.string.reminders_strong),
                    settings.strongVibration,
                    { on ->
                        update { it.copy(strongVibration = on) }
                        tech.bagaly.seli.reminders.Reminders.preview(context, strong = on)
                    },
                    detail = stringResource(R.string.reminders_strong_detail),
                )
            }
            item { ListHeader { Text(stringResource(R.string.reminders_which)) } }
            PrayerKind.entries.forEach { kind ->
                item {
                    SwitchRow(
                        labels.prayer(kind),
                        kind in settings.reminderKinds,
                        { on -> update { s -> s.copy(reminderKinds = if (on) s.reminderKinds + kind else s.reminderKinds - kind) } },
                        detail = if (kind == PrayerKind.SUNRISE) stringResource(R.string.prayer_sunrise_detail) else null,
                    )
                }
            }
            item {
                SwitchRow(
                    stringResource(R.string.reminders_imsak),
                    settings.imsakReminder,
                    { on -> update { it.copy(imsakReminder = on) } },
                    detail = stringResource(R.string.reminders_imsak_detail),
                )
            }
            // Calage sur une seule date : rappel de la deuxième, à couper ou à remettre ici (16/12).
            settings.place?.let { MosquePlan.reminderDate(settings, java.time.LocalDate.now(it.zoneId)) }?.let { date ->
                item {
                    SwitchRow(
                        stringResource(R.string.mosque_remind, labels.dayMonth(date)),
                        settings.mosqueRemindOn != null,
                        { on -> update { it.copy(mosqueRemindOn = if (on) date else null) } },
                        detail = stringResource(R.string.mosque_remind_detail, labels.dayMonth(date)),
                    )
                }
            }
            if (settings.reminderKinds.isEmpty()) item { Note(stringResource(R.string.reminders_none_selected)) }
        }
    }
}

/** Langue de l'appli : celle de la montre, ou l'une des cinq de Seli (réglage par appli d'Android 13). */
@Composable
fun LanguageScreen(done: () -> Unit) {
    val context = LocalContext.current
    ChoiceScreen(
        title = stringResource(R.string.set_language),
        options = listOf(
            Choice("", stringResource(R.string.lang_system)),
            Choice("fr", stringResource(R.string.lang_fr)),
            Choice("en", stringResource(R.string.lang_en)),
            Choice("ar", stringResource(R.string.lang_ar)),
            Choice("tr", stringResource(R.string.lang_tr)),
            Choice("ur", stringResource(R.string.lang_ur)),
        ),
        selected = currentLanguage(context),
        onSelect = { tag ->
            context.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            // Les complications et la tuile se réécrivent dans la nouvelle langue.
            SurfaceUpdater.requestAll(context)
        },
        onDone = done,
    )
}

private fun currentLanguage(context: android.content.Context): String =
    context.getSystemService(LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty()

@Composable
private fun languageLabel(tag: String): String = when (tag) {
    "fr" -> stringResource(R.string.lang_fr)
    "en" -> stringResource(R.string.lang_en)
    "ar" -> stringResource(R.string.lang_ar)
    "tr" -> stringResource(R.string.lang_tr)
    "ur" -> stringResource(R.string.lang_ur)
    else -> stringResource(R.string.lang_system)
}

/** Chiffres en arabe et en ourdou : ceux d'Android pour la langue, orientaux ou occidentaux. L'écran se redessine aussitôt. */
@Composable
fun DigitsScreen(done: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val activity = androidx.activity.compose.LocalActivity.current
    val locale = context.shownLocale()
    ChoiceScreen(
        title = stringResource(R.string.set_digits),
        options = Digits.entries.map { Choice(it, digitsLabel(it), if (it == Digits.AUTO) null else sample(locale, it)) },
        selected = app.digits,
        onSelect = {
            app.digits = it
            SurfaceUpdater.requestAll(app)
            // Comme un changement de langue : tout l'écran est refait avec les nouveaux chiffres.
            activity?.recreate()
        },
        onDone = done,
    )
}

private fun sample(locale: Locale, digits: Digits): String = "12:30".localDigits(Languages.withDigits(locale, digits))

@Composable
private fun digitsLabel(digits: Digits): String = stringResource(
    when (digits) {
        Digits.AUTO -> R.string.digits_auto
        Digits.EASTERN -> R.string.digits_eastern
        Digits.WESTERN -> R.string.digits_western
    },
)

@Composable
private fun remindersSummary(settings: SeliSettings, labels: Labels): String {
    if (!settings.remindersEnabled) return stringResource(R.string.reminders_off)
    // Aucune prière, mais l'imsak vibre encore en Ramadan : ne pas dire « Désactivés » (revue du 11/12).
    if (settings.reminderKinds.isEmpty()) {
        val imsak = settings.imsakReminder && settings.ramadanMode == RamadanMode.AUTO
        return stringResource(if (imsak) R.string.imsak else R.string.reminders_off)
    }
    val prayers = PrayerKind.entries.filter { it.isPrayer }
    if (settings.reminderKinds.containsAll(prayers) && PrayerKind.SUNRISE !in settings.reminderKinds) {
        return stringResource(R.string.reminders_all)
    }
    return PrayerKind.entries.filter { it in settings.reminderKinds }.joinToString(stringResource(R.string.list_separator)) { labels.prayer(it) }
}

@Composable
private fun offsetLabel(v: Int): String = if (v == 0) stringResource(R.string.offset_none) else stringResource(R.string.offset_value, signed(v, LocalContext.current.shownLocale()))

@Composable
private fun imsakLabel(v: Int): String = if (v == 0) stringResource(R.string.imsak_zero) else stringResource(R.string.imsak_value, v)

private fun highLatitudeLabel(mode: HighLatitudeMode): Int = when (mode) {
    HighLatitudeMode.AUTO -> R.string.hl_auto
    HighLatitudeMode.MIDDLE_OF_NIGHT -> R.string.hl_middle
    HighLatitudeMode.SEVENTH_OF_NIGHT -> R.string.hl_seventh
    HighLatitudeMode.TWILIGHT_ANGLE -> R.string.hl_angle
}

private fun specialLabel(s: SpecialDaysSetting): Int = when (s) {
    SpecialDaysSetting.MAIN -> R.string.special_main
    SpecialDaysSetting.ALL -> R.string.special_all
    SpecialDaysSetting.NONE -> R.string.special_none
}

/** Langue de l'écran, et non celle de la montre (Seli en français sur une montre en arabe : « +5 », pas « +٥ »). */
private fun android.content.Context.shownLocale(): Locale = resources.configuration.locales[0]

private fun angle(v: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(v) + "°"

/** Notifications autorisées (Android 13+ : permission à l'exécution) et non coupées dans les paramètres. */
internal fun notificationsAllowed(context: android.content.Context): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
        androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()

/**
 * Écran système « Alarmes et rappels » (la liste des applis : l'utilisateur y touche Seli) ; certaines montres ne l'ont
 * pas : repli sur la fiche de l'appli. Sans l'adresse « package:… » : les Paramètres de la Pixel Watch 3 (version de
 * décembre 2026) plantent en la lisant (« This isn't a hierarchical URI ») et l'on restait sur Seli sans rien voir
 * (test interne du 12/12, BC117) ; sans adresse, ils ouvrent la liste, comme les émulateurs Wear OS 4 à 6.
 */
internal fun openExactAlarmSettings(context: android.content.Context) {
    val uri = ("package:" + context.packageName).toUri()
    try {
        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
    } catch (_: android.content.ActivityNotFoundException) {
        runCatching {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(uri))
        }
    }
}
