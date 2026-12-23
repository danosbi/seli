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
import androidx.wear.protolayout.layout.box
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
import androidx.wear.protolayout.modifiers.contentDescription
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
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
import android.view.View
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
        // Horaires à l'heure de la ville, dans un autre fuseau que la montre (voyage) : la tuile le dit (Q10 du 02/12),
        // comme l'appli (décision du 05/12 : même règle partout, ville choisie ou position).
        val cityTime = settings.place?.let { tech.bagaly.seli.ui.today.cityTimeDiffers(it.zoneId, java.time.ZoneId.systemDefault(), now) } == true
        // Calcul de 36 h d'horaires hors du fil principal (revue du 01/12).
        val segments = if (settings.place != null && settings.onboardingDone) {
            withContext(Dispatchers.Default) { SeliTimeline.segments(now, settings) }
        } else {
            emptyList()
        }
        val entries = if (segments.isEmpty()) {
            listOf(TimelineBuilders.TimelineEntry.Builder().setLayout(layout(message(settings.place == null || !settings.onboardingDone))).build())
        } else {
            segments.map { seg ->
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(layout(day(seg.snapshot, labels, cityTime)))
                    .setValidity(
                        TimelineBuilders.TimeInterval.Builder()
                            .setStartMillis(seg.start.toEpochMilli())
                            .setEndMillis(seg.end.toEpochMilli())
                            .build(),
                    )
                    .build()
            } + listOfNotNull(
                // Jour sans horaires plus loin (près du pôle) : le message plutôt qu'un créneau dépassé (BC3).
                SeliTimeline.coverageEnd(segments, now)?.let { from ->
                    TimelineBuilders.TimelineEntry.Builder()
                        .setLayout(layout(message(setup = false)))
                        .setValidity(TimelineBuilders.TimeInterval.Builder().setStartMillis(from.toEpochMilli()).build())
                        .build()
                },
            )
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
                maxLines = 6,
            )
        },
        onClick = openApp(),
    )

    /** Mise en page d'un créneau (interne pour le test de l'année hégirienne). */
    internal fun MaterialScope.day(s: DaySnapshot, labels: Labels, cityTime: Boolean = false): LayoutElement {
        val zone = s.place.zoneId
        val surface = Surface.of(s)
        val badge = s.badge
        val eid = badge is Badge.Today && (badge.day == SpecialDay.EID_FITR || badge.day == SpecialDay.EID_ADHA)
        val header = when {
            eid -> getString(R.string.eid_mubarak)
            s.ramadan != null && badge != null && badge.isRamadan -> labels.badgeCompact(badge)
            else -> s.hijri?.let(labels::hijriCompact).orEmpty()
        }
        val headerColor = if (eid || s.ramadan != null) SeliColors.GoldLight.toLayout() else SeliColors.Gray.toLayout()

        val next = surface.primary

        val content = mutableListOf<LayoutElement>()
        val ramadan = s.ramadan
        val city = s.place.name ?: getString(R.string.app_name)
        // « Fajr dans 7 h 39 », compte à rebours calculé par le système.
        // Texte agrandi (1,3 essayé le 01/12) : sans la ligne d'en-tête, la 3e rangée était coupée en bas ; la date
        // hégirienne et la pastille restent dans l'appli et sur le cadran.
        // Hauteur utile ramenée à la taille du texte : petit écran (192 dp, essai du 03/12 : 3e rangée coupée) ou
        // texte agrandi (1,3 sur 227 dp, BC30) → quatre lignes.
        val smallRoom = deviceConfiguration.screenHeightDp / deviceConfiguration.fontScale < MIN_GRID_HEIGHT_DP
        // Arabe et ourdou : lignes plus hautes, la 3e rangée était coupée (227 dp, Wear OS 4 et 6, essais du 23/12). Mêmes
        // quatre lignes, sans l'en-tête.
        val tallLines = isRtl
        // En voyage, la note « Horaires de Paris (UTC+1) » va en bas, sur deux lignes au plus (décision du 03/12). Essais
        // du 03/12 : sous la grille, elle sortait de l'écran (227 dp) ; sur le petit écran, sa 2e ligne était coupée.
        // La liste passe donc en lignes (quatre, trois sur petit écran) ; hors Ramadan, la date hégirienne laisse sa
        // place ; en Ramadan, l'en-tête « J16 · demain : Badr » reste prioritaire.
        val largeText = smallRoom || cityTime || tallLines
        val listLines = if (smallRoom && cityTime) LARGE_TEXT_LINES - 1 else LARGE_TEXT_LINES
        val showHeader = !smallRoom && !tallLines && !(cityTime && ramadan == null)
        if (showHeader) content += text(header.layoutString, typography = Typography.LABEL_SMALL, color = headerColor, maxLines = 1)
        // Petit écran : « İkindi 1 sa 10 dk sonra » était coupé des deux côtés (192 dp, turc, essai du 23/12).
        val countdownSize = if (smallRoom) Typography.LABEL_SMALL else Typography.LABEL_MEDIUM
        content += text(countdown(labels.moment(next), next.instant, labels), typography = countdownSize, color = SeliColors.GoldLight.toLayout(), maxLines = 1)
        if (!largeText) content += spacer(height = dp(3f))
        // Après l'Icha, les horaires de demain, titrés « Demain » à la place de la ville (décision du 01/12, Q3).
        val friday = s.listed.date.dayOfWeek == java.time.DayOfWeek.FRIDAY
        // En Ramadan, un seul repère « › » : celui d'Imsak ou d'Iftar s'il est le prochain moment (revue du 02/12).
        val ramadanMarked = s.ramadan != null && (next is Moment.Imsak || next is Moment.Iftar)
        val nextKind = s.next.takeIf { it.date == s.listed.date && !ramadanMarked }?.kind
        val cells: List<CellData>
        if (ramadan != null) {
            // Ramadan (cahier 2 : « Imsak, Iftar, Jour N, puis les 5 prières ») : Imsak | Iftar, puis Fajr | Dhohr
            // et Asr | Icha — le Maghrib est l'iftar, le Chourouq n'est pas une prière (revue experte du 30/11).
            val imsak = Moment.Imsak(ramadan.imsak, ramadan.imsakMinutes, ramadan.fajrApproximate)
            val iftar = Moment.Iftar(ramadan.iftar)
            val imsakNext = next is Moment.Imsak
            val iftarNext = next is Moment.Iftar
            cells = listOf(
                ramadanCell(labels.moment(imsak), labels.timeParts(imsak, zone), imsakNext, past = ramadan.imsak <= s.now),
                ramadanCell(labels.moment(iftar), labels.timeParts(iftar, zone), iftarNext, past = ramadan.iftar <= s.now),
            ) + listOf(PrayerKind.FAJR, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.ISHA).map { prayerCell(s, it, friday, labels, nextKind) }
            // Rangées : Imsak | Iftar, Fajr | Dhohr, Asr | Icha.
            if (!largeText) cells.chunked(2).forEach { (l, r) -> content += pairRow(cell(l), cell(r)) }
        } else {
            cells = PrayerKind.entries.map { prayerCell(s, it, friday, labels, nextKind) }
            // Colonnes : Fajr, Chourouq, Dhohr | Asr, Maghrib, Icha.
            // Bâties en colonnes et non en rangées : TalkBack lit dans l'ordre de la journée (BC103).
            if (!largeText) content += pairRow(stack(cells.take(3)), stack(cells.drop(3)), bottom = 0f)
        }
        // Texte agrandi (1,3 essayé le 01/12 : la 3e rangée, puis la 5e ligne, étaient coupées) : quatre lignes, le nom
        // à gauche, l'heure à droite ; le prochain moment et les suivants (en Ramadan : Imsak, Iftar et les deux
        // prochaines prières). La journée complète reste dans l'appli.
        if (largeText) largeLines(cells, ramadan != null, listLines).forEach { content += line(it) }
        // « Horaires de Paris (UTC+1) » quand la ville n'a pas l'heure de la montre (décisions du 02/12, Q10, et du 05/12), sur la dernière
        // ligne : le titre « Demain » et l'en-tête « J16 · demain : Badr » restent prioritaires (décision du 03/12).
        if (cityTime) {
            val travel = getString(R.string.tile_city_time, labels.ofCity(city), tech.bagaly.seli.ui.today.utcOffset(zone))
            // Deux lignes : coupée en « Horaires de Paris (UTC… » sur le petit écran (192 dp, essai du 03/12).
            content += text(travel.layoutString, typography = Typography.LABEL_SMALL, color = SeliColors.GoldLight.toLayout(), maxLines = 2)
        }

        return primaryLayout(
            titleSlot = {
                if (s.showsTomorrow) {
                    text(getString(R.string.badge_tomorrow_title).layoutString, maxLines = 1, color = SeliColors.GoldLight.toLayout())
                } else {
                    text(city.layoutString, maxLines = 1)
                }
            },
            mainSlot = { column(*content.toTypedArray(), width = expand(), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER) },
            onClick = openApp(),
        )
    }

    /** Les quatre lignes du texte agrandi, dans l'ordre de [cells] (interne pour le test). */
    internal fun <T> largeLines(cells: List<T>, ramadan: Boolean, lines: Int = LARGE_TEXT_LINES, upcoming: (T) -> Boolean): List<T> {
        val fixed = if (ramadan) cells.take(2) else emptyList()
        val rest = cells.drop(fixed.size)
        val room = lines - fixed.size
        val first = rest.indexOfFirst(upcoming).let { if (it < 0) rest.size else it }
        val start = first.coerceAtMost((rest.size - room).coerceAtLeast(0))
        return fixed + rest.drop(start).take(room)
    }

    private fun largeLines(cells: List<CellData>, ramadan: Boolean, lines: Int): List<CellData> =
        largeLines(cells, ramadan, lines) { it.isNext || it.color != SeliColors.Dim }

    /** Une case de la tuile : nom, heure, couleur, repère de la prochaine, lecture TalkBack. */
    private data class CellData(
        val name: String,
        val time: tech.bagaly.seli.ui.TimeParts,
        val color: androidx.compose.ui.graphics.Color,
        val isNext: Boolean,
        val description: String? = null,
    ) {
        val label: String get() = if (isNext) "› $name" else name
    }

    /**
     * Case Imsak ou Iftar, avec sa lecture TalkBack (revue du 02/12 : elles n'en avaient pas). Passée, elle est atténuée
     * comme les prières (recette finale du 11/12 : l'Imsak du matin restait clair à midi, à côté d'un Fajr atténué).
     */
    private fun ramadanCell(name: String, time: tech.bagaly.seli.ui.TimeParts, isNext: Boolean, past: Boolean) =
        CellData(name, time, ramadanColor(isNext, past), isNext, spoken(name, time.toString(), isNext))

    private fun prayerCell(s: DaySnapshot, kind: PrayerKind, friday: Boolean, labels: Labels, nextKind: PrayerKind?): CellData {
        val time = s.listed[kind]
        val isNext = kind == nextKind
        val color = when {
            isNext -> SeliColors.GoldLight
            time.instant <= s.now -> SeliColors.Dim
            else -> SeliColors.Sand
        }
        val name = labels.prayer(kind, friday)
        val shown = labels.timeParts(time, s.place.zoneId)
        return CellData(name, shown, color, isNext, spoken(name, shown.toString(), isNext))
    }

    /**
     * Une case : le nom au-dessus, l'heure dessous (tient avec « Chourouq » et le format 12 h). La prochaine
     * prière a un repère « › » en plus de sa couleur (lisible aussi sans distinguer les couleurs).
     */
    private fun MaterialScope.cell(c: CellData): LayoutElement = column(
        text(c.label.layoutString, typography = Typography.BODY_SMALL, color = c.color.toLayout(), maxLines = 1),
        timeText(c.time, c.color),
        horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER,
        modifier = c.description?.let { LayoutModifier.contentDescription(it) } ?: LayoutModifier,
    )

    /**
     * Texte agrandi : la case sur une ligne, le nom à gauche, l'heure à droite ; l'inverse en arabe et en ourdou.
     */
    private fun MaterialScope.line(c: CellData): LayoutElement {
        val name = text(c.label.layoutString, typography = Typography.BODY_SMALL, color = c.color.toLayout(), maxLines = 1)
        val time = timeText(c.time, c.color)
        val modifier = c.description?.let { LayoutModifier.contentDescription(it) } ?: LayoutModifier
        if (isRtl) return sides(right = name, left = time, modifier = modifier)
        return row(
            column(name, width = weight(1f), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_START),
            column(time, width = weight(1f), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_END),
            width = expand(),
            modifier = modifier,
        )
    }

    /** L'appli est en arabe ou en ourdou (la montre, elle, peut être dans une autre langue). */
    private val isRtl: Boolean get() = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    /**
     * Deux éléments contre les bords, côtés fixés. Une rangée ne suffit pas de droite à gauche : Wear OS 6 l'inverse
     * quand la montre est en arabe, Wear OS 4 jamais, et aucun des deux si seule l'appli est en arabe (23/12).
     * [right] d'abord : TalkBack lit dans cet ordre.
     */
    private fun MaterialScope.sides(right: LayoutElement, left: LayoutElement, modifier: LayoutModifier = LayoutModifier): LayoutElement = box(
        box(right, width = expand(), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_RIGHT),
        box(left, width = expand(), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_LEFT),
        width = expand(),
        modifier = modifier,
    )

    /**
     * L'heure d'une case : en 12 h, « AM » / « PM » plus petit juste après (décision du 01/12, BC27), pour que
     * « 12:53 PM » tienne dans sa moitié de tuile.
     */
    private fun MaterialScope.timeText(time: tech.bagaly.seli.ui.TimeParts, color: androidx.compose.ui.graphics.Color): LayoutElement {
        val main = text(time.main.layoutString, typography = Typography.LABEL_MEDIUM, color = color.toLayout(), maxLines = 1)
        val suffix = time.suffix ?: return main
        return LayoutElementBuilders.Row.Builder()
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM)
            .addContent(main)
            .addContent(androidx.wear.protolayout.LayoutElementBuilders.Spacer.Builder().setWidth(dp(2f)).build())
            .addContent(text(suffix.layoutString, typography = Typography.LABEL_SMALL, color = color.toLayout(), maxLines = 1))
            .build()
    }

    /** TalkBack : « Asr, environ 16:37, prochaine prière » au lieu de « › Asr ≈ 16:37 » (revue du 01/12, BC18). */
    private fun spoken(name: String, time: String, isNext: Boolean): String {
        val labels = Labels(this)
        return listOfNotNull(name, labels.spoken(time), if (isNext) getString(R.string.next_prayer_a11y) else null).joinToString(getString(R.string.list_separator))
    }

    /** Trois cases l'une sous l'autre, espacées comme les rangées de [pairRow]. */
    private fun MaterialScope.stack(cells: List<CellData>): LayoutElement = column(
        *cells.flatMap { listOf(cell(it), spacer(height = dp(1f))) }.toTypedArray(),
        horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER,
    )

    /** Deux moitiés : [first] à gauche, ou à droite en arabe et en ourdou. */
    private fun MaterialScope.pairRow(first: LayoutElement, second: LayoutElement, bottom: Float = 1f): LayoutElement {
        val modifier = LayoutModifier.padding(bottom = bottom)
        if (isRtl) {
            val half = dp(deviceConfiguration.screenWidthDp * HALF_WIDTH)
            return sides(
                right = column(first, width = half, horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER),
                left = column(second, width = half, horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER),
                modifier = modifier,
            )
        }
        return row(
            column(first, width = weight(1f), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER),
            column(second, width = weight(1f), horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER),
            width = expand(),
            modifier = modifier,
        )
    }

    /**
     * « Asr dans 1 h 20 » / « Asr dans 12 min », calculé par le système à chaque affichage (cahier 18.2),
     * avec les mêmes formules que l'appli (`in_time`, `duration_hours_minutes`, `duration_minutes`).
     *
     * À l'heure exacte : « Asr maintenant ». La montre met quelques secondes à passer au créneau suivant ; la tuile
     * affichait « Asr dans 0 min » en attendant (BC96, décision du 10/12).
     */
    private fun countdown(name: String, target: Instant, labels: Labels): LayoutString {
        val sentence = getString(R.string.cmp_moment_in, name) // « Fajr dans ^1 »
        val reached = getString(R.string.cmp_moment_now, name) // « Fajr maintenant »
        val left = Duration.between(Instant.now(), target)
        val static = if (left.isPositive) sentence.replace("^1", labels.duration(left)) else reached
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
        val dynamic = DynamicString.onCondition(totalMinutes.gt(0))
            .use(DynamicString.constant(before).concat(duration).concat(DynamicString.constant(after)))
            .elseUse(DynamicString.constant(reached))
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
        /**
         * Hauteur d'écran (dp, divisée par la taille du texte) sous laquelle la grille de six horaires ne tient plus :
         * 227 dp à 1,0 (227) tient ; 227 dp à 1,15 (197) et 192 dp à 1,0 (192) non.
         */
        const val MIN_GRID_HEIGHT_DP = 210f

        /** Une moitié de tuile, en part de la largeur de l'écran (mesuré sur 227 dp : 0,4). */
        const val HALF_WIDTH = 0.39f

        /** Lignes de la tuile en texte agrandi. */
        const val LARGE_TEXT_LINES = 4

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


/** Couleur d'une case Imsak ou Iftar de la tuile : la prochaine en or, passée atténuée, à venir en sable. */
internal fun ramadanColor(isNext: Boolean, past: Boolean): androidx.compose.ui.graphics.Color = when {
    isNext -> SeliColors.GoldLight
    past -> SeliColors.Dim
    else -> SeliColors.Sand
}
