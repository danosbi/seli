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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.wear.compose.material3.Button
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
import tech.bagaly.seli.R
import tech.bagaly.seli.surfaces.FaceLink
import tech.bagaly.seli.surfaces.FaceToLink
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.eve.EveAnswer
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Tone
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import tech.bagaly.seli.ui.rememberNow
import tech.bagaly.seli.ui.phoneAppRow
import tech.bagaly.seli.ui.rememberPhoneAppDisplay
import tech.bagaly.seli.ui.spokenAs
import tech.bagaly.seli.ui.theme.SeliColors
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant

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
    /** Page « Appli du téléphone » (ligne discrète juste avant Réglages, règle du 14/12). */
    onPhoneApp: () -> Unit = {},
    onFaceHelp: () -> Unit = {},
    onRamadanCalendar: () -> Unit = {},
    onEve: () -> Unit = {},
    /** Fuseau de la montre en direct (note « Horaires à l'heure de … »). */
    deviceZone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    /** La montre a changé de fuseau depuis le choix du lieu : carte « Mettre à jour votre ville ? » (décision du 05/12). */
    zoneChange: Boolean = false,
    /** Lecture de la position en cours (relecture des 6 h en position automatique). */
    locating: Boolean = false,
    onUseLocation: () -> Unit = {},
    onChooseCity: () -> Unit = {},
    onKeepCity: () -> Unit = {},
    /** Heure courante (remplacée dans les tests, BC33). */
    clock: () -> Instant = Instant::now,
) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val now by rememberNow(clock)
    val snapshot = remember(settings, now) { SeliDay.snapshot(now, settings) }
    val phone = rememberPhoneAppDisplay(tech.bagaly.seli.core.sync.PhoneAppRule.Place.HOME)
    // Cadran installé avant l'appli : il n'affiche pas les prières tant qu'on ne l'a pas relié (J3).
    val faceToLink = remember(now) { FaceLink.faceToLink(context) }
    // Rappels actifs sans heure exacte (BC97, décision du 08/12) : une carte pour l'autoriser, relue au retour des
    // réglages du système. Rien si les notifications sont refusées (les rappels ne peuvent pas vibrer de toute façon).
    var exactMissing by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(settings.remindersEnabled) {
        exactMissing = settings.remindersEnabled && tech.bagaly.seli.ui.settings.notificationsAllowed(context) &&
            !tech.bagaly.seli.reminders.Reminders.canScheduleExact(context)
        onPauseOrDispose { }
    }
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
        // Changement de fuseau de la montre (décision du 05/12, recette point 2) : en haut, jusqu'à une réponse ;
        // « Garder » la masque jusqu'au prochain changement de fuseau.
        val place0 = settings.place
        if (zoneChange && place0 != null) {
            item {
                Text(
                    stringResource(R.string.zone_changed, utcOffset(deviceZone, now)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeliColors.GoldLight,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = onUseLocation,
                    enabled = !locating,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(if (locating) R.string.onb_locating else R.string.onb_use_location)) },
                )
            }
            item { FilledTonalButton(onClick = onChooseCity, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.onb_choose_city)) }) }
            item {
                FilledTonalButton(
                    onClick = onKeepCity,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.zone_keep, place0.name ?: ""), maxLines = 2) },
                )
            }
        }
        if (snapshot == null || zone == null) {
            item { Note(stringResource(R.string.today_polar)) }
        } else {
            // La prochaine prière d'abord, en grand (revue experte du 30/11).
            val primary = Surface.of(snapshot).primary
            item {
                Column(
                    // TalkBack : une seule annonce, « Fajr, 07:17, demain, dans 7 h 26 » (BC103).
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(labels.moment(primary), color = SeliColors.GoldLight, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    val primaryTime = labels.time(primary, zone)
                    Text(
                        primaryTime,
                        modifier = Modifier.semantics { contentDescription = labels.spoken(primaryTime) },
                        color = SeliColors.GoldLight,
                        style = MaterialTheme.typography.displaySmall,
                        maxLines = 1,
                    )
                    val tomorrow = primary.instant.atZone(zone).toLocalDate() != snapshot.date
                    Text(
                        stringResource(
                            if (tomorrow) R.string.in_time_tomorrow else R.string.in_time,
                            labels.duration(Duration.between(now, primary.instant)),
                        ),
                        color = SeliColors.Sand,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            // Lieu dans un autre fuseau que la montre (voyage) : les horaires sont à l'heure de la ville, alors que l'heure
            // en haut est celle de la montre ; on le dit (décision du 05/12 : décalage de la ville, tout de suite après
            // le changement de fuseau). Sous la prochaine prière, qui reste visible (revue du 02/12).
            val place = settings.place
            if (place != null && cityTimeDiffers(place.zoneId, deviceZone, now)) {
                item { Note(stringResource(R.string.today_city_time, labels.ofCity(place.name.orEmpty()), utcOffset(place.zoneId, now))) }
            }
            snapshot.hijri?.let { item { Note(labels.hijri(it)) } }
            snapshot.badge?.let { badge ->
                item {
                    val badgeText = labels.badge(badge)
                    Text(
                        text = badgeText,
                        color = when (badge.tone) {
                            Tone.GOLD -> SeliColors.GoldLight
                            Tone.NEUTRAL -> SeliColors.Sand
                            Tone.GRAY -> SeliColors.Gray
                        },
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().spokenAs(badgeText, labels.spokenText(badgeText)),
                    )
                }
            }
            eve?.let { e ->
                // Question de la veille (cahier 6.1) : une carte qui ouvre les réponses (aussi dans la notification).
                item {
                    val texts = labels.eveQuestion(e, EveQuestion.daysAfterEve(e, snapshot.date))
                    Button(
                        onClick = onEve,
                        modifier = Modifier.fillMaxWidth(),
                        // La question entière, sur autant de lignes qu'il faut (« …Dhou al-hijja commence-t-il demain chez vous ? »).
                        label = { Text(texts.title ?: texts.question, maxLines = Int.MAX_VALUE) },
                        secondaryLabel = texts.title?.let { { Text(texts.question, maxLines = Int.MAX_VALUE) } },
                    )
                }
            }
            if (faceToLink != null) {
                item {
                    FilledTonalButton(
                        onClick = onFaceHelp,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.face_help_title)) },
                        secondaryLabel = { Text(stringResource(R.string.face_help_card, faceToLink.name), maxLines = Int.MAX_VALUE) },
                    )
                }
            }
            if (exactMissing) {
                item {
                    FilledTonalButton(
                        onClick = { tech.bagaly.seli.ui.settings.openExactAlarmSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.exact_alarm_ask)) },
                        secondaryLabel = { Text(stringResource(R.string.today_exact_card), maxLines = Int.MAX_VALUE) },
                    )
                }
            }
            snapshot.ramadan?.let { r ->
                // « Fin du suhoor : Fajr hh:mm » : le jeûne commence au Fajr ; l'imsak n'est qu'une marge.
                item {
                    val fajr = stringResource(R.string.prayer_fajr) + " " + labels.time(PrayerTime(r.fajr, r.fajrApproximate), zone)
                    Note(stringResource(R.string.label_value, stringResource(R.string.suhoor_end), fajr))
                }
                if (r.imsakMinutes > 0 && primary !is tech.bagaly.seli.core.day.Moment.Imsak) {
                    item {
                        val imsak = labels.time(PrayerTime(r.imsak, r.fajrApproximate), zone)
                        Note(stringResource(R.string.label_value, stringResource(R.string.imsak), imsak))
                    }
                }
                if (primary !is tech.bagaly.seli.core.day.Moment.Iftar) {
                    item { Note(stringResource(R.string.label_value, stringResource(R.string.iftar), labels.time(PrayerTime(r.iftar), zone))) }
                }
            }
            // Après l'Icha, les horaires de demain sous un titre « Demain » (décision du 01/12, Q3).
            val listed = snapshot.listed
            if (snapshot.showsTomorrow) {
                item { ListHeader { Text(stringResource(R.string.badge_tomorrow_title), color = SeliColors.GoldLight) } }
            }
            val friday = listed.date.dayOfWeek == DayOfWeek.FRIDAY
            PrayerKind.entries.forEach { kind ->
                item {
                    val time = listed[kind]
                    val isNext = snapshot.next.kind == kind && snapshot.next.date == listed.date
                    PrayerRow(
                        name = labels.prayer(kind, friday),
                        detail = when {
                            kind == PrayerKind.SUNRISE -> stringResource(R.string.prayer_sunrise_detail)
                            // Joumou'a à l'heure de la mosquée : celle du Dhohr reste visible (décision du 11/12).
                            kind == PrayerKind.DHUHR -> listed.fridayDhuhr?.let { stringResource(R.string.jumuah_dhuhr_detail, labels.time(it, zone)) }
                            else -> null
                            // Iqama réglée pour cette prière (17/12).
                        } ?: Iqama.of(listed, kind, settings)?.let { stringResource(R.string.iqama_detail, labels.time(it, zone)) },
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
            if (listed.times.values.any { it.approximate }) {
                // Texte des hautes latitudes (décision du 30/11) : les avis diffèrent pour le jeûne.
                item { Note(labels.withDigits(R.string.high_latitude_fasting)) }
            }
            if (snapshot.ramadan != null && settings.place?.countryCode == "FR") {
                item { Note(labels.withDigits(R.string.ramadan_france_note)) }
            }
        }
        if (showRamadanCalendar) item { MenuButton(stringResource(R.string.menu_ramadan_calendar), onRamadanCalendar) }
        item { MenuButton(labels.withDigits(R.string.menu_week), onWeek) }
        item { MenuButton(stringResource(R.string.menu_qibla), onQibla) }
        phoneAppRow(phone, onPhoneApp)
        item { MenuButton(stringResource(R.string.menu_settings), onSettings) }
    }
}

/** Réponses à la question de la veille (ouvert depuis la carte de l'écran Aujourd'hui). */
@Composable
fun EveScreen(
    settings: SeliSettings,
    onAnswer: (java.time.LocalDate, EveAnswer) -> Unit,
    done: () -> Unit,
    /** Heure courante (remplacée dans les tests). */
    clock: () -> Instant = Instant::now,
) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    // Relue : la question ouverte le soir et retrouvée le lendemain doit dire « aujourd'hui », plus « demain ».
    val now by rememberNow(clock)
    val eve = remember(settings, now) { EveQuestion.pending(now, settings) }
    val zone = settings.place?.zoneId ?: return
    if (eve == null) {
        LaunchedEffect(Unit) { done() }
        return
    }
    val texts = labels.eveQuestion(eve, EveQuestion.daysAfterEve(eve, now.atZone(zone).toLocalDate()))
    ListScreen {
        texts.title?.let { title -> item { ListHeader { Text(title, textAlign = TextAlign.Center, maxLines = Int.MAX_VALUE) } } }
        item {
            if (texts.title == null) ListHeader { Text(texts.question, textAlign = TextAlign.Center, maxLines = Int.MAX_VALUE) }
            else Text(texts.question, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        texts.subtitle?.let { subtitle -> item { Note(subtitle) } }
        texts.answers.forEach { (answer, label) ->
            item {
                FilledTonalButton(
                    onClick = { onAnswer(eve.date, answer); done() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(label) },
                )
            }
        }
        item { Note(stringResource(R.string.eve_can_correct)) }
    }
}

/** Une ligne « nom … heure » ; [detail] sous le nom (« fin du Fajr » pour le Chourouq, cahier 4.4). */
@Composable
fun PrayerRow(name: String, detail: String?, time: String, color: Color, bold: Boolean) {
    val nextLabel = stringResource(R.string.next_prayer_a11y)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            // Une ligne = une annonce pour TalkBack ; la prochaine prière est annoncée comme telle.
            .semantics(mergeDescendants = true) { if (bold) stateDescription = nextLabel },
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
                Text(detail, color = SeliColors.Dim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        val spoken = remember(time) { Labels(context).spoken(time) }
        Text(
            time,
            modifier = Modifier.semantics { contentDescription = spoken },
            softWrap = false,
            color = color,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun MenuButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), label = { Text(label) })
}

/** Comment relier un de nos cadrans à l'appli quand il a été installé avant elle. */
@Composable
fun FaceHelpScreen() {
    val context = LocalContext.current
    // Relié entre-temps : la consigne générale reste juste, au nom de Seli.
    val face = remember { FaceLink.faceToLink(context) ?: FaceToLink(context.getString(R.string.app_name), addedBeforeApp = false) }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.face_help_title), textAlign = TextAlign.Center) } }
        faceHelp(face, FaceLink.canOpenPicker(context)) { FaceLink.openPicker(context) }
        item { Note(stringResource(R.string.face_help_manual)) }
    }
}

/** Quoi faire quand [face] n'affiche pas les prières (aide du cadran et fin de l'accueil). */
internal fun androidx.wear.compose.foundation.lazy.ScalingLazyListScope.faceHelp(face: FaceToLink, canOpen: Boolean, open: () -> Unit) {
    item {
        Text(
            stringResource(if (face.addedBeforeApp) R.string.face_before_app else R.string.face_help_simple, face.name),
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
    }
    if (canOpen) {
        item {
            Button(onClick = open, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.face_open_list)) }
        }
        item { Note(stringResource(R.string.face_open_list_note, face.name)) }
    }
}

/** Vrai si le fuseau de la ville n'a pas, en ce moment, le même décalage que la montre. */
internal fun cityTimeDiffers(city: java.time.ZoneId, device: java.time.ZoneId = java.time.ZoneId.systemDefault(), now: java.time.Instant = java.time.Instant.now()): Boolean =
    city.rules.getOffset(now) != device.rules.getOffset(now)

/** « UTC+1 », « UTC+0 », « UTC+5:30 » (UTC+0 comme dans la recette du 04/12, à côté de « UTC+1 »). */
internal fun utcOffset(zone: java.time.ZoneId, now: java.time.Instant = java.time.Instant.now()): String {
    val seconds = zone.rules.getOffset(now).totalSeconds
    if (seconds == 0) return "UTC+0"
    val sign = if (seconds > 0) "+" else "−"
    val h = kotlin.math.abs(seconds) / 3600
    val m = kotlin.math.abs(seconds) % 3600 / 60
    return "UTC$sign$h" + if (m != 0) ":" + m.toString().padStart(2, '0') else ""
}
