package tech.bagaly.seli.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.format.DateFormat
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.Moment
import tech.bagaly.seli.core.day.TimedEvent
import tech.bagaly.seli.core.eve.Eve
import tech.bagaly.seli.core.eve.EveAnswer
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.eve.EveTopic
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.RamadanNote
import tech.bagaly.seli.core.special.SpecialDay
import tech.bagaly.seli.core.text.Languages
import tech.bagaly.seli.core.text.localDigits
import tech.bagaly.seli.core.text.signed
import java.text.NumberFormat
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Tous les textes affichés viennent des ressources (cahier 10.1) : aucune chaîne en dur ici. */
class Labels(private val context: Context) {

    /** Langue de la configuration (celle de l'appli, ou de la montre si l'appli suit la montre). */
    private val configured: Locale get() = context.resources.configuration.locales[0]

    /** Français, langue par défaut (values/) : aussi pour une langue que Seli n'a pas. */
    val isFrench: Boolean get() = locale.language == "fr"

    /**
     * Langue des dates et des nombres : celle des textes réellement affichés. Une montre en espagnol
     * reçoit les textes français (langue par défaut) : les jours et les mois doivent l'être aussi (revue du 02/12).
     */
    val locale: Locale get() = if (Languages.isSupported(configured)) configured else Locale.FRANCE

    private val isRtl: Boolean get() = locale.language == "ar" || locale.language == "ur"

    /** Un nombre seul, avec les chiffres de la langue. */
    fun number(n: Int): String = n.toString().localDigits(locale)

    /** Un texte dont les nombres sont écrits dans la traduction (« 7 jours », « nuit 27 ») : chiffres de la langue. */
    fun withDigits(id: Int): String = context.getString(id).localDigits(locale)

    /**
     * 12 ou 24 h comme la montre (et donc comme le cadran) : le réglage de la montre, sinon l'usage de **sa** langue,
     * pas celle de l'appli (revue du 02/12 : montre en anglais américain et appli en français → cadran en 12 h, appli
     * en 24 h).
     */
    internal fun is24Hour(): Boolean {
        when (android.provider.Settings.System.getString(context.contentResolver, android.provider.Settings.System.TIME_12_24)) {
            "24" -> return true
            "12" -> return false
        }
        // La langue de la montre, pas celle de l'appli : Android l'écrit aussi dans Resources.getSystem() quand une
        // langue est choisie pour l'appli (revue du 11/12).
        val system = context.getSystemService(android.app.LocaleManager::class.java)?.systemLocales?.takeIf { !it.isEmpty }?.get(0)
            ?: android.content.res.Resources.getSystem().configuration.locales[0]
        val pattern = DateFormat.getBestDateTimePattern(system, "jm")
        return pattern.contains('H') || pattern.contains('k')
    }

    /** « de Niort », « d'Alger », « du Caire », « des Abymes » ; en anglais, le nom seul (revue du 11/12). */
    fun ofCity(name: String): String = when {
        name.startsWith("Le ") -> context.getString(R.string.of_city_le, name.removePrefix("Le "))
        name.startsWith("Les ") -> context.getString(R.string.of_city_les, name.removePrefix("Les "))
        name.isNotEmpty() && java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)[0] in "AEIOUŒÆ" ->
            context.getString(R.string.of_city_vowel, name)
        else -> context.getString(R.string.of_city, name)
    }

    /** « mer. 16 déc. » : une date courte, dans la langue des textes (une montre en espagnol lit le français). */
    fun shortDate(date: java.time.LocalDate): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).localDigits(locale).format(date)

    fun prayer(kind: PrayerKind, friday: Boolean = false): String = context.getString(
        when (kind) {
            PrayerKind.FAJR -> R.string.prayer_fajr
            PrayerKind.SUNRISE -> R.string.prayer_sunrise
            PrayerKind.DHUHR -> if (friday) R.string.prayer_jumuah else R.string.prayer_dhuhr
            PrayerKind.ASR -> R.string.prayer_asr
            PrayerKind.MAGHRIB -> R.string.prayer_maghrib
            PrayerKind.ISHA -> R.string.prayer_isha
        },
    )

    fun prayer(event: TimedEvent): String = prayer(event.kind, event.isJumuah)

    /** Nom court d'un moment des surfaces : prière, « Imsak » (« Fajr » si la marge est à 0), « Iftar ». */
    fun moment(m: Moment): String = when (m) {
        is Moment.Prayer -> prayer(m.event)
        is Moment.Imsak -> context.getString(if (m.minutes == 0) R.string.prayer_fajr else R.string.imsak_short)
        is Moment.Iftar -> context.getString(R.string.iftar)
    }

    fun time(m: Moment, zone: ZoneId): String = time(PrayerTime(m.instant, m.approximate), zone)

    /** Heure locale du lieu, au format 12 ou 24 h de la montre (cahier 4.4) : « 17:53 », « 5:53 PM », « ≈ 4:40 AM ». */
    fun time(time: PrayerTime, zone: ZoneId): String = timeParts(time, zone).toString()

    /**
     * Une heure seule dans une notification (« 18:19 », rappel de l'iftar). Sans aucune lettre arabe, le système range la
     * ligne à gauche, loin de son titre (captures du 23/12) : marque de droite à gauche, l'heure elle-même isolée.
     */
    fun aloneInNotification(time: String): String = if (isRtl) "\u200F\u2066$time\u2069" else time

    /** Une heure réglée (Joumou'a), au format de la montre. */
    fun clock(time: java.time.LocalTime): String =
        time(PrayerTime(java.time.LocalDate.of(2000, 1, 1).atTime(time).toInstant(java.time.ZoneOffset.UTC)), java.time.ZoneOffset.UTC)

    /** Le réglage de la Joumou'a en une ligne : « Comme le Dhohr », « 13:00, rappel 30 min avant ». */
    fun jumuah(settings: tech.bagaly.seli.core.settings.SeliSettings): String {
        val time = settings.jumuah?.let { clock(it.time) } ?: context.getString(R.string.jumuah_like_dhuhr)
        val advance = settings.safeJumuahAdvance
        return if (advance == 0) time else context.getString(R.string.jumuah_summary, time, context.getString(R.string.jumuah_before, advance))
    }

    /** Les délais d'iqama réglés, en une ligne : « Fajr +20, Asr +10 » ; « Aucune » sinon. */
    fun iqamaSummary(settings: tech.bagaly.seli.core.settings.SeliSettings): String =
        adjustSummary(tech.bagaly.seli.core.iqama.Iqama.KINDS.associateWith { settings.iqamaMinutes(it) })
            .ifEmpty { context.getString(R.string.iqama_none) }

    fun timeParts(m: Moment, zone: ZoneId): TimeParts = timeParts(PrayerTime(m.instant, m.approximate), zone)

    /**
     * L'heure en deux morceaux (décision du 01/12, BC27) : en 12 h, « 5:53 » (sans zéro initial) et « AM » / « PM »,
     * que les surfaces écrivent plus petit juste après ; en 24 h, « 17:53 » seul.
     */
    fun timeParts(time: PrayerTime, zone: ZoneId): TimeParts {
        val at = time.instant.atZone(zone)
        val twelve = !is24Hour()
        val clock = if (twelve) DateTimeFormatter.ofPattern("h:mm", locale).localDigits(locale).format(at) else timeFormatter().format(at)
        val main = if (time.approximate) context.getString(R.string.approx_prefix, clock) else clock
        // « AM » / « PM » partout (décision du 01/12, BC27), jamais « p.m. », « pm » ou « م » selon la langue de la
        // montre : le cadran coupe l'heure sur ces deux lettres (revue du 02/12).
        return TimeParts(main, if (twelve) DateTimeFormatter.ofPattern("a", Locale.US).format(at) else null)
    }

    /** Lecture TalkBack d'une heure : « environ 04:40 » au lieu de « presque égal à 04:40 » (revue du 01/12, BC18). */
    fun spoken(time: String): String {
        val prefix = context.getString(R.string.approx_prefix, "")
        return if (time.startsWith(prefix)) context.getString(R.string.approx_spoken, time.removePrefix(prefix)) else time
    }

    /**
     * Lecture TalkBack d'un texte qui contient des heures estimées ou le point médian : « environ 04:40 » au lieu de
     * « presque égal à 04:40 », une virgule au lieu de « · » (BC103).
     */
    fun spokenText(text: String): String =
        text.replace("≈", context.getString(R.string.approx_spoken, "").trim()).replace(" · ", context.getString(R.string.list_separator))

    private fun timeFormatter(): DateTimeFormatter {
        val skeleton = if (is24Hour()) "Hm" else "hm"
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).localDigits(locale)
    }

    /** Arrondi à la minute supérieure, comme les complications et la tuile (« 1 min » jusqu'à l'heure). */
    fun duration(d: Duration): String {
        val minutes = ((d.seconds + 59) / 60).coerceAtLeast(0)
        return if (minutes >= 60) context.getString(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
        else context.getString(R.string.duration_minutes, minutes)
    }

    /**
     * Résumé des ajustements de la page Réglages : « Fajr −4, Dhohr +5, Maghrib +3, Icha +5 », dans l'ordre de la
     * journée, sans « min » et avec le vrai signe moins (recette du 04/12 au soir, point 13). Vide sans ajustement.
     */
    fun adjustSummary(adjustments: Map<PrayerKind, Int>): String = adjustments.filterValues { it != 0 }.toSortedMap()
        .entries.joinToString(context.getString(R.string.list_separator)) { (kind, minutes) -> prayer(kind, false) + " " + signed(minutes, locale) }

    /**
     * La date hégirienne de l'appli : la même forme que le cadran, les complications et la tuile (« 25 Joumada II
     * 1448 », forme courte du glossaire ; recette du 04/12 au soir, point 12 : l'appli écrivait « Joumada ath-thania »).
     */
    fun hijri(date: HijriDate): String = hijriCompact(date)

    /** « 18 Joumada II 1448 » : forme des surfaces (cahier 7), toujours avec l'année. */
    fun hijriCompact(date: HijriDate): String = context.getString(R.string.hijri_date, date.day, hijriMonthShort(date), date.year)

    fun hijriMonthShort(date: HijriDate): String =
        context.resources.getStringArray(R.array.hijri_months_short)[date.month - 1]

    fun methodName(method: Method): String = withDigits(
        when (method) {
            Method.MF12 -> R.string.method_mf12
            Method.FR15 -> R.string.method_fr15
            Method.GMP18 -> R.string.method_gmp18
            Method.MWL -> R.string.method_mwl
            Method.UMM_AL_QURA -> R.string.method_ummalqura
            Method.EGYPT -> R.string.method_egypt
            Method.KARACHI -> R.string.method_karachi
            Method.ISNA -> R.string.method_isna
            Method.MOONSIGHTING -> R.string.method_moonsighting
            Method.MAROC -> R.string.method_maroc
            Method.ALGERIE -> R.string.method_algerie
            Method.TUNISIE -> R.string.method_tunisie
            Method.DUBAI -> R.string.method_dubai
            Method.QATAR -> R.string.method_qatar
            Method.KUWAIT -> R.string.method_kuwait
            Method.SINGAPORE -> R.string.method_singapore
            Method.TURKEY -> R.string.method_turkey
            Method.CUSTOM -> R.string.method_custom
        },
    )

    /** « Fajr 18° · Icha 17° », calculé depuis les paramètres réels de la méthode. */
    fun methodDetail(method: Method, customFajr: Double, customIsha: Double): String {
        if (method == Method.MOONSIGHTING) return withDigits(R.string.method_moonsighting_detail)
        val p = method.baseParameters(customFajr, customIsha)
        val n = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
        return if (p.ishaInterval > 0) context.getString(R.string.method_angle_interval, n.format(p.fajrAngle), p.ishaInterval)
        else context.getString(R.string.method_angles, n.format(p.fajrAngle), n.format(p.ishaAngle))
    }

    /** Nom court pour la pastille du cadran : sans la précision entre parenthèses (« Mawlid »). */
    fun specialDayShort(day: SpecialDay): String = specialDay(day).replace(Regex("\\s*\\(.*\\)$"), "")

    fun specialDay(day: SpecialDay): String = withDigits(
        when (day) {
            SpecialDay.EID_FITR -> R.string.special_eid_fitr
            SpecialDay.EID_ADHA -> R.string.special_eid_adha
            SpecialDay.RAMADAN -> R.string.special_ramadan
            SpecialDay.ARAFAT -> R.string.special_arafat
            SpecialDay.ASHURA -> R.string.special_ashura
            SpecialDay.NEW_YEAR -> R.string.special_new_year
            SpecialDay.TASUA -> R.string.special_tasua
            SpecialDay.MAWLID -> R.string.special_mawlid
            SpecialDay.ISRA_MIRAJ -> R.string.special_isra_miraj
            SpecialDay.MID_SHABAN -> R.string.special_mid_shaban
            SpecialDay.TASHRIQ -> R.string.special_tashriq
            SpecialDay.SHAWWAL_SIX -> R.string.special_shawwal_six
            SpecialDay.DHUL_HIJJA_TEN -> R.string.special_dhul_hijja_ten
            SpecialDay.WHITE_DAYS -> R.string.special_white_days
            SpecialDay.MONDAY_FAST -> R.string.special_monday_fast
            SpecialDay.THURSDAY_FAST -> R.string.special_thursday_fast
        },
    )

    /** Texte de la pastille (cahier 12.1), version longue pour l'appli. */
    fun badge(badge: Badge, short: Boolean = false): String {
        val name: (SpecialDay) -> String = if (short) ::specialDayShort else ::specialDay
        return when (badge) {
            is Badge.Ramadan -> {
                val base = context.getString(R.string.ramadan_day, badge.day)
                val note = badge.note?.let(::ramadanNote)
                if (note == null) base else base + context.getString(R.string.badge_separator) + note
            }
            is Badge.Today -> name(badge.day)
            // Début du Ramadan pas encore confirmé (29 Cha'bane) : « Ramadan demain ? », comme « Aïd demain ? ».
            is Badge.Tomorrow -> when {
                badge.uncertain && badge.day == SpecialDay.EID_FITR -> context.getString(R.string.ramadan_note_eid_question)
                badge.uncertain -> context.getString(R.string.badge_ramadan_tomorrow_q)
                // « Ramadan demain », comme « Ramadan demain ? » (décision du 01/12, BC26).
                badge.day == SpecialDay.RAMADAN -> context.getString(R.string.badge_ramadan_tomorrow)
                else -> context.getString(R.string.badge_tomorrow, afterColon(badge.day, name(badge.day)))
            }
            is Badge.Tonight -> context.getString(R.string.badge_tonight, afterColon(badge.day, name(badge.day)))
            is Badge.Reminder ->
                context.resources.getQuantityString(R.plurals.badge_in_days, badge.inDays, name(badge.day), badge.inDays)
        }
    }

    /** Textes de la question de la veille : [title] et [subtitle] seulement pour Dhou al-hijja. */
    data class EveTexts(
        val title: String?,
        val question: String,
        val subtitle: String?,
        val answers: List<Pair<EveAnswer, String>>,
    )

    /**
     * Question de la veille et ses réponses, selon le jour où l'on répond ([daysAfterEve] : 0 le soir de la
     * veille, 1 le lendemain). Pour le Ramadan, les réponses parlent du jour de jeûne (revue experte du 30/11).
     * Dhou al-hijja (décision du 30/11) : titre « Date de l'Aïd al-Adha », sous-titre « Si oui, l'Aïd al-Adha sera
     * le dimanche 16 mai. », mêmes réponses que pour le Ramadan (sans le mot « jeûne »).
     */
    fun eveQuestion(eve: Eve, daysAfterEve: Int): EveTexts {
        val morning = daysAfterEve >= 1
        val ramadan = eve.topic == EveTopic.RAMADAN
        val dhulHijja = eve.topic == EveTopic.DHUL_HIJJA
        val question = context.getString(
            when (eve.topic) {
                EveTopic.RAMADAN -> if (morning) R.string.eve_q_ramadan_today else R.string.eve_q_ramadan
                EveTopic.EID -> if (morning) R.string.eve_q_eid_today else R.string.eve_q_eid
                EveTopic.DHUL_HIJJA -> if (morning) R.string.eve_q_dhul_hijja_today else R.string.eve_q_dhul_hijja
            },
        )
        val answers = buildList {
            if (ramadan) {
                add(EveAnswer.TOMORROW to (if (morning) R.string.eve_r_yes_m else R.string.eve_r_yes))
                add(EveAnswer.DAY_AFTER to (if (morning) R.string.eve_r_day_after_m else R.string.eve_r_day_after))
                add(EveAnswer.TODAY to (if (morning) R.string.eve_r_today_m else R.string.eve_r_today))
            } else if (dhulHijja) {
                add(EveAnswer.TOMORROW to (if (morning) R.string.eve_e_yes_m else R.string.eve_yes))
                add(EveAnswer.DAY_AFTER to (if (morning) R.string.eve_e_day_after_m else R.string.eve_day_after))
                add(EveAnswer.TODAY to (if (morning) R.string.eve_dh_today_m else R.string.eve_dh_today))
            } else {
                add(EveAnswer.TOMORROW to (if (morning) R.string.eve_e_yes_m else R.string.eve_yes))
                add(EveAnswer.DAY_AFTER to (if (morning) R.string.eve_e_day_after_m else R.string.eve_day_after))
            }
            add(EveAnswer.NOT_YET to R.string.eve_not_yet)
        }.map { (a, id) -> a to context.getString(id) }
        return EveTexts(
            title = if (dhulHijja) context.getString(R.string.eve_dh_title) else null,
            question = question,
            subtitle = if (dhulHijja) context.getString(R.string.eve_dh_if_yes, dayDate(EveQuestion.eidAdhaIfYes(eve))) else null,
            answers = answers,
        )
    }

    /** « dimanche 16 mai ». */
    fun dayDate(date: java.time.LocalDate): String {
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).localDigits(locale).format(date)
    }

    /** Titre d'un début de mois noté (réglages) : « Début du Ramadan 1448 », « Aïd al-Fitr 1448 »… */
    fun monthStart(entry: EveQuestion.MonthStart): String = context.getString(
        when (entry.topic) {
            EveTopic.RAMADAN -> R.string.month_start_ramadan
            EveTopic.EID -> R.string.month_start_eid
            EveTopic.DHUL_HIJJA -> R.string.month_start_dhul_hijja
        },
        entry.hijriYear,
    )

    /** « lundi 8 février 2027 ». */
    /** « 21 juin ». */
    fun dayMonthYear(date: java.time.LocalDate): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMMy"), locale).localDigits(locale).format(date)

    fun dayMonth(date: java.time.LocalDate): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale).localDigits(locale).format(date)

    fun longDate(date: java.time.LocalDate): String {
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMy"), locale).localDigits(locale).format(date)
    }

    /**
     * Pastille pour le cadran Seli, qui l'affiche sur deux lignes quand elle est longue : une seule espace
     * sécable, à l'endroit où couper ; les autres deviennent insécables (même texte, mêmes caractères à
     * compter). Coupure : après le jour du Ramadan (« Ramadan · jour 26 · » / « ce soir : nuit impaire »),
     * sinon devant une parenthèse (« Demain : Mawlid » / « (naissance du Prophète ﷺ) »), sinon au milieu.
     *
     * Arabe et ourdou : si les deux morceaux tiennent sur une ligne, le moteur du cadran les pose de gauche à droite,
     * donc dans le mauvais ordre (essai du 23/12, Wear OS 4). Texte court (pastille d'une ligne) : lié en entier. Texte
     * long (pastille de deux lignes) : chaque morceau est élargi des deux côtés jusqu'à dépasser une demi-ligne.
     */
    fun badgeForFace(badge: Badge): String {
        // Sur la pastille du cadran, les noms sans précision entre parenthèses (« ﷺ » y serait illisible).
        val text = badge(badge, short = true)
        val separator = context.getString(R.string.badge_separator)
        val cut = when {
            isRtl && text.length < FACE_BADGE_TWO_LINES -> -1
            badge is Badge.Ramadan && badge.note != null ->
                context.getString(R.string.ramadan_day, badge.day).length + separator.length - 1
            text.contains(" (") -> text.indexOf(" (")
            else -> text.indices.filter { text[it] == ' ' }.minByOrNull { kotlin.math.abs(it - text.length / 2) } ?: -1
        }
        val pieces = if (cut < 0) listOf(text) else listOf(text.substring(0, cut), text.substring(cut + 1))
        return pieces.map { it.replace(' ', NBSP) }.joinToString(" ") { if (isRtl && cut >= 0) widened(it) else it }
    }

    /** [piece] centré entre des espaces insécables, un peu plus large qu'une demi-ligne de la pastille du cadran. */
    private fun widened(piece: String): String {
        val missing = FACE_BADGE_WIDTH * 0.55f - facePaint.measureText(piece)
        if (missing <= 0) return piece
        val side = NBSP.toString().repeat(kotlin.math.ceil(missing / 2 / facePaint.measureText(NBSP.toString())).toInt())
        return side + piece + side
    }

    /**
     * La pastille en deux morceaux pour un emplacement court d'un autre cadran : (texte ≤ 7 caractères environ, titre).
     * Formes courtes décidées par Daouda le 02/12 (BC53, glossaire) : « Fitr » / « Aïd », « Ram. 26 », « Nuit 27 » /
     * « Ce soir », la forme courte de X avec « Demain » ou « J-N ». [hijri] : date hégirienne en cours (année du nouvel an).
     */
    fun badgeParts(badge: Badge, hijri: HijriDate? = null): Pair<String, String?> {
        fun s(id: Int, vararg a: Any) = context.getString(id, *a)
        return when (badge) {
            is Badge.Ramadan -> when (val note = badge.note) {
                is RamadanNote.Tonight -> s(R.string.short_night, note.night) to s(R.string.short_tonight_title)
                is RamadanNote.Night -> s(R.string.short_night, note.night) to s(R.string.short_tonight_title)
                RamadanNote.Badr -> s(R.string.short_badr) to null
                RamadanNote.BadrTomorrow -> s(R.string.short_badr) to s(R.string.short_tomorrow_title)
                is RamadanNote.EidTomorrow ->
                    s(R.string.short_eid_fitr) to s(if (note.uncertain) R.string.short_tomorrow_q_title else R.string.short_tomorrow_title)
                else -> s(R.string.short_ramadan_day, badge.day) to null
            }
            is Badge.Today -> shortDay(badge.day, hijri, upcoming = false).let { (text, title) -> text to title }
            is Badge.Tomorrow -> shortDay(badge.day, hijri, upcoming = true).first to
                s(if (badge.uncertain) R.string.short_tomorrow_q_title else R.string.short_tomorrow_title)
            is Badge.Tonight -> shortDay(badge.day, hijri, upcoming = true).first to s(R.string.short_tonight_title)
            is Badge.Reminder -> shortDay(badge.day, hijri, upcoming = true).first to s(R.string.short_in_days_title, badge.inDays)
        }
    }

    /** Forme courte d'un jour spécial et son titre propre (« Fitr » / « Aïd »), sans le moment. */
    private fun shortDay(day: SpecialDay, hijri: HijriDate?, upcoming: Boolean): Pair<String, String?> {
        fun s(id: Int, vararg a: Any) = context.getString(id, *a)
        return when (day) {
            SpecialDay.NEW_YEAR -> {
                // Le nouvel an qui vient : l'année suivante tant qu'on est en Dhou al-hijja.
                val year = hijri?.let { if (upcoming && it.month == HijriDate.DHUL_HIJJA) it.year + 1 else it.year }
                (year?.let { s(R.string.short_new_year, it) } ?: specialDayShort(day)) to s(R.string.short_new_year_title)
            }
            SpecialDay.DHUL_HIJJA_TEN -> withDigits(R.string.short_dhul_hijja_ten) to s(R.string.short_dhul_hijja_title)
            SpecialDay.SHAWWAL_SIX -> withDigits(R.string.short_shawwal_six) to s(R.string.short_shawwal_title)
            SpecialDay.MID_SHABAN -> s(R.string.short_mid_shaban) to null
            SpecialDay.WHITE_DAYS -> s(R.string.short_white_days) to s(R.string.short_white_title)
            SpecialDay.EID_FITR -> s(R.string.short_eid_fitr) to s(R.string.short_eid_title)
            SpecialDay.EID_ADHA -> s(R.string.short_eid_adha) to s(R.string.short_eid_title)
            SpecialDay.ASHURA -> s(R.string.short_ashura) to null
            SpecialDay.ARAFAT -> s(R.string.short_arafat) to null
            SpecialDay.MAWLID -> s(R.string.short_mawlid) to null
            SpecialDay.ISRA_MIRAJ -> s(R.string.short_isra) to null
            SpecialDay.TASHRIQ -> s(R.string.short_tashriq) to null
            SpecialDay.RAMADAN -> s(R.string.short_ramadan) to null
            SpecialDay.MONDAY_FAST -> s(R.string.short_monday) to s(R.string.short_fast_title)
            SpecialDay.THURSDAY_FAST -> s(R.string.short_thursday) to s(R.string.short_fast_title)
            SpecialDay.TASUA -> s(R.string.short_tasua) to null
        }
    }

    /**
     * Après « : », minuscule sauf nom propre (décision du 02/12, Q4) : « Demain : jeûne du lundi », « Demain : jours
     * blancs », mais « Demain : Achoura », « Demain : Aïd al-Fitr ». En anglais, seuls les « white days » sont un nom
     * commun ; les autres sont des noms de fêtes.
     */
    private fun afterColon(day: SpecialDay, name: String): String {
        val common = if (isFrench) {
            day in setOf(SpecialDay.NEW_YEAR, SpecialDay.ARAFAT, SpecialDay.TASHRIQ, SpecialDay.WHITE_DAYS, SpecialDay.MONDAY_FAST, SpecialDay.THURSDAY_FAST)
        } else {
            // Turc, arabe, ourdou : le nom tel quel.
            locale.language == "en" && day == SpecialDay.WHITE_DAYS
        }
        return if (common) name.replaceFirstChar { it.lowercase(locale) } else name
    }

    /** Mois en titre d'un emplacement court (« Dhul-hij. »), décision du 02/12 (BC54). */
    fun hijriMonthTiny(date: HijriDate): String =
        context.resources.getStringArray(R.array.hijri_months_tiny)[date.month - 1].localDigits(locale)

    /**
     * Pastille en une ligne pour l'en-tête de la tuile : en Ramadan, la forme abrégée décidée le 30/11
     * pour une pastille qui déborde, « J16 · demain : Badr », « J26 · ce soir : nuit 27 » (revue du 02/12 : la forme
     * longue était coupée) ; sinon la pastille aux noms courts.
     */
    fun badgeCompact(badge: Badge): String = when (badge) {
        is Badge.Ramadan -> {
            val day = context.getString(R.string.ramadan_day_short, badge.day)
            badge.note?.let { day + context.getString(R.string.badge_separator) + ramadanNote(it, short = true) } ?: day
        }
        else -> badge(badge, short = true)
    }

    private fun ramadanNote(note: RamadanNote, short: Boolean = false): String = when (note) {
        is RamadanNote.Tonight -> context.getString(R.string.ramadan_note_tonight, nightName(note.isNight27, short))
        is RamadanNote.Night -> nightName(note.isNight27, short)
        RamadanNote.LastTenNights -> context.getString(R.string.ramadan_note_last_ten)
        RamadanNote.Badr -> context.getString(if (short) R.string.ramadan_note_badr_short else R.string.ramadan_note_badr)
        RamadanNote.BadrTomorrow -> context.getString(
            R.string.ramadan_note_tomorrow,
            context.getString(if (short) R.string.ramadan_note_badr_short else R.string.ramadan_note_badr),
        )
        is RamadanNote.EidTomorrow -> context.getString(
            if (note.uncertain) R.string.ramadan_note_eid_question else R.string.ramadan_note_eid_tomorrow,
        )
    }

    private fun nightName(isNight27: Boolean, short: Boolean = false) = withDigits(
        when {
            isNight27 && short -> R.string.ramadan_note_night_27_short
            isNight27 -> R.string.ramadan_note_night_27
            else -> R.string.ramadan_note_odd_night
        },
    )

    private companion object {
        const val NBSP = '\u00A0'

        /** Largeur d'une ligne de la pastille longue du cadran et sa police (gen_face.py : 228 px, taille 17). */
        const val FACE_BADGE_WIDTH = 228f

        /** Longueur à partir de laquelle le cadran prend la pastille de deux lignes (gen_face.py). */
        const val FACE_BADGE_TWO_LINES = 28
        val facePaint by lazy { Paint().apply { textSize = 17f; typeface = Typeface.DEFAULT_BOLD } }
    }
}

/**
 * Une heure affichée : [main] (« 5:53 », « ≈ 17:53 ») et, en 12 h, [suffix] (« AM » / « PM »). En texte simple
 * (complications, notifications) : « 5:53 AM », avec une espace insécable ordinaire (U+00A0) : la police du cadran
 * n'a pas l'espace fine U+202F que mettent les versions récentes d'Android (le cadran sépare les deux morceaux
 * sur ce seul caractère).
 */
data class TimeParts(val main: String, val suffix: String?) {
    override fun toString(): String = if (suffix == null) main else main + "\u00A0" + suffix
}
