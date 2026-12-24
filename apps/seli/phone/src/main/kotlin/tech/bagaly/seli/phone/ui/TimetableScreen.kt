package tech.bagaly.seli.phone.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.phone.PhonePlaces
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.mosque.MosqueFit
import tech.bagaly.seli.core.mosque.MosqueFitResult
import tech.bagaly.seli.core.mosque.TimetableFit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tech.bagaly.seli.phone.PhoneLabels
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.scan.MonthPage
import tech.bagaly.seli.phone.scan.ScanViewModel
import tech.bagaly.seli.phone.ui.theme.SeliColors
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Types de fichiers proposés : PDF, images, CSV et texte. */
private val DOCUMENT_TYPES = arrayOf(
    "application/pdf", "image/*", "text/csv", "text/comma-separated-values", "text/plain", "text/tab-separated-values",
    // Types donnés aux CSV par certains gestionnaires de fichiers.
    "application/vnd.ms-excel", "text/x-csv", "application/csv",
)

/** Calendrier de l'année (maquette « Calendrier ») : lire, vérifier mois par mois, envoyer à la montre. */
@Composable
fun ColumnScope.TimetableContent(
    settings: SeliSettings,
    canSend: Boolean,
    sending: Boolean,
    send: (MosqueTimetable?, () -> Unit) -> Unit,
    apply: ((SeliSettings) -> SeliSettings, () -> Unit) -> Unit,
) {
    val vm: ScanViewModel = viewModel()
    val context = LocalContext.current
    val labels = remember(context) { PhoneLabels(context) }
    val watchPlace = settings.place ?: return
    // Ville du calendrier (décision de Daouda du 13/12) : celle de la montre par défaut, une autre au choix. Les heures
    // lues sont vérifiées avec le calcul de cette ville.
    val place = vm.cityFor(watchPlace)
    val citySettings = settings.copy(place = place)
    androidx.compose.runtime.LaunchedEffect(place) { vm.placeIs(place) }
    val today = LocalDate.now(place.zoneId)
    var pickCity by rememberSaveable { mutableStateOf(false) }
    var confirmCity by rememberSaveable { mutableStateOf(false) }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var noCamera by rememberSaveable { mutableStateOf(false) }
    // Nom de la mosquée gardé même si un mois redevient à vérifier (page ajoutée, mois changé).
    var name by rememberSaveable { mutableStateOf(settings.timetable?.name.orEmpty()) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.add(uri, citySettings, today)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = photoUri?.let(Uri::parse)
        if (ok && uri != null) vm.add(uri, citySettings, today) else if (uri != null) vm.forgetCancelledPhoto(uri)
    }
    fun photo() {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        // Photos d'avant (lecture interrompue, appli fermée) : aucune n'est gardée.
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "calendrier-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".photos", file)
        photoUri = uri.toString()
        try {
            takePhoto.launch(uri)
        } catch (_: android.content.ActivityNotFoundException) {
            photoUri = null
            noCamera = true
        }
    }

    // Calendrier déjà sur la montre.
    settings.timetable?.let { t -> OnWatch(t, watchPlace, labels, canSend && !sending) { send(null) {} } }

    if (vm.pages.isEmpty()) {
        Note(stringResource(R.string.timetable_intro))
        CityRow(place, watchPlace, enabled = !vm.reading) { pickCity = true }
        // Les deux cadres gardent la même hauteur, même quand un texte passe sur deux lignes (revue de design du 13/12).
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SourceButton(R.drawable.ic_file, R.string.timetable_file, R.string.timetable_file_detail, !vm.reading) { pickFile.launch(DOCUMENT_TYPES) }
            SourceButton(R.drawable.ic_camera, R.string.timetable_photo, R.string.timetable_photo_detail, !vm.reading) { photo() }
        }
        if (vm.reading) Reading()
        listOf(R.string.timetable_rule_local, R.string.timetable_rule_nothing_invented, R.string.timetable_rule_after).forEach {
            Bullet(stringResource(it))
        }
        Note(stringResource(R.string.timetable_rule_digits))
        // Plus de calendrier sur la montre (retiré) : « Envoyé » n'a plus lieu d'être (4e tour).
        vm.sentName?.takeIf { settings.timetable != null }?.let { Text(stringResource(R.string.sent_to_watch), color = SeliColors.OkText, fontWeight = FontWeight.SemiBold) }
    } else {
        Review(vm, citySettings, labels)
        if (vm.reading) Reading()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { pickFile.launch(DOCUMENT_TYPES) }, enabled = !vm.reading) { Text(stringResource(R.string.timetable_add_file), color = SeliColors.GoldLight) }
            TextButton(onClick = { photo() }, enabled = !vm.reading) { Text(stringResource(R.string.timetable_add_photo), color = SeliColors.GoldLight) }
        }
        if (vm.allVerified) {
            // Changer de ville efface les mois lus : demandé d'abord.
            CityRow(place, watchPlace, enabled = !vm.reading) { confirmCity = true }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text(stringResource(R.string.timetable_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val timetable = remember(vm.pages, name) { vm.build(name, place) }
            val first = timetable.firstDate
            val last = timetable.lastDate
            // Aucun jour gardé (pages vidées à la relecture) : rien à envoyer (revue du 12/12).
            if (first == null || last == null) {
                Note(stringResource(R.string.timetable_no_days))
            } else {
                // Jours que la montre suivra : les cinq prières lues (un jour incomplet reste calculé).
                val complete = timetable.days.count { (_, t) -> PrayerKind.entries.filter { it.isPrayer }.all { it in t } }
                Note(pluralStringResource(R.plurals.timetable_ready, complete, complete, labels.inlineDate(first), labels.inlineDate(last)))
            }
            // Les autres jours (décision de Daouda du 14/12) : calcul calé sur ce calendrier, imsak de l'affiche.
            val others = otherDays(timetable, place, watchPlace, settings, vm.imsak, labels)
            PrimaryButton(stringResource(R.string.send_to_watch), Modifier.fillMaxWidth(), enabled = canSend && !sending && first != null && others.ready) {
                // Gardé dans le modèle : l'écran a pu tourner pendant l'attente de la montre (3e tour).
                val snapshot = vm.pages
                val calc = others.calc
                val imsak = others.imsak
                // Réglages d'abord, puis le calendrier : les envois partent dans l'ordre.
                if (calc != null || imsak != null) apply({ s ->
                    s.copy(
                        calc = calc ?: s.calc,
                        methodConfirmed = s.methodConfirmed || calc != null,
                        imsakMinutes = imsak ?: s.imsakMinutes,
                    )
                }, {})
                send(timetable) { vm.sent(timetable.name.orEmpty(), snapshot) }
            }
            if (!canSend) Note(stringResource(R.string.watch_needed))
        }
    }

    if (pickCity) {
        CityDialog(
            title = stringResource(R.string.timetable_city),
            note = stringResource(R.string.timetable_city_note),
            onPicked = { vm.choose(it) },
            onDismiss = { pickCity = false },
        )
    }
    if (confirmCity) {
        AlertDialog(
            onDismissRequest = { confirmCity = false },
            text = { Text(stringResource(R.string.timetable_city_confirm)) },
            confirmButton = { TextButton(onClick = { confirmCity = false; pickCity = true }) { Text(stringResource(R.string.timetable_city_change)) } },
            dismissButton = { TextButton(onClick = { confirmCity = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = SeliColors.NightHigh,
        )
    }

    if (noCamera) {
        AlertDialog(
            onDismissRequest = { noCamera = false },
            text = { Text(stringResource(R.string.scan_no_camera)) },
            confirmButton = { TextButton(onClick = { noCamera = false }) { Text(stringResource(R.string.ok)) } },
            containerColor = SeliColors.NightHigh,
        )
    }

    vm.message?.let { (res, count) ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            text = { Text(if (res == R.plurals.scan_skipped_pages) pluralStringResource(R.plurals.scan_skipped_pages, count, count) else stringResource(res)) },
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text(stringResource(R.string.ok)) } },
            containerColor = SeliColors.NightHigh,
        )
    }
}

/** Ce que l'envoi change en plus du calendrier : [calc] et [imsak] null si rien ; [ready] faux pendant le calcul. */
private class OtherDays(val calc: CalcSettings?, val imsak: Int?, val ready: Boolean)

/**
 * Les autres jours (décision de Daouda du 14/12) : pour les jours hors du calendrier, le calcul le plus proche de la
 * mosquée ([TimetableFit], jours du Ramadan écartés), et l'imsak de l'affiche. Chacun s'applique seulement si
 * l'utilisateur le garde coché. Calage seulement pour la ville de la montre : ailleurs, ses minutes ne valent pas.
 */
@Composable
private fun ColumnScope.otherDays(
    timetable: MosqueTimetable,
    place: Place,
    watchPlace: Place,
    settings: SeliSettings,
    posterImsak: Int?,
    labels: PhoneLabels,
): OtherDays {
    val here = timetable.appliesTo(watchPlace)
    val plan = remember(timetable.days, here) { if (here) TimetableFit.plan(timetable.days) else null }
    val fit by produceState<Pair<Boolean, MosqueFitResult?>>(false to null, plan, place, settings.calc) {
        value = false to null
        value = true to plan?.let { withContext(Dispatchers.Default) { MosqueFit.fit(place, it.days, settings.calc) } }
    }
    var useFit by rememberSaveable { mutableStateOf(true) }
    var useImsak by rememberSaveable { mutableStateOf(true) }
    val imsak = posterImsak?.takeIf { it != settings.imsakMinutes && it in SeliSettings.IMSAK_RANGE }
    val (done, result) = fit
    if (plan == null && imsak == null) return OtherDays(null, null, ready = true)
    val locale = LocalConfiguration.current.locales[0]
    Section(stringResource(R.string.timetable_fit_title)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (plan != null) {
                Note(stringResource(R.string.timetable_fit_intro))
                if (!done) {
                    Row(
                        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(24.dp), color = SeliColors.Gold, strokeWidth = 3.dp)
                        Text(stringResource(R.string.timetable_fit_computing), color = SeliColors.Gray)
                    }
                } else if (result == null) {
                    Text(stringResource(R.string.mosque_none), fontSize = 15.sp)
                } else {
                    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(labels.methodLabel(result), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = SeliColors.GoldLight)
                        labels.resultLines(result).forEach { Text(it, fontSize = 14.sp) }
                        Text(labels.gap(result), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SeliColors.OkText)
                    }
                    result.warnings.forEach { Note(labels.warning(it)) }
                }
                if (plan.ramadanOnly) Note(stringResource(R.string.timetable_fit_ramadan))
                if (plan.missing.isNotEmpty()) {
                    val names = plan.missing.map { it.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale).lowercase(locale) }
                    val months = if (names.size == 1) names[0] else stringResource(R.string.timetable_fit_and, names[0], names[1])
                    Note(stringResource(R.string.timetable_fit_missing, months))
                }
            }
        }
        if (plan != null && result != null) {
            RowDivider()
            SwitchRow(stringResource(R.string.timetable_fit_apply), useFit, detail = stringResource(R.string.timetable_fit_apply_detail)) { useFit = it }
        }
        if (imsak != null) {
            RowDivider()
            SwitchRow(
                stringResource(R.string.timetable_imsak_apply),
                useImsak,
                detail = stringResource(R.string.timetable_imsak_detail, imsak, labels.imsak(settings.imsakMinutes)),
            ) { useImsak = it }
        }
    }
    return OtherDays(
        calc = result?.settings?.takeIf { useFit },
        imsak = imsak?.takeIf { useImsak },
        ready = plan == null || done,
    )
}

@Composable
private fun Reading() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        CircularProgressIndicator(Modifier.size(24.dp), color = SeliColors.Gold, strokeWidth = 3.dp)
        Text(stringResource(R.string.timetable_reading), color = SeliColors.Gray)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SourceButton(icon: Int, title: Int, detail: Int, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(SeliColors.NightHigh)
            .border(1.dp, SeliColors.NightLine, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 120.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = SeliColors.Gold, modifier = Modifier.size(28.dp))
        Text(stringResource(title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(stringResource(detail), fontSize = 13.sp, lineHeight = 18.sp, color = SeliColors.Gray)
    }
}

/**
 * Iqamas lues sur l'affiche, une ligne par prière : « Iqama, Fajr : 07:18 – 07:05 » (premier et dernier jour du mois).
 * Rien si l'affiche n'en a pas. Elles ne se corrigent pas ici : une case douteuse n'a pas été gardée.
 */
@Composable
private fun IqamasRead(page: MonthPage, labels: PhoneLabels) {
    for (prayer in PrayerKind.entries) {
        val times = page.iqamas.toSortedMap().values.mapNotNull { it[prayer] }
        if (times.isEmpty()) continue
        val range = listOf(times.first(), times.last()).distinct().joinToString(" – ", transform = labels::clock)
        Note(stringResource(R.string.label_value, stringResource(R.string.iqama_title, labels.prayer(prayer)), range))
    }
}

/** Nom d'un lieu à l'écran : sa ville, ou « Position choisie ». */
@Composable
private fun placeName(p: Place): String = p.name ?: stringResource(R.string.timetable_city_unnamed)

/**
 * Ville du calendrier (décision de Daouda du 13/12) : la ville réglée par défaut, « Changer » pour une autre. Autre
 * ville que celle de la montre : la montre ne suivra le calendrier que là-bas.
 */
@Composable
private fun CityRow(city: Place, watchPlace: Place, enabled: Boolean, onChange: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SeliColors.NightHigh).padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(stringResource(R.string.timetable_city), fontSize = 13.sp, color = SeliColors.Gray)
                Text(placeName(city), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onChange, enabled = enabled) { Text(stringResource(R.string.timetable_city_change), color = SeliColors.GoldLight) }
        }
        val elsewhere = CityIndex.distanceKm(city.latitude, city.longitude, watchPlace.latitude, watchPlace.longitude) > SeliSettings.LOCATION_MOVE_KM
        if (elsewhere) Note(stringResource(R.string.timetable_city_other, placeName(watchPlace), placeName(city)), Modifier.padding(end = 10.dp))
    }
}

/** Le calendrier en place sur la montre, et de quoi le retirer. */
@Composable
private fun OnWatch(t: MosqueTimetable, watchPlace: Place, labels: PhoneLabels, canRemove: Boolean, remove: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val french = PhoneLabels(LocalContext.current).isFrench
    // Ville du calendrier : la plus proche de son lieu, dans la liste hors ligne des villes (13/12).
    val city by produceState<String?>(null, t.latitude, t.longitude, french) {
        value = PhonePlaces(context).index().nearest(t.latitude, t.longitude)?.displayName(french)
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SeliColors.NightHigh).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.timetable_on_watch), fontSize = 13.sp, color = SeliColors.Gray)
        Text(t.name ?: stringResource(R.string.timetable_default_name), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        val first = t.firstDate
        val last = t.lastDate
        if (first != null && last != null) Text(stringResource(R.string.timetable_range, labels.inlineDate(first), labels.inlineDate(last)), fontSize = 13.sp, lineHeight = 18.sp, color = SeliColors.Gray)
        city?.let { c ->
            Text(stringResource(R.string.timetable_for, c), fontSize = 13.sp, color = SeliColors.Gray)
            // Montre réglée sur une autre ville : le calendrier attend son retour (13/12).
            if (!t.appliesTo(watchPlace)) Note(stringResource(R.string.timetable_city_other, placeName(watchPlace), c))
        }
        TextButton(onClick = { confirm = true }, enabled = canRemove) { Text(stringResource(R.string.timetable_remove), color = SeliColors.GoldLight) }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            text = { Text(stringResource(R.string.timetable_remove_confirm)) },
            confirmButton = { TextButton(onClick = { confirm = false; remove() }) { Text(stringResource(R.string.timetable_remove)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = SeliColors.NightHigh,
        )
    }
}

/** Vérification d'un mois : tableau, cases douteuses en évidence, correction au toucher. */
@Composable
private fun ColumnScope.Review(vm: ScanViewModel, settings: SeliSettings, labels: PhoneLabels) {
    val page = vm.pages.getOrNull(vm.current) ?: return
    // Dialogues gardés en tournant l'écran : case éditée codée « jour × 10 + prière ».
    var editingCode by rememberSaveable { mutableStateOf<Int?>(null) }
    val editing: Pair<Int, PrayerKind>? = editingCode?.let { it / 10 to PrayerKind.entries[it % 10] }
    var pickMonth by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { vm.show(vm.current - 1) }, enabled = vm.current > 0) {
            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = stringResource(R.string.timetable_previous))
        }
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = stringResource(R.string.timetable_change_month)) { pickMonth = true },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(labels.monthYear(page.month), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.timetable_progress, vm.pages.count { it.verified }, vm.pages.size),
                fontSize = 12.sp,
                color = SeliColors.Gray,
            )
        }
        IconButton(onClick = { vm.show(vm.current + 1) }, enabled = vm.current < vm.pages.lastIndex) {
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = stringResource(R.string.timetable_next))
        }
    }
    Note(stringResource(R.string.timetable_check))

    val columns = PrayerKind.entries
    // Grands caractères : cases de largeur fixe et tableau qui défile de côté, au lieu de minutes coupées (revue du 12/12).
    val scale = LocalDensity.current.fontScale
    val big = scale > 1.3f
    val cellWidth = (56 * scale).dp
    val dayWidth = if (big) (34 * scale).dp else 34.dp
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SeliColors.NightHigh)
            .then(if (big) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
    ) {
        // En-têtes muets pour TalkBack : chaque case dit déjà « Fajr du 5 : 06:47 ».
        Row(Modifier.then(if (big) Modifier else Modifier.fillMaxWidth()).padding(vertical = 8.dp).clearAndSetSemantics {}) {
            Text(stringResource(R.string.timetable_day), modifier = Modifier.width(dayWidth), fontSize = 11.sp, color = SeliColors.Gray, textAlign = TextAlign.Center)
            columns.forEach { k ->
                Text(shortName(k), modifier = Modifier.cell(this, big, cellWidth), fontSize = 11.sp, color = SeliColors.Gray, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        (1..page.month.lengthOfMonth()).forEach { d ->
            RowDivider()
            Row(Modifier.then(if (big) Modifier else Modifier.fillMaxWidth()).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(labels.number(d), modifier = Modifier.width(dayWidth).clearAndSetSemantics {}, fontSize = 13.sp, color = SeliColors.Gray, textAlign = TextAlign.Center)
                columns.forEach { k ->
                    val time = page.days[d]?.get(k)
                    val doubt = (d to k) in page.doubtful
                    val shown = time?.let(labels::short) ?: "–"
                    val spoken = stringResource(
                        R.string.label_value,
                        stringResource(R.string.timetable_prayer_day, labels.prayer(k), d),
                        (time?.let(labels::clock) ?: stringResource(R.string.timetable_empty)) +
                            if (doubt) ", " + stringResource(R.string.timetable_doubt_short) else "",
                    )
                    Text(
                        shown,
                        modifier = Modifier
                            .cell(this, big, cellWidth)
                            .heightIn(min = 48.dp)
                            .background(if (doubt) SeliColors.NightLine else SeliColors.NightHigh)
                            .clickable(role = Role.Button) { editingCode = d * 10 + k.ordinal }
                            .clearAndSetSemantics { contentDescription = spoken }
                            .padding(vertical = 15.dp),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        fontWeight = if (doubt) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            doubt -> SeliColors.GoldLight
                            time == null -> SeliColors.Gray
                            else -> SeliColors.Sand
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }

    page.doubtful.sortedWith(compareBy({ it.first }, { it.second.ordinal })).take(6).forEach { (d, k) ->
        val time = page.days[d]?.get(k)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SeliColors.NightLine).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = SeliColors.GoldLight, modifier = Modifier.size(18.dp))
            Text(
                stringResource(R.string.timetable_doubt, labels.prayer(k), d, time?.let(labels::clock) ?: "–"),
                fontSize = 13.sp,
                color = SeliColors.GoldLight,
            )
        }
    }

    IqamasRead(page, labels)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton(stringResource(R.string.timetable_remove_month), Modifier.weight(1f)) { confirmRemove = true }
        if (page.verified) {
            Text(
                stringResource(R.string.timetable_month_verified),
                modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                color = SeliColors.OkText,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        } else {
            PrimaryButton(stringResource(R.string.timetable_verify), Modifier.weight(1f)) { vm.markVerified() }
        }
    }

    editing?.let { (d, k) ->
        var choose by rememberSaveable(d, k) { mutableStateOf(false) }
        val time = page.days[d]?.get(k)
        if (!choose && time != null) {
            AlertDialog(
                onDismissRequest = { editingCode = null },
                title = { Text(stringResource(R.string.timetable_prayer_day, labels.prayer(k), d)) },
                text = { Text(labels.clock(time), fontSize = 22.sp, fontWeight = FontWeight.Bold) },
                confirmButton = { TextButton(onClick = { choose = true }) { Text(stringResource(R.string.timetable_correct)) } },
                dismissButton = {
                    Row {
                        TextButton(onClick = { vm.clear(d, k); editingCode = null }) { Text(stringResource(R.string.timetable_clear)) }
                        if ((d to k) in page.doubtful) {
                            TextButton(onClick = { vm.set(d, k, time); editingCode = null }) { Text(stringResource(R.string.timetable_keep)) }
                        }
                    }
                },
                containerColor = SeliColors.NightHigh,
            )
        } else {
            TimeDialog(
                title = stringResource(R.string.timetable_prayer_day, labels.prayer(k), d),
                initial = time ?: LocalTime.NOON,
                is24Hour = labels.is24Hour(),
                onPick = { vm.set(d, k, it) },
                onDismiss = { editingCode = null },
            )
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            text = { Text(stringResource(R.string.timetable_remove_month_confirm, labels.monthYear(page.month))) },
            confirmButton = { TextButton(onClick = { confirmRemove = false; vm.removeCurrent() }) { Text(stringResource(R.string.timetable_remove_month)) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = SeliColors.NightHigh,
        )
    }
    if (pickMonth) {
        val now = YearMonth.now()
        val months = (-2L..13L).map { now.plusMonths(it) }
        ChoiceDialog(
            title = stringResource(R.string.timetable_change_month),
            options = months.map { it to labels.monthYear(it) },
            selected = page.month,
            onPick = { vm.changeMonth(vm.current, it, settings) },
            onDismiss = { pickMonth = false },
        )
    }
}

/** Case du tableau : part égale de la ligne, ou largeur fixe en grands caractères. */
private fun Modifier.cell(row: RowScope, big: Boolean, width: androidx.compose.ui.unit.Dp): Modifier =
    if (big) this.width(width) else with(row) { this@cell.weight(1f) }

@Composable
private fun shortName(kind: PrayerKind): String = stringResource(
    when (kind) {
        PrayerKind.FAJR -> R.string.prayer_fajr
        PrayerKind.SUNRISE -> R.string.col_sunrise
        PrayerKind.DHUHR -> R.string.prayer_dhuhr
        PrayerKind.ASR -> R.string.prayer_asr
        PrayerKind.MAGHRIB -> R.string.col_maghrib
        PrayerKind.ISHA -> R.string.prayer_isha
    },
)
