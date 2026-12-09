package tech.bagaly.seli.complication

import android.graphics.drawable.Icon
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicFloat
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.SmallImage
import androidx.wear.watchface.complications.data.SmallImageComplicationData
import androidx.wear.watchface.complications.data.SmallImageType
import tech.bagaly.seli.R
import tech.bagaly.seli.core.day.Segment
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.special.Tone

/**
 * « Prochaine prière » : la complication principale (cahier 7, 12.1 D et 18.2).
 * RANGED_VALUE : *title* = nom (« Asr », « Iftar »), *text* = heure, *value* = part écoulée depuis le
 * moment précédent (valeur dynamique, l'anneau avance seul). En Ramadan : Iftar puis Imsak.
 */
class NextPrayerService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        val s = segment.snapshot
        val f = Surface.of(s)
        val name = labels.moment(f.primary)
        val time = labels.time(f.primary, s.place.zoneId)
        // Description lue par TalkBack : le compte à rebours est calculé par le système, jamais figé.
        // « environ 04:40 » plutôt que « ≈ 04:40 » pour TalkBack (revue du 02/12).
        val description = countdown(getString(R.string.cmp_next_long, name, labels.spoken(time)), f.primary.instant, segment.start)
        return when (type) {
            ComplicationType.RANGED_VALUE -> {
                val total = (f.primary.instant.epochSecond - f.since.epochSecond).coerceAtLeast(1).toFloat()
                // Secondes restantes avant le moment, calculées par le système, arrondies à la minute : à la seconde
                // près, le cadran rechargeait la complication chaque seconde et TalkBack relisait sans fin l'élément
                // sous le doigt (BC99, Pixel Watch 3 et 5566, 09/12). Arrondi : un rechargement par minute.
                val remaining = DynamicInstant.platformTimeWithSecondsPrecision()
                    .durationUntil(DynamicInstant.withSecondsPrecision(f.primary.instant))
                    .toIntSeconds().div(60).times(60).asFloat()
                RangedValueComplicationData.Builder(
                    DynamicFloat.constant(total).minus(remaining),
                    fallbackValue = (f.progress(segment.start) * total),
                    min = 0f,
                    max = total,
                    contentDescription = description,
                )
                    .setTitle(text(name))
                    .setText(text(time))
                    .setMonochromaticImage(monoIcon())
                    .setTapAction(tapAction())
                    .build()
            }
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(time), description)
                .setTitle(text(name))
                .setMonochromaticImage(monoIcon())
                .setTapAction(tapAction())
                .build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                countdown(getString(R.string.cmp_next_long, name, time), f.primary.instant, segment.start), description,
            )
                .setTitle(s.place.name?.let(::text))
                .setMonochromaticImage(monoIcon())
                .setTapAction(tapAction())
                .build()
            else -> null
        }
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = when (type) {
        ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(0.6f, 0f, 1f, text(getString(R.string.cmp_next)))
            .setTitle(text(getString(R.string.prayer_asr))).setText(text("15:42")).setMonochromaticImage(monoIcon()).build()
        ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text("15:42"), text(getString(R.string.cmp_next)))
            .setTitle(text(getString(R.string.prayer_asr))).setMonochromaticImage(monoIcon()).build()
        ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
            text(getString(R.string.cmp_next_long, getString(R.string.prayer_asr), "15:42").replace("^1", "1 h 12")),
            text(getString(R.string.cmp_next)),
        ).setMonochromaticImage(monoIcon()).build()
        else -> null
    }
}

/**
 * « Prière suivante » : la prière d'après la prochaine ; en Ramadan l'autre moment (Imsak ou Iftar). Icône soleil ou
 * croissant selon le moment, nom en titre (recette du 04/12 au soir, point 7).
 */
class FollowingPrayerService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        val s = segment.snapshot
        val m = Surface.of(s).secondary
        val name = labels.moment(m)
        val time = labels.time(m, s.place.zoneId)
        val description = text("$name ${labels.spoken(time)}")
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(time), description)
                .setTitle(text(name)).setMonochromaticImage(momentIcon(m)).setTapAction(tapAction()).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text("$name $time"), description)
                .setMonochromaticImage(momentIcon(m)).setTapAction(tapAction()).build()
            else -> null
        }
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        // Aperçu cohérent avec « Prochaine prière » (Asr 15:42) : la prière d'après est le Maghrib (revue du 01/12).
        val name = getString(R.string.prayer_maghrib)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text("18:05"), text(getString(R.string.cmp_following)))
                .setTitle(text(name)).setMonochromaticImage(monoIcon()).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text("$name 18:05"), text(getString(R.string.cmp_following)))
                .setMonochromaticImage(monoIcon()).build()
            else -> null
        }
    }
}

/** « Compte à rebours » : « Maghrib dans 1 h 20 » / « Iftar dans 1 h 20 » (cahier 12.1 D), actualisé par le système. */
class CountdownService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        val m = Surface.of(segment.snapshot).primary
        val name = labels.moment(m)
        val description = countdown(getString(R.string.cmp_moment_in, name), m.instant, segment.start)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(countdown("^1", m.instant, segment.start), description)
                .setTitle(text(name)).setMonochromaticImage(monoIcon()).setTapAction(tapAction()).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(countdown(getString(R.string.cmp_moment_in, name), m.instant, segment.start), description)
                .setTapAction(tapAction()).build()
            else -> null
        }
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        // Même exemple que « Prochaine prière » (Asr 15:42) : l'aperçu du cadran reste cohérent.
        val name = getString(R.string.prayer_asr)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text("1 h 12"), text(getString(R.string.cmp_countdown)))
                .setTitle(text(name)).setMonochromaticImage(monoIcon()).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text(getString(R.string.cmp_moment_in, name).replace("^1", "1 h 12")), text(getString(R.string.cmp_countdown)),
            ).build()
            else -> null
        }
    }
}

/**
 * « Jour spécial » : la pastille (cahier 6.3 et 12.1). LONG_TEXT : texte complet ; SHORT_TEXT : « J26 » + note en titre
 * (« ce soir : nuit 27 »).
 * Jamais vide (recette du 04/12 au soir, point 9, décision C) : hors des jours spéciaux et de leur fenêtre d'annonce
 * (7 jours, 14 pour le Ramadan), la date hégirienne courte avec le croissant. Le cadran Seli n'en dessine pas de
 * pastille (titre de quatre espaces sans chasse).
 */
class SpecialDayService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        val badge = segment.snapshot.badge ?: return segment.snapshot.hijri?.let { ordinary(type, it) }
        val long = labels.badge(badge)
        return when (type) {
            // Emplacement court : en Ramadan « J26 » en texte et la note (« ce soir : nuit impaire ») en titre.
            ComplicationType.SHORT_TEXT -> {
                val (main, title) = labels.badgeParts(badge, segment.snapshot.hijri)
                ShortTextComplicationData.Builder(text(main), text(long))
                    .setTitle(title?.let(::text))
                    .setTapAction(tapAction()).build()
            }
            // Le titre porte la couleur de la pastille pour le cadran Seli (WFF ne compare pas les textes,
            // mais sait compter les caractères) : 1, 2 ou 3 espaces sans chasse = or, neutre, gris.
            // Invisible sur les autres cadrans.
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(labels.badgeForFace(badge)), text(long))
                .setTitle(text(toneMarker(badge.tone)))
                .setTapAction(tapAction()).build()
            else -> null
        }
    }

    /** Jour ordinaire : la date hégirienne courte (« 25 », titre « Joum. II ») avec le croissant. */
    private fun ordinary(type: ComplicationType, h: HijriDate): ComplicationData? = when (type) {
        ComplicationType.SHORT_TEXT -> hijriShort(h).setTapAction(tapAction()).build()
        ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(labels.hijriCompact(h)), text(labels.hijri(h)))
            .setTitle(text(ZERO_WIDTH_SPACE.repeat(ORDINARY_MARKER)))
            .setMonochromaticImage(monoIcon())
            .setTapAction(tapAction()).build()
        else -> null
    }

    /** Sans date hégirienne (jamais en pratique) : texte vide (le cadran Seli ne dessine alors pas de pastille). */
    override fun empty(type: ComplicationType): ComplicationData? = when (type) {
        ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(""), text("")).build()
        ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(""), text("")).build()
        else -> null
    }

    private fun toneMarker(tone: Tone): String = ZERO_WIDTH_SPACE.repeat(
        when (tone) {
            Tone.GOLD -> 1
            Tone.NEUTRAL -> 2
            Tone.GRAY -> 3
        },
    )

    private companion object {
        const val ZERO_WIDTH_SPACE = "\u200B"

        /** Titre d'un jour ordinaire pour le cadran Seli : quatre espaces sans chasse (1 à 3 : couleur de la pastille). */
        const val ORDINARY_MARKER = 4
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        // Aperçu cohérent avec la date hégirienne (14 Rajab 1448) et le décor hors Ramadan : les jours blancs, sous leur
        // forme courte dans un emplacement court (« Jours blancs » était coupé sur Bogolan, recette du 04/12, point 10).
        val long = labels.specialDay(tech.bagaly.seli.core.special.SpecialDay.WHITE_DAYS)
        return when (type) {
            ComplicationType.SHORT_TEXT -> {
                val (main, title) = labels.badgeParts(tech.bagaly.seli.core.special.Badge.Today(tech.bagaly.seli.core.special.SpecialDay.WHITE_DAYS))
                ShortTextComplicationData.Builder(text(main), text(long)).setTitle(title?.let(::text)).build()
            }
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(long), text(long))
                .setTitle(text(toneMarker(tech.bagaly.seli.core.special.SpecialDay.WHITE_DAYS.tone))).build()
            else -> null
        }
    }
}

/**
 * « Date hégirienne » (cahier 7) : « 18 Joumada II 1448 », toujours avec l'année ; change au Maghrib
 * et suit le décalage de l'utilisateur. SHORT_TEXT : jour en *text*, mois en *title*.
 */
class HijriDateService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        val h = segment.snapshot.hijri ?: return null
        return build(type, h)
    }

    private fun build(type: ComplicationType, h: HijriDate): ComplicationData? {
        val full = text(labels.hijri(h))
        return when (type) {
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(labels.hijriCompact(h)), full)
                .setTapAction(tapAction()).build()
            ComplicationType.SHORT_TEXT -> hijriShort(h).setTapAction(tapAction()).build()
            else -> null
        }
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, HijriDate(1448, 7, 14))
}

/** « Décor » (cahier 7) : croissant pendant le Ramadan, étoile à huit branches le reste de l'année. */
class DecorService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        if (type != ComplicationType.SMALL_IMAGE) return null
        val ramadan = segment.snapshot.ramadan != null
        return image(ramadan)
    }

    private fun image(ramadan: Boolean): ComplicationData {
        val res = if (ramadan) R.drawable.decor_ramadan else R.drawable.decor_normal
        val description = getString(if (ramadan) R.string.cmp_decor_ramadan else R.string.cmp_decor_normal)
        return SmallImageComplicationData.Builder(
            SmallImage.Builder(Icon.createWithResource(this, res), SmallImageType.ICON).build(),
            text(description),
        ).setTapAction(tapAction()).build()
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SMALL_IMAGE) image(ramadan = false) else null
}

