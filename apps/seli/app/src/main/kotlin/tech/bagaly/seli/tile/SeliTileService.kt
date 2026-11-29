package tech.bagaly.seli.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.weight
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicDuration
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInt32
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicString
import androidx.wear.protolayout.layout.column
import androidx.wear.protolayout.layout.row
import androidx.wear.protolayout.layout.spacer
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.padding
import androidx.wear.protolayout.types.LayoutColor
import androidx.wear.protolayout.types.LayoutString
import androidx.wear.protolayout.types.argb
import androidx.compose.ui.graphics.toArgb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.protolayout.TypeBuilders.StringLayoutConstraint
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.tile
import kotlinx.coroutines.flow.first
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.DaySnapshot
import tech.bagaly.seli.core.day.Moment
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.SpecialDay
import tech.bagaly.seli.seli
import tech.bagaly.seli.withAppLocale
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.theme.SeliColors
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.hours

/**
 * Tuile Seli (cahier 8 et 18.2) : ville et date hégirienne, prochaine prière avec compte à rebours
 * (expression dynamique), les six horaires du jour ; en Ramadan, Imsak / Iftar et « Jour N » en tête.
 *
 * Une entrée de timeline par créneau (prière, imsak, minuit) : la tuile change seule à chaque prière.
 * Toucher → l'appli, écran Aujourd'hui.
 */
class SeliTileService : Material3TileService(allowDynamicTheme = false, defaultColorScheme = seliColors) {

    /** Langue choisie dans l'appli, même quand le système démarre l'appli pour la tuile. */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base.withAppLocale())
    }

    override suspend fun MaterialScope.tileResponse(requestParams: TileRequest): Tile {
        val settings = seli.settings.settings.first()
        val labels = Labels(this@SeliTileService)
        val now = Instant.now()
        val segments = if (settings.place != null && settings.onboardingDone) SeliTimeline.segments(now, settings) else emptyList()
        val entries = if (segments.isEmpty()) {
            listOf(TimelineBuilders.TimelineEntry.Builder().setLayout(layout(message(settings.place == null))).build())
        } else {
            segments.map { seg ->
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(layout(day(seg.snapshot, labels)))
                    .setValidity(
                        TimelineBuilders.TimeInterval.Builder()
                            .setStartMillis(seg.start.toEpochMilli())
                            .setEndMillis(seg.end.toEpochMilli())
                            .build(),
                    )
                    .build()
            }
        }
        val timeline = TimelineBuilders.Timeline.Builder().apply { entries.forEach { addTimelineEntry(it) } }.build()
        // Indication seulement : l'appli demande elle-même la mise à jour (SurfaceUpdater).
        return tile(timeline = timeline, freshness = 12.hours)
    }

    private fun layout(root: LayoutElement) = LayoutElementBuilders.Layout.Builder().setRoot(root).build()

    private fun MaterialScope.openApp() = clickable(
        action = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .build(),
            )
            .build(),
        id = "open",
    )

    /** Avant l'onboarding, ou au cercle polaire. */
    private fun MaterialScope.message(setup: Boolean): LayoutElement = primaryLayout(
        titleSlot = { text(getString(R.string.app_name).layoutString) },
        mainSlot = {
            text(
                getString(if (setup) R.string.tile_setup else R.string.today_polar).layoutString,
                typography = Typography.BODY_MEDIUM,
                maxLines = 4,
            )
        },
        onClick = openApp(),
    )

    private fun MaterialScope.day(s: DaySnapshot, labels: Labels): LayoutElement {
        val zone = s.place.zoneId
        val surface = Surface.of(s)
        val badge = s.badge
        val eid = badge is Badge.Today && (badge.day == SpecialDay.EID_FITR || badge.day == SpecialDay.EID_ADHA)
        val header = when {
            eid -> getString(R.string.eid_mubarak)
            s.ramadan != null && badge is Badge.Ramadan -> labels.badge(badge)
            else -> s.hijri?.let(labels::hijriCompact).orEmpty()
        }
        val headerColor = if (eid || s.ramadan != null) SeliColors.GoldLight.toLayout() else SeliColors.Gray.toLayout()

        val next = surface.primary

        val content = mutableListOf<LayoutElement>()
        val ramadan = s.ramadan
        val compact = ramadan != null
        val city = s.place.name ?: getString(R.string.app_name)
        // En Ramadan, la ville passe en petite ligne pour laisser la place au bloc Imsak / Iftar.
        if (compact) content += text(city.layoutString, typography = Typography.BODY_EXTRA_SMALL, color = SeliColors.Gray.toLayout(), maxLines = 1)
        content += text(header.layoutString, typography = Typography.LABEL_SMALL, color = headerColor, maxLines = 1)
        // « Fajr dans 7 h 39 », compte à rebours calculé par le système.
        content += text(countdown(labels.moment(next), next.instant, labels), typography = Typography.LABEL_MEDIUM, color = SeliColors.GoldLight.toLayout(), maxLines = 1)
        if (!compact) content += spacer(height = dp(4f))
        if (ramadan != null) {
            val imsak = Moment.Imsak(ramadan.imsak, ramadan.imsakMinutes, ramadan.fajrApproximate)
            val iftar = Moment.Iftar(ramadan.iftar)
            content += pairRow(
                cell(labels.moment(imsak), labels.time(imsak, zone), if (!ramadan.iftarIsNext) SeliColors.GoldLight else SeliColors.Gold, compact),
                cell(labels.moment(iftar), labels.time(iftar, zone), if (ramadan.iftarIsNext) SeliColors.GoldLight else SeliColors.Gold, compact),
                compact,
            )
        }
        val friday = s.date.dayOfWeek == java.time.DayOfWeek.FRIDAY
        val kinds = PrayerKind.entries
        val nextKind = s.next.takeIf { it.date == s.date }?.kind
        for (i in 0 until 3) {
            content += pairRow(
                prayerCell(s, kinds[i], friday, labels, nextKind, compact),
                prayerCell(s, kinds[i + 3], friday, labels, nextKind, compact),
                compact,
            )
        }

        return primaryLayout(
            titleSlot = if (compact) null else ({ text(city.layoutString, maxLines = 1) }),
            mainSlot = { column(*content.toTypedArray(), width = expand(), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER) },
            onClick = openApp(),
        )
    }

    private fun MaterialScope.prayerCell(
        s: DaySnapshot, kind: PrayerKind, friday: Boolean, labels: Labels, nextKind: PrayerKind?, compact: Boolean,
    ): LayoutElement {
        val time = s.today[kind]
        val color = when {
            kind == nextKind -> SeliColors.GoldLight
            time.instant <= s.now -> SeliColors.Dim
            else -> SeliColors.Sand
        }
        return cell(labels.prayer(kind, friday), labels.time(time, s.place.zoneId), color, compact)
    }

    /** Une case : le nom au-dessus, l'heure dessous (tient même avec « Chourouq » et le format 12 h). */
    private fun MaterialScope.cell(name: String, time: String, color: androidx.compose.ui.graphics.Color, compact: Boolean): LayoutElement = column(
        text(name.layoutString, typography = Typography.BODY_EXTRA_SMALL, color = color.toLayout(), maxLines = 1),
        text(time.layoutString, typography = if (compact) Typography.LABEL_SMALL else Typography.LABEL_MEDIUM, color = color.toLayout(), maxLines = 1),
        horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER,
    )

    private fun MaterialScope.pairRow(left: LayoutElement, right: LayoutElement, compact: Boolean = false): LayoutElement = row(
        column(left, width = weight(1f), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER),
        column(right, width = weight(1f), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER),
        width = expand(),
        modifier = LayoutModifier.padding(bottom = if (compact) 0f else 2f),
    )

    /**
     * « Asr dans 1 h 20 » / « Asr dans 12 min », calculé par le système à chaque affichage (cahier 18.2),
     * avec les mêmes formules que l'appli (`in_time`, `duration_hours_minutes`, `duration_minutes`).
     */
    private fun countdown(name: String, target: Instant, labels: Labels): LayoutString {
        val sentence = getString(R.string.cmp_moment_in, name) // « Fajr dans ^1 »
        val static = sentence.replace("^1", labels.duration(Duration.between(Instant.now(), target)))
        val remaining: DynamicDuration = DynamicInstant.platformTimeWithSecondsPrecision()
            .durationUntil(DynamicInstant.withSecondsPrecision(target))
        // Arrondi à la minute supérieure, comme les complications : « 1 min » jusqu'à l'heure.
        val totalMinutes: DynamicInt32 = remaining.toIntSeconds().plus(59).div(60)
        val hours = totalMinutes.div(60)
        val minutes = totalMinutes.rem(60)
        val hm = template(getString(R.string.duration_hours_minutes), hours.format(), minutes.format(DynamicInt32.IntFormatter.Builder().setMinIntegerDigits(2).build()))
        val m = template(getString(R.string.duration_minutes), totalMinutes.format())
        val duration = DynamicString.onCondition(hours.gt(0)).use(hm).elseUse(m)
        val (before, after) = sentence.split("^1", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val dynamic = DynamicString.constant(before).concat(duration).concat(DynamicString.constant(after))
        return LayoutString(static, dynamic, StringLayoutConstraint.Builder(sentence.replace("^1", "00 h 00 min")).build())
    }

    /** Remplace %d, %1$d, %2$02d… d'une formule par des chaînes dynamiques, dans l'ordre. */
    private fun template(format: String, vararg values: DynamicString): DynamicString {
        val parts = Regex("%(\\d\\$)?0?\\d?d").split(format)
        var out = DynamicString.constant(parts[0])
        values.forEachIndexed { i, v ->
            out = out.concat(v)
            parts.getOrNull(i + 1)?.let { out = out.concat(DynamicString.constant(it)) }
        }
        return out
    }

    private companion object {
        val seliColors = ColorScheme(
            primary = SeliColors.Gold.toLayout(),
            onPrimary = SeliColors.Night.toLayout(),
            primaryContainer = SeliColors.Green.toLayout(),
            onPrimaryContainer = SeliColors.Sand.toLayout(),
            surfaceContainer = SeliColors.NightHigh.toLayout(),
            onSurface = SeliColors.Sand.toLayout(),
            onSurfaceVariant = SeliColors.Gray.toLayout(),
            background = 0xFF000000.toInt().argb,
            onBackground = SeliColors.Sand.toLayout(),
        )
    }
}

private fun androidx.compose.ui.graphics.Color.toLayout(): LayoutColor = toArgb().argb

