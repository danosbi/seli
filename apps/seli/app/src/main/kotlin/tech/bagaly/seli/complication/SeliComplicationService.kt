package tech.bagaly.seli.complication

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.DynamicComplicationText
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicFloat
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInt32
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicString
import androidx.wear.watchface.complications.data.CountDownTimeReference
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import android.graphics.drawable.Icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.R
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.day.Segment
import tech.bagaly.seli.core.day.Moment
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.seli
import tech.bagaly.seli.surfaces.FaceLink
import tech.bagaly.seli.withAppLocale
import tech.bagaly.seli.ui.Labels
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Base des fournisseurs de complication (cahier 7 et 18.2).
 *
 * Chaque requête renvoie une **timeline** de 36 h : le système passe d'un créneau à l'autre (prière,
 * imsak, minuit) sans réveiller l'appli. Les comptes à rebours sont des `TimeDifferenceComplicationText`
 * et l'anneau une valeur dynamique : le système les actualise seul. Recalcul : voir [tech.bagaly.seli.surfaces.SurfaceUpdater].
 */
abstract class SeliComplicationService : SuspendingTimelineComplicationDataSourceService() {

    protected val labels by lazy { Labels(this) }

    override fun onComplicationActivated(complicationInstanceId: Int, type: ComplicationType) {
        FaceLink.activated(this, complicationInstanceId)
        // Wear OS 6 (essai du 06/12 sur emulator-5566) : un emplacement où l'on vient de choisir Seli dans l'éditeur
        // reste « sans donnée » (le système ne demande pas la première donnée, UPDATE_PERIOD_SECONDS valant 0) jusqu'à
        // la prochaine mise à jour poussée par l'appli. Seli la demande donc lui-même pour cet emplacement.
        ComplicationDataSourceUpdateRequester.create(this, ComponentName(this, javaClass))
            .requestUpdate(complicationInstanceId)
    }

    override fun onComplicationDeactivated(complicationInstanceId: Int) {
        FaceLink.deactivated(this, complicationInstanceId)
    }

    /** Langue choisie dans l'appli, même quand le système démarre l'appli pour la complication. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base.withAppLocale())
    }

    /** Contenu d'un créneau ; null → pas de donnée (rien n'est dessiné, ex. jour ordinaire sans pastille). */
    protected open fun data(type: ComplicationType, segment: Segment): ComplicationData? = null

    /** Comme [data], pour un contenu qui dépend aussi des réglages (iqama). C'est elle qu'appelle la timeline. */
    protected open fun data(type: ComplicationType, segment: Segment, settings: SeliSettings): ComplicationData? = data(type, segment)

    /** Instants, dans [segment], où le contenu de ce fournisseur change alors qu'aucune prière ne commence. */
    protected open fun extraChanges(segment: Segment, settings: SeliSettings): List<Instant> = emptyList()

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        // Une demande prouve que l'emplacement utilise Seli (y compris s'il a été activé avant cette version).
        if (request.complicationInstanceId >= 0) FaceLink.activated(this, request.complicationInstanceId)
        val settings = seli.settings.settings.first()
        // Calcul de 36 h d'horaires : hors du fil principal (les services « suspending » y tournent), revue du 01/12.
        return withContext(Dispatchers.Default) { timeline(request.complicationType, Instant.now(), settings) }
    }

    /** La timeline de 36 h à partir de [now] (séparée de la requête pour le test de l'année hégirienne). */
    internal fun timeline(type: ComplicationType, now: Instant, settings: SeliSettings): ComplicationDataTimeline {
        if (settings.place == null || !settings.onboardingDone) {
            return ComplicationDataTimeline(setup(type), emptyList())
        }
        val segments = SeliTimeline.segments(now, settings)
        if (segments.isEmpty()) return ComplicationDataTimeline(NoDataComplicationData(), emptyList())
        // Coupure une heure avant chaque moment : le compte à rebours change de style à 1 h (voir [countdown]).
        val pieces = segments.flatMap { seg ->
            val countdownStyle = Surface.of(seg.snapshot).primary.instant.minus(COUNTDOWN_DUAL_LIMIT)
            seg.cutAt(extraChanges(seg, settings) + countdownStyle)
        }
        fun build(segment: Segment) = data(type, segment, settings) ?: NoDataComplicationData()
        // Le créneau en cours est la donnée par défaut ; les suivants sont les entrées de la timeline.
        // Chaque donnée est un objet distinct : partager un objet entre la donnée par défaut et une
        // entrée crée un cycle à la sérialisation (StackOverflowError).
        val entries = pieces.drop(1).map { TimelineEntry(TimeInterval(it.start, it.end), build(it)) }.toMutableList()
        // Jour sans horaires plus loin (près du pôle) : « pas de donnée » plutôt qu'un créneau dépassé.
        val coverageEnd = SeliTimeline.coverageEnd(segments, now)
        coverageEnd?.let {
            entries += TimelineEntry(TimeInterval(it, now.plus(SeliTimeline.DEFAULT_HORIZON)), NoDataComplicationData())
        }
        // Au-delà des 36 h, si aucun recalcul n'a eu lieu (appli arrêtée de force, réveil perdu), « pas de donnée »
        // plutôt que le retour à la première donnée, une prière passée (revue du 02/12).
        val horizonEnd = now.plus(SeliTimeline.DEFAULT_HORIZON)
        entries += TimelineEntry(TimeInterval(horizonEnd, horizonEnd.plus(java.time.Duration.ofDays(365))), NoDataComplicationData())
        var current = build(pieces.first())
        // La bibliothèque refuse une timeline dont la donnée par défaut est « pas de donnée » et dont une entrée
        // en a une (l'appli plantait la veille d'un jour spécial, essai du 30/11) : la donnée par défaut devient
        // alors une donnée vide du même type ; à défaut, la timeline s'arrête avant cette entrée.
        if (current is NoDataComplicationData) {
            val firstData = entries.indexOfFirst { it.complicationData !is NoDataComplicationData }
            if (firstData >= 0) {
                current = empty(type) ?: return ComplicationDataTimeline(current, entries.take(firstData))
            }
        }
        return ComplicationDataTimeline(current, entries)
    }

    /** Le même créneau en plusieurs morceaux, coupé aux instants de [cuts] qui tombent dedans. */
    private fun Segment.cutAt(cuts: List<Instant>): List<Segment> {
        val inside = cuts.filter { it > start && it < end }.distinct().sorted()
        val limits = listOf(start) + inside + end
        return limits.zipWithNext { from, to -> copy(start = from, end = to) }
    }

    /** Donnée « vide » du type demandé (rien d'affiché), si ce fournisseur en a une ; sinon null. */
    protected open fun empty(type: ComplicationType): ComplicationData? = null

    /**
     * Avant l'onboarding : « Régler », toucher → l'appli. Toujours dans le type demandé : la bibliothèque
     * refuse une donnée d'un autre type et l'appli planterait (revue experte du 30/11).
     */
    private fun setup(type: ComplicationType): ComplicationData {
        val label = text(getString(R.string.cmp_setup))
        val name = text(getString(R.string.app_name))
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(label, name)
                .setTitle(name).setMonochromaticImage(monoIcon()).setTapAction(tapAction()).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(label, name)
                .setTitle(name).setMonochromaticImage(monoIcon()).setTapAction(tapAction()).build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(0f, 0f, 1f, name)
                .setText(label).setTitle(name).setMonochromaticImage(monoIcon()).setTapAction(tapAction()).build()
            else -> NoDataComplicationData()
        }
    }

    protected fun text(s: CharSequence): ComplicationText = PlainComplicationText.Builder(s).build()

    /**
     * Compte à rebours actualisé par le système ; « ^1 » dans [template] est remplacé par la durée. [from] : début du
     * créneau. Revue du 02/12 : en français, le style à deux unités (« 1 h 27 m ») dépasse la longueur que Wear OS
     * accepte et retombe sur une seule unité **arrondie vers le haut** (« dans 2 h » pour 1 h 27, « Imsak dans 3 h »
     * pour 2 h 50). Dans ces langues, au-delà d'une heure : style chronomètre, exact (« dans 2:50 ») ; sous une heure,
     * le style à deux unités reste juste (« dans 19 m »). En anglais, « 2h 50m » tient : inchangé.
     */
    protected fun countdown(template: String, target: Instant, from: Instant): ComplicationText {
        val long = java.time.Duration.between(from, target) > COUNTDOWN_DUAL_LIMIT
        val style = if (long && !dualUnitFits()) TimeDifferenceStyle.STOPWATCH else TimeDifferenceStyle.SHORT_DUAL_UNIT
        return TimeDifferenceComplicationText.Builder(style, CountDownTimeReference(target))
            .setText(template)
            .setMinimumTimeUnit(TimeUnit.MINUTES)
            .build()
    }

    /**
     * Vrai si « 2 h 50 » s'écrit en deux unités (sinon Wear OS l'arrondit à « 3 h »). C'est le cadran qui écrit la
     * durée, dans la langue de la **montre**, pas dans celle choisie pour Seli (revue du 11/12 : « Fajr in 11 h » avec
     * Seli en anglais sur une montre en français).
     */
    internal fun dualUnitFits(): Boolean {
        val system = getSystemService(android.app.LocaleManager::class.java)?.systemLocales?.takeIf { !it.isEmpty }
        val shown = if (system == null) resources else createConfigurationContext(
            android.content.res.Configuration(resources.configuration).apply { setLocales(system) },
        ).resources
        val probe = TimeDifferenceComplicationText.Builder(
            TimeDifferenceStyle.SHORT_DUAL_UNIT, CountDownTimeReference(Instant.EPOCH.plusSeconds(170 * 60)),
        ).setMinimumTimeUnit(TimeUnit.MINUTES).build()
        return probe.getTextAt(shown, Instant.EPOCH).count { it.isDigit() } >= 3
    }

    /**
     * Compte à rebours lu par TalkBack (BC100, décision du 09/12 au soir) : « dans 11 h 28 min », jamais « 11:28 »
     * (lu comme une heure). Le texte affiché ne peut pas l'écrire ainsi en français au-delà d'une heure (voir
     * [countdown]) ; la description n'est pas affichée : la montre la calcule seule, à la minute près (une valeur
     * à la seconde faisait recharger le cadran chaque seconde, BC99). « ^1 » dans [template] : la durée.
     */
    protected fun spokenCountdown(template: String, target: Instant, from: Instant): ComplicationText =
        exactCountdown(template, target, from, getString(R.string.spoken_hour_unit), getString(R.string.spoken_minute_unit))

    /** Le même, à l'écran, pour une durée de moins d'une heure : « Iqama dans 8 min », unité courte de la langue. */
    protected fun shownCountdown(template: String, target: Instant, from: Instant): ComplicationText {
        val minute = getString(R.string.duration_minutes).replace("%d", "").trim()
        return exactCountdown(template, target, from, getString(R.string.spoken_hour_unit), minute)
    }

    private fun exactCountdown(template: String, target: Instant, from: Instant, hour: String, minute: String): ComplicationText {
        val before = template.substringBefore("^1")
        val after = template.substringAfter("^1", "")
        // Minutes arrondies vers le haut, comme le compte à rebours affiché (minimum : la minute).
        val minutes = DynamicInstant.platformTimeWithSecondsPrecision()
            .durationUntil(DynamicInstant.withSecondsPrecision(target))
            .toIntSeconds().plus(59).div(60)
        fun dynamic(h: DynamicInt32, m: DynamicInt32): DynamicString {
            fun c(t: String) = DynamicString.constant(t)
            val hoursOnly = h.format().concat(c(" $hour"))
            val both = hoursOnly.concat(c(" ")).concat(m.format()).concat(c(" $minute"))
            val minutesOnly = m.format().concat(c(" $minute"))
            return DynamicString.onCondition(h.eq(0)).use(minutesOnly)
                .elseUse(DynamicString.onCondition(m.eq(0)).use(hoursOnly).elseUse(both))
        }
        val total = ((java.time.Duration.between(from, target).seconds + 59) / 60).coerceAtLeast(0)
        val fallback = listOf(total / 60 to hour, total % 60 to minute)
            .filter { (n, _) -> n > 0 }.ifEmpty { listOf(0L to minute) }
            .joinToString(" ") { (n, unit) -> labels.number(n.toInt()) + " " + unit }
        return DynamicComplicationText(
            DynamicString.constant(before).concat(dynamic(minutes.div(60), minutes.rem(60))).concat(DynamicString.constant(after)),
            before + fallback + after,
        )
    }

    /**
     * Secondes restantes avant [target], calculées par le système, arrondies à la minute : à la seconde près, le cadran
     * rechargeait la complication chaque seconde et TalkBack relisait sans fin l'élément sous le doigt (BC99, Pixel Watch 3
     * et 5566, 09/12). Arrondi : un rechargement par minute.
     */
    protected fun remainingSeconds(target: Instant): DynamicFloat =
        DynamicInstant.platformTimeWithSecondsPrecision()
            .durationUntil(DynamicInstant.withSecondsPrecision(target))
            .toIntSeconds().div(60).times(60).asFloat()

    protected fun monoIcon(): MonochromaticImage =
        MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_complication)).build()

    /**
     * Date hégirienne d'un emplacement court (recette du 04/12 au soir, point 8) : croissant, jour en texte avec le mois
     * s'il tient en 7 caractères (« 5 Safar »), sinon le jour seul ; le mois toujours en titre (« Joum. II »).
     */
    protected fun hijriShort(h: tech.bagaly.seli.core.hijri.HijriDate): ShortTextComplicationData.Builder {
        val month = labels.hijriMonthTiny(h)
        val day = labels.number(h.day)
        val both = "$day $month"
        return ShortTextComplicationData.Builder(text(if (both.length <= 7) both else day), text(labels.hijri(h)))
            .setTitle(text(month))
            .setMonochromaticImage(monoIcon())
    }

    /**
     * Soleil pour un moment de jour (Chourouq, Dhohr, Asr), croissant pour les autres (Fajr, Maghrib, Icha, Imsak,
     * Iftar) : recette du 04/12 au soir, point 7.
     */
    protected fun momentIcon(m: Moment): MonochromaticImage {
        val day = m is Moment.Prayer && m.event.kind in setOf(PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR)
        return MonochromaticImage.Builder(Icon.createWithResource(this, if (day) R.drawable.ic_sun else R.drawable.ic_complication)).build()
    }

    /** Toucher une complication ouvre l'appli sur l'écran Aujourd'hui (cahier 2). */
    protected fun tapAction(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        /** En deçà, le compte à rebours garde deux unités (« 19 m ») ; au-delà, voir [countdown]. */
        val COUNTDOWN_DUAL_LIMIT: java.time.Duration = java.time.Duration.ofMinutes(60)
    }
}
