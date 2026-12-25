package tech.bagaly.seli.complication

import android.graphics.drawable.Icon
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicFloat
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import tech.bagaly.seli.R
import tech.bagaly.seli.core.day.FaceLine
import tech.bagaly.seli.core.day.FacePrayer
import tech.bagaly.seli.core.day.Moment
import tech.bagaly.seli.core.day.Segment
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant

/*
 * Complications faites pour les cadrans Galet et Aiguilles (décision du 24/12/2026). Les règles sont dans
 * core/day/FaceDay.kt ; ici, seulement la mise en forme pour Wear OS.
 */

/**
 * La prochaine prière avec son numéro (1 Fajr … 6 Icha), que le cadran lit sans comparer de nom.
 *
 * Une complication n'a pas de champ libre et un emplacement ne lit pas les données d'un autre : le numéro voyage donc dans
 * les bornes de la jauge. min = numéro × 100 000, et valeur et max sont décalées d'autant : la part écoulée ne change pas.
 * Côté cadran : numéro = MIN / 100 000, secondes restantes = MAX − VALUE.
 */
class FacePrayerService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        if (type != ComplicationType.RANGED_VALUE) return null
        val prayer = FacePrayer.of(segment.snapshot)
        val target = prayer.moment.instant
        val name = nameOf(prayer.moment)
        val time = labels.time(prayer.moment, segment.snapshot.place.zoneId)
        val min = prayer.number * NUMBER_STEP
        val max = min + (target.epochSecond - prayer.since.epochSecond).coerceAtLeast(1)
        val remainingAtStart = target.epochSecond - segment.start.epochSecond
        val spoken = getString(R.string.cmp_next_spoken, name, labels.spoken(time))
        return RangedValueComplicationData.Builder(
            DynamicFloat.constant(max).minus(remainingSeconds(target)),
            fallbackValue = (max - remainingAtStart).coerceIn(min, max),
            min = min,
            max = max,
            contentDescription = spokenCountdown(spoken, target, segment.start),
        )
            .setTitle(text(name))
            .setText(text(time))
            .setMonochromaticImage(monoIcon())
            .setTapAction(tapAction())
            .build()
    }

    /**
     * Un jour de jeûne, « Maghrib (Iftar) » : les deux mots, sans remplacer la prière par l'iftar (demande de Daouda, 25/12/2026).
     * Les cadrans en chiffres cherchent la parenthèse pour couper le titre en deux : garder « nom (iftar) ».
     */
    private fun nameOf(moment: Moment): String {
        val name = labels.moment(moment)
        return if (moment is Moment.Iftar) "${getString(R.string.prayer_maghrib)} ($name)" else name
    }

    /** Asr aux deux tiers du chemin : même exemple que « Prochaine prière ». */
    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        if (type != ComplicationType.RANGED_VALUE) return null
        // Galet et Aiguilles se montrent à 10:10 dans l'éditeur : Dhohr à 13:04, donc « dans 2 h 54 ».
        val min = DHUHR_NUMBER * NUMBER_STEP
        val max = min + PREVIEW_GAP_SECONDS
        return RangedValueComplicationData.Builder(max - PREVIEW_LEFT_SECONDS, min, max, text(getString(R.string.cmp_next)))
            .setTitle(text(getString(R.string.prayer_dhuhr)))
            .setText(text("13:04"))
            .setMonochromaticImage(monoIcon())
            .build()
    }

    internal companion object {
        /** Plus long que l'écart entre deux prières (en secondes), et assez petit pour rester exact dans un Float. */
        const val NUMBER_STEP = 100_000f
        private const val DHUHR_NUMBER = 3
        private const val PREVIEW_GAP_SECONDS = 4 * 3_600f + 20 * 60f
        private const val PREVIEW_LEFT_SECONDS = 2 * 3_600f + 54 * 60f
    }
}

/**
 * Iqama, iftar ou imsak (la ligne du bas de Galet). Une heure : « Iqama » en titre et « 15:15 » en texte ; entre l'adhan et
 * l'iqama : « Iqama dans 8 min » en texte, sans titre.
 *
 * RANGED_VALUE : la valeur dit de quoi il s'agit ([Kind]), pour que le cadran n'ait aucun nom à comparer. SHORT_TEXT et
 * LONG_TEXT : pour les cadrans des autres. Rien à dire (iqama inconnue) : [Kind.NOTHING] et un texte vide ; le cadran dessine
 * alors ce qu'il veut.
 */
class FaceLineService : SeliComplicationService() {

    /** Numéros connus des cadrans déjà vendus ([code]) : ne jamais les changer. */
    private enum class Kind(val code: Float, val icon: Int) {
        NOTHING(0f, R.drawable.ic_complication),
        IQAMA(1f, R.drawable.ic_minaret),
        IQAMA_SOON(2f, R.drawable.ic_minaret),
        IFTAR(3f, R.drawable.ic_sunset),
        IMSAK(4f, R.drawable.ic_sunset),
    }

    private class Line(val kind: Kind, val title: ComplicationText?, val text: ComplicationText, val spoken: ComplicationText)

    override fun data(type: ComplicationType, segment: Segment, settings: SeliSettings): ComplicationData? {
        val zone = segment.snapshot.place.zoneId
        return when (val line = FaceLine.of(segment.snapshot, settings, segment.start)) {
            null -> empty(type)
            is FaceLine.IqamaSoon -> build(type, countdownTo(line.iqama.instant, segment.start))
            is FaceLine.IqamaAt -> build(type, timed(Kind.IQAMA, getString(R.string.iqama), labels.time(line.iqama, zone)))
            is FaceLine.Fasting -> {
                val kind = if (line.moment is Moment.Iftar) Kind.IFTAR else Kind.IMSAK
                build(type, timed(kind, labels.moment(line.moment), labels.time(line.moment, zone)))
            }
        }
    }

    override fun extraChanges(segment: Segment, settings: SeliSettings): List<Instant> = FaceLine.changes(segment.snapshot, settings)

    override fun empty(type: ComplicationType): ComplicationData? = build(type, Line(Kind.NOTHING, null, text(""), text("")))

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        build(type, timed(Kind.IQAMA, getString(R.string.iqama), "13:19"))

    private fun timed(kind: Kind, name: String, time: String) =
        Line(kind, text(name), text(time), text(getString(R.string.cmp_following_spoken, name, labels.spoken(time))))

    private fun countdownTo(iqama: Instant, from: Instant): Line {
        val sentence = getString(R.string.cmp_moment_in, getString(R.string.iqama))
        return Line(Kind.IQAMA_SOON, null, shownCountdown(sentence, iqama, from), spokenCountdown(sentence, iqama, from))
    }

    /** Une ligne vide n'a ni icône ni action : avec une action, TalkBack la proposerait « Sans libellé » (BC101). */
    private fun build(type: ComplicationType, line: Line): ComplicationData? {
        val shown = line.kind != Kind.NOTHING
        val image = if (shown) MonochromaticImage.Builder(Icon.createWithResource(this, line.kind.icon)).build() else null
        val tap = if (shown) tapAction() else null
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(line.kind.code, 0f, Kind.IMSAK.code, line.spoken)
                .setTitle(line.title).setText(line.text).setMonochromaticImage(image).setTapAction(tap).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(line.text, line.spoken)
                .setTitle(line.title).setMonochromaticImage(image).setTapAction(tap).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(line.text, line.spoken)
                .setTitle(line.title).setMonochromaticImage(image).setTapAction(tap).build()
            else -> null
        }
    }
}
