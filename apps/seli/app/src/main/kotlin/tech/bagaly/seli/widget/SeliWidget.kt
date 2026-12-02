package tech.bagaly.seli.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.remote.creation.compose.text.RemoteTextAlign
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.ActiveWearWidgetHandle
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import kotlinx.coroutines.flow.first
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.DaySnapshot
import tech.bagaly.seli.core.day.Moment
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.SpecialDay
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.TimeParts
import tech.bagaly.seli.ui.theme.SeliColors
import tech.bagaly.seli.withAppLocale
import java.time.DayOfWeek
import java.time.Instant

/**
 * Service du widget Wear OS 7 (cahier 9 et 18.6). Relié à la tuile par `group` dans `seli_widget_info.xml` :
 * sur une montre Wear OS 7 qui affiche les widgets, il prend la place de la tuile ; ailleurs (Wear OS 4 à 6),
 * il est ignoré et la tuile reste.
 */
@AssociateWithGlanceWearWidget(SeliWidget::class)
class SeliWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = SeliWidget()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base.withAppLocale())
    }
}

/**
 * Widget Seli (cahier 2) — petit : la prochaine prière (en Ramadan, l'iftar ou l'imsak) ; grand : la journée
 * (en Ramadan, « Ramadan · jour N », imsak et iftar). Toucher → l'appli.
 *
 * Contenu fixe à l'instant du rendu : pas de timeline pour les widgets ; [WidgetUpdater] demande un nouveau
 * rendu à chaque changement de créneau (prière, imsak, minuit).
 */
class SeliWidget : GlanceWearWidget() {

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val ctx = context.withAppLocale()
        val settings = ctx.seli.settings.settings.first()
        val content = content(ctx, settings, Instant.now(), params.containerType == ContainerInfo.CONTAINER_TYPE_SMALL)
        return WearWidgetDocument(background = WearWidgetBrush.color(SeliColors.NightHigh.rc)) {
            Render(content)
        }
    }

    override suspend fun onAdded(context: Context, widget: ActiveWearWidgetHandle) {
        WidgetUpdater.scheduleNext(context)
    }

    companion object {
        /** Contenu du widget, sans dépendance au rendu (testé sur toute l'année hégirienne). */
        internal fun content(context: Context, settings: SeliSettings, now: Instant, small: Boolean): WidgetContent {
            val labels = Labels(context)
            if (settings.place == null || !settings.onboardingDone) return WidgetContent.Message(context.getString(R.string.tile_setup))
            val s = SeliDay.snapshot(now, settings) ?: return WidgetContent.Message(context.getString(R.string.today_polar))
            return if (small) next(s, labels) else day(context, s, labels)
        }

        private fun next(s: DaySnapshot, labels: Labels): WidgetContent.Next {
            val m = Surface.of(s).primary
            return WidgetContent.Next(labels.moment(m), labels.timeParts(m, s.place.zoneId))
        }

        private fun day(context: Context, s: DaySnapshot, labels: Labels): WidgetContent.Day {
            val zone = s.place.zoneId
            val badge = s.badge
            val eid = badge is Badge.Today && (badge.day == SpecialDay.EID_FITR || badge.day == SpecialDay.EID_ADHA)
            val ramadan = s.ramadan
            // Après l'Icha, les horaires de demain sous le titre « Demain », comme la tuile et Aujourd'hui (décision du
            // 01/12, Q17).
            val header = when {
                s.showsTomorrow -> context.getString(R.string.badge_tomorrow_title)
                eid -> context.getString(R.string.eid_mubarak)
                ramadan != null && badge != null && badge.isRamadan -> labels.badgeCompact(badge)
                else -> s.hijri?.let(labels::hijriCompact).orEmpty()
            }
            val next = Surface.of(s).primary
            val rows = if (ramadan != null) {
                val imsak = Moment.Imsak(ramadan.imsak, ramadan.imsakMinutes, ramadan.fajrApproximate)
                val iftar = Moment.Iftar(ramadan.iftar)
                listOf(
                    listOf(
                        Cell(labels.moment(imsak), labels.timeParts(imsak, zone), next is Moment.Imsak, past = false),
                        Cell(labels.moment(iftar), labels.timeParts(iftar, zone), next is Moment.Iftar, past = false),
                    ),
                )
            } else {
                val friday = s.listed.date.dayOfWeek == DayOfWeek.FRIDAY
                val nextKind = s.next.takeIf { it.date == s.listed.date }?.kind
                PrayerKind.entries.map { kind ->
                    val time = s.listed[kind]
                    Cell(labels.prayer(kind, friday), labels.timeParts(time, zone), kind == nextKind, time.instant <= s.now)
                }.chunked(3)
            }
            return WidgetContent.Day(header, gold = eid || ramadan != null || s.showsTomorrow, rows = rows, large = ramadan != null)
        }
    }
}

/** Ce que le widget affiche (séparé du rendu Remote Compose pour être testé). */
internal sealed interface WidgetContent {
    data class Message(val text: String) : WidgetContent
    data class Next(val name: String, val time: TimeParts) : WidgetContent
    data class Day(val header: String, val gold: Boolean, val rows: List<List<Cell>>, val large: Boolean) : WidgetContent
}

internal data class Cell(val name: String, val time: TimeParts, val next: Boolean, val past: Boolean) {
    /** La prochaine a un repère « › » en plus de sa couleur, comme sur la tuile (lisible sans les couleurs). */
    val label: String get() = if (next) "› $name" else name
    val color: Color get() = when {
        next -> SeliColors.GoldLight
        past -> SeliColors.DimOnCard
        else -> SeliColors.Sand
    }
}

@Composable
private fun Render(content: WidgetContent) {
    val open = rememberPendingIntentAction { context ->
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
    val root = RemoteModifier.fillMaxSize().clickable(open)
    when (content) {
        is WidgetContent.Message -> RemoteColumn(
            modifier = root,
            verticalArrangement = RemoteArrangement.Center,
            horizontalAlignment = RemoteAlignment.CenterHorizontally,
        ) {
            RemoteText(content.text.rs, color = SeliColors.Sand.rc, fontSize = 13.rsp, textAlign = RemoteTextAlign.Center, maxLines = 3)
        }

        is WidgetContent.Next -> RemoteRow(
            modifier = root,
            horizontalArrangement = RemoteArrangement.SpaceEvenly,
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteText(content.name.rs, color = SeliColors.GoldLight.rc, fontSize = 18.rsp, maxLines = 1)
            RemoteTime(content.time, SeliColors.Sand, 26)
        }

        is WidgetContent.Day -> RemoteColumn(
            modifier = root,
            verticalArrangement = RemoteArrangement.SpaceEvenly,
            horizontalAlignment = RemoteAlignment.CenterHorizontally,
        ) {
            RemoteText(
                content.header.rs,
                color = (if (content.gold) SeliColors.GoldLight else SeliColors.Gray).rc,
                fontSize = 12.rsp,
                maxLines = 1,
            )
            // Format 12 h (« 12:40 PM ») : police plus petite, sinon trois heures ne tiennent pas sur une ligne.
            val twelveHour = content.rows.flatten().any { it.time.suffix != null }
            // 12 h : au moins 12 sp pour les noms et 14 sp pour les heures (revue du 02/12 : 11 et 13 sp, AM/PM à 8 sp).
            val nameSize = when {
                content.large -> 14
                else -> 12
            }
            val timeSize = when {
                content.large -> if (twelveHour) 19 else 22
                twelveHour -> 14
                else -> 16
            }
            for (row in content.rows) {
                RemoteRow(modifier = RemoteModifier.fillMaxWidth()) {
                    for (cell in row) {
                        // Colonnes de même largeur.
                        RemoteColumn(modifier = RemoteModifier.weight(1f.rf), horizontalAlignment = RemoteAlignment.CenterHorizontally) {
                            RemoteText(cell.label.rs, color = cell.color.rc, fontSize = nameSize.rsp, maxLines = 1)
                            RemoteTime(cell.time, cell.color, timeSize)
                        }
                    }
                }
            }
        }
    }
}

/** Une heure : en 12 h, « AM » / « PM » plus petit juste après (décision du 01/12, BC27). */
@Composable
private fun RemoteTime(time: TimeParts, color: Color, size: Int) {
    val suffix = time.suffix
    if (suffix == null) {
        RemoteText(time.main.rs, color = color.rc, fontSize = size.rsp, maxLines = 1)
        return
    }
    RemoteRow(verticalAlignment = RemoteAlignment.Bottom) {
        RemoteText(time.main.rs, color = color.rc, fontSize = size.rsp, maxLines = 1)
        RemoteText(("\u00A0" + suffix).rs, color = color.rc, fontSize = (size * 0.65f).toInt().coerceAtLeast(10).rsp, maxLines = 1)
    }
}
