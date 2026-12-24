package tech.bagaly.seli.complication

import android.graphics.drawable.Icon
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicFloat
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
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
        // « Fajr à 07:17, dans 11 h 28 min » (BC100), puis la prière d'après : « …, puis Chourouq à 08:31 ». Sur le cadran
        // Seli, le cadre TalkBack de cet emplacement couvre les deux colonnes (sa zone de dessin) : il lit les deux
        // prières (BC102, décision du 10/12).
        val then = f.secondary.let { getString(R.string.cmp_following_spoken, labels.moment(it), labels.spoken(labels.time(it, s.place.zoneId))) }
        val spoken = getString(R.string.cmp_next_then, getString(R.string.cmp_next_spoken, name, labels.spoken(time)), then)
        val description = spokenCountdown(spoken, f.primary.instant, segment.start)
        return when (type) {
            ComplicationType.RANGED_VALUE -> {
                val total = (f.primary.instant.epochSecond - f.since.epochSecond).coerceAtLeast(1).toFloat()
                RangedValueComplicationData.Builder(
                    DynamicFloat.constant(total).minus(remainingSeconds(f.primary.instant)),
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
        val description = text(getString(R.string.cmp_following_spoken, name, labels.spoken(time)))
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
        val description = spokenCountdown(getString(R.string.cmp_moment_in, name), m.instant, segment.start)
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
 * pastille.
 */
class SpecialDayService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? {
        // Jour ordinaire : rien (décision du 09/12 au soir, BC100). Le cadran Seli n'y dessine pas de pastille, et
        // TalkBack y lisait la date hégirienne ; un autre cadran prend « Date hégirienne » pour l'afficher.
        val badge = segment.snapshot.badge ?: return empty(type)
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
            // mais sait compter les caractères) : 1, 2 ou 3 espaces insécables = or, neutre, gris.
            // Invisible sur les autres cadrans. Surtout pas d'espace sans chasse (U+200B) : un cadran qui dessine un
            // titre de largeur nulle fait planter le moteur de Wear OS 4 (« width and height must be > 0 », 23/12).
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(labels.badgeForFace(badge)), text(long))
                .setTitle(text(toneMarker(badge.tone)))
                .setTapAction(tapAction()).build()
            else -> null
        }
    }

    /** Jour ordinaire : texte vide, sans description (le cadran Seli ne dessine pas de pastille, TalkBack ne lit rien). */
    override fun empty(type: ComplicationType): ComplicationData? = when (type) {
        ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(""), text("")).build()
        ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(""), text("")).build()
        else -> null
    }

    private fun toneMarker(tone: Tone): String = INVISIBLE.repeat(
        when (tone) {
            Tone.GOLD -> 1
            Tone.NEUTRAL -> 2
            Tone.GRAY -> 3
        },
    )

    private companion object {
        const val INVISIBLE = "\u00A0"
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
        // Date civile du créneau : les créneaux changent à minuit (SeliTimeline.segments).
        return build(type, h, segment.start.atZone(segment.snapshot.place.zoneId).toLocalDate())
    }

    /**
     * LONG_TEXT : sur le cadran Seli, cet emplacement dessine toute la ligne « jeu. 10 déc. · 2 Rajab 1448 » ; TalkBack
     * la lit d'un seul cadre, « jeudi 10 décembre, 2 Rajab 1448 » (BC102, décision du 10/12). [day] null : aperçu.
     */
    private fun build(type: ComplicationType, h: HijriDate, day: java.time.LocalDate? = null): ComplicationData? {
        val full = text(day?.let { getString(R.string.cmp_hijri_spoken, labels.dayDate(it), labels.hijri(h)) } ?: labels.hijri(h))
        return when (type) {
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(labels.hijriCompact(h)), full)
                .setTitle(shortForm(h)).setTapAction(tapAction()).build()
            ComplicationType.SHORT_TEXT -> hijriShort(h).setTapAction(tapAction()).build()
            else -> null
        }
    }

    /**
     * « 30 Dhul-qi. 1448 » en titre, quand la date entière est trop longue pour Galet et Aiguilles : le cadran choisit la
     * forme qui tient. Pas de titre pour les autres dates, un cadran d'une autre marque l'afficherait en double.
     */
    private fun shortForm(h: HijriDate): ComplicationText? {
        if (labels.hijriCompact(h).length <= LONGEST_FULL_DATE) return null
        return text(getString(R.string.hijri_date, h.day, labels.hijriMonthTiny(h), h.year))
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, HijriDate(1448, 7, 14))

    private companion object {
        /** « 15 Joumada II 1448 » : 18 caractères, ce qui tient à la taille normale sur les deux cadrans. */
        const val LONGEST_FULL_DATE = 18
    }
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
        // Décor : TalkBack ne le lit pas (BC100, décision du 09/12 au soir) : description vide et **aucune action au
        // toucher** (BC101) ; avec une action, la montre le proposait quand même, « Sans libellé ».
        return SmallImageComplicationData.Builder(
            SmallImage.Builder(Icon.createWithResource(this, res), SmallImageType.ICON).build(),
            androidx.wear.watchface.complications.data.ComplicationText.EMPTY,
        ).build()
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SMALL_IMAGE) image(ramadan = false) else null
}

