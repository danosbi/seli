package tech.bagaly.seli.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.phone.PhoneLabels
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchState
import tech.bagaly.seli.phone.ui.theme.SeliColors
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Accueil (maquette « Accueil ») : état de la montre, prochaine prière, horaires du jour, lien vers « Ma mosquée ». */
@Composable
fun HomeScreen(status: LinkStatus, watch: WatchState?, onMosque: () -> Unit, onInstall: () -> Unit) {
    val context = LocalContext.current
    val res = LocalResources.current
    val labels = remember(context) { PhoneLabels(context) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Instant.now()
        }
    }
    val settings = watch?.settings
    val place = settings?.place
    val snapshot = remember(settings, now) { settings?.let { SeliDay.snapshot(now, it) } }
    val today = place?.let { now.atZone(it.zoneId).toLocalDate() } ?: LocalDate.now()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(R.string.app_name),
                modifier = Modifier.weight(1f).semantics { heading() },
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 30.sp,
                color = SeliColors.Gold,
            )
            Text(labels.longDate(today), fontSize = 13.sp, color = SeliColors.Gray)
        }

        WatchCard(status, watch, onInstall)

        if (snapshot != null && place != null) {
            val next = snapshot.next
            val nextName = labels.prayer(next.kind, next.isJumuah)
            val nextTime = labels.time(next.time, place.zoneId)
            val inTime = labels.duration(Duration.between(now, next.instant))
            val where = place.name.orEmpty()
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SeliColors.Green)
                    .clearAndSetSemantics { contentDescription = res.getString(R.string.home_next_spoken, nextName, nextTime, inTime) }
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(stringResource(R.string.home_next), fontSize = 13.sp, color = SeliColors.GreenText)
                // Grands caractères : le nom et l'heure l'un sous l'autre, sinon l'heure était coupée (revue du 12/12).
                if (LocalDensity.current.fontScale > 1.3f) {
                    Text(nextName, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(nextTime, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = SeliColors.GoldLight)
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(nextName, modifier = Modifier.weight(1f), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text(nextTime, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = SeliColors.GoldLight)
                    }
                }
                Text(
                    if (where.isEmpty()) stringResource(R.string.home_in, inTime) else stringResource(R.string.home_in_at, inTime, where),
                    fontSize = 14.sp,
                    color = SeliColors.GreenText,
                )
            }

            val listed = snapshot.listed
            val timetable = settings.timetable?.takeIf { it.covers(listed.date, place) }
            Column {
                Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Text(
                        if (listed.date == today) stringResource(R.string.home_today) else labels.longDate(listed.date),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (timetable != null) {
                        Text(
                            timetable.name?.let { stringResource(R.string.home_from_timetable, it) } ?: stringResource(R.string.timetable_default_name),
                            fontSize = 12.sp,
                            color = SeliColors.Gray,
                            textAlign = TextAlign.End,
                        )
                    }
                }
                val nextState = stringResource(R.string.home_state_next)
                val pastState = stringResource(R.string.home_state_past)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SeliColors.NightHigh)) {
                    PrayerKind.entries.forEachIndexed { i, kind ->
                        if (i > 0) RowDivider()
                        val isNext = next.kind == kind && next.date == listed.date
                        val past = !isNext && listed[kind].instant <= now
                        val friday = kind == PrayerKind.DHUHR && listed.date.dayOfWeek == java.time.DayOfWeek.FRIDAY
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (isNext) SeliColors.NightLine else SeliColors.NightHigh)
                                .heightIn(min = 44.dp)
                                .semantics(mergeDescendants = true) {
                                    // L'état n'était dit que par la couleur (revue du 12/12).
                                    if (isNext) stateDescription = nextState else if (past) stateDescription = pastState
                                }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                        ) {
                            val color = when {
                                isNext -> SeliColors.GoldLight
                                past -> SeliColors.Gray
                                else -> SeliColors.Sand
                            }
                            val weight = if (isNext) FontWeight.SemiBold else FontWeight.Normal
                            Text(labels.prayer(kind, friday), modifier = Modifier.weight(1f), color = color, fontWeight = weight)
                            Text(labels.time(listed[kind], place.zoneId), color = color, fontWeight = weight)
                        }
                    }
                }
                Note(stringResource(R.string.home_same_as_watch), Modifier.padding(start = 4.dp, top = 8.dp))
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, SeliColors.Gold, RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onMosque)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.mosque_title), modifier = Modifier.weight(1f), color = SeliColors.GoldLight, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = SeliColors.GoldLight, modifier = Modifier.size(18.dp))
            }
        } else if (place != null) {
            // Lieu choisi mais pas d'horaires : nuit ou jour polaire.
            Note(stringResource(R.string.today_polar))
        } else if (watch != null) {
            Note(stringResource(R.string.home_no_place))
        }
    }
}

/** « 1.0.3 » d'après le code de version de la montre (base × 10 + 1, base = a × 10 000 + b × 100 + c). */
internal fun versionName(code: Long): String {
    val base = code / 10
    return "${base / 10_000}.${base / 100 % 100}.${base % 100}"
}

/** Carte « Montre » : reliée ou non, version de Seli sur la montre ; installation si elle manque. */
@Composable
internal fun WatchCard(status: LinkStatus, watch: WatchState?, onInstall: () -> Unit) {
    val (title, detail, ok) = when (status) {
        LinkStatus.LOOKING -> Triple(R.string.watch_looking, null, false)
        LinkStatus.CONNECTED -> Triple(R.string.watch_connected, if (watch == null) R.string.watch_waiting else R.string.watch_version, true)
        LinkStatus.NOT_INSTALLED -> Triple(R.string.watch_no_seli, R.string.watch_no_seli_detail, false)
        LinkStatus.NO_WATCH -> Triple(R.string.watch_away, if (watch != null) R.string.watch_away_detail else R.string.watch_none_detail, false)
        LinkStatus.NO_SERVICE -> Triple(R.string.watch_none, R.string.watch_none_detail, false)
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SeliColors.NightHigh).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_watch), contentDescription = null, tint = SeliColors.Gold, modifier = Modifier.size(34.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                detail?.let {
                    // Version de Seli sur la montre (code de version : base × 10 + 1, docs/publication.md).
                    val text = if (it == R.string.watch_version) stringResource(it, versionName(watch?.version ?: 0)) else stringResource(it)
                    // Point vert devant « réglages à jour » : la pastille « Synchronisé » à droite le répétait et
                    // coupait la ligne en deux sur un texte agrandi (revue de design du 13/12).
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ok && watch != null) Box(Modifier.size(8.dp).clip(CircleShape).background(SeliColors.Ok))
                        Text(text, fontSize = 13.sp, color = SeliColors.Gray)
                    }
                }
            }
        }
        if (status == LinkStatus.NOT_INSTALLED) SecondaryButton(stringResource(R.string.watch_install), onClick = onInstall)
    }
}
