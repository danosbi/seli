package tech.bagaly.seli.phone

import android.content.Context
import android.text.format.DateFormat
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.mosque.FitWarning
import tech.bagaly.seli.core.mosque.MosqueFitResult
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import tech.bagaly.seli.core.text.Languages
import tech.bagaly.seli.core.text.localDigits
import tech.bagaly.seli.core.text.signed
import java.text.NumberFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Textes de l'appli compagnon, avec les mêmes noms et les mêmes formes que sur la montre (glossaire). Les chaînes
 * communes aux deux applis sont identiques (test PhoneStringsTest).
 */
class PhoneLabels(private val context: Context) {

    private val configured: Locale get() = context.resources.configuration.locales[0]

    /** Langue des dates : celle des textes affichés (français par défaut). */
    val locale: Locale get() = if (Languages.isSupported(configured)) configured else Locale.FRANCE

    /** Noms de villes en français (« Le Caire ») seulement avec les textes français. */
    val isFrench: Boolean get() = locale.language == "fr"

    /** Un nombre seul, avec les chiffres de la langue. */
    fun number(n: Int): String = n.toString().localDigits(locale)

    private fun s(id: Int, vararg args: Any): String = context.getString(id, *args)

    fun is24Hour(): Boolean = DateFormat.is24HourFormat(context)

    fun prayer(kind: PrayerKind, friday: Boolean = false): String = s(
        when (kind) {
            PrayerKind.FAJR -> R.string.prayer_fajr
            PrayerKind.SUNRISE -> R.string.prayer_sunrise
            PrayerKind.DHUHR -> if (friday) R.string.prayer_jumuah else R.string.prayer_dhuhr
            PrayerKind.ASR -> R.string.prayer_asr
            PrayerKind.MAGHRIB -> R.string.prayer_maghrib
            PrayerKind.ISHA -> R.string.prayer_isha
        },
    )

    /** Heure du lieu, en 12 ou 24 h comme le téléphone ; « ≈ » devant une heure estimée. */
    fun time(time: PrayerTime, zone: ZoneId): String {
        val clock = clock(time.instant.atZone(zone).toLocalTime())
        return if (time.approximate) s(R.string.approx_prefix, clock) else clock
    }

    fun clock(time: LocalTime): String {
        val pattern = if (is24Hour()) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, if (is24Hour()) locale else Locale.US).localDigits(locale).format(time)
    }

    /** Heure courte pour un tableau : sans AM/PM en 12 h (« 5:42 »), qui ne tenait pas dans une case. */
    fun short(time: LocalTime): String =
        DateTimeFormatter.ofPattern(if (is24Hour()) "HH:mm" else "h:mm", Locale.US).localDigits(locale).format(time)

    /** Arrondi à la minute supérieure, comme sur la montre. */
    fun duration(d: Duration): String {
        val minutes = ((d.seconds + 59) / 60).coerceAtLeast(0)
        return if (minutes >= 60) s(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
        else s(R.string.duration_minutes, minutes)
    }

    fun longDate(date: LocalDate): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).localDigits(locale).format(date)
            .replaceFirstChar { it.titlecase(locale) }

    /**
     * Date dans une phrase (« du jeudi 1er janvier au… ») : sans majuscule, et « 1er » en français (revue du 12/12).
     */
    fun inlineDate(date: LocalDate): String {
        val text = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).localDigits(locale).format(date)
        if (locale.language != "fr") return text
        return text.replaceFirstChar { it.lowercase(locale) }.replace(Regex("""(?<!\d)1(?=\s)"""), "1er")
    }

    fun dayMonthYear(date: LocalDate): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMMy"), locale).localDigits(locale).format(date)

    fun dayMonth(date: LocalDate): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale).localDigits(locale).format(date)

    fun monthYear(month: YearMonth): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMy"), locale).localDigits(locale).format(month.atDay(1))
            .replaceFirstChar { it.titlecase(locale) }

    fun methodName(method: Method): String = s(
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
    ).localDigits(locale)

    /** « Fajr 18° · Icha 17° », calculé depuis les paramètres réels de la méthode (comme la montre). */
    fun methodDetail(method: Method, customFajr: Double, customIsha: Double): String {
        if (method == Method.MOONSIGHTING) return s(R.string.method_moonsighting_detail).localDigits(locale)
        val p = method.baseParameters(customFajr, customIsha)
        val n = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
        return if (p.ishaInterval > 0) s(R.string.method_angle_interval, n.format(p.fajrAngle), p.ishaInterval)
        else s(R.string.method_angles, n.format(p.fajrAngle), n.format(p.ishaAngle))
    }

    fun angle(value: Double): String =
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value) + "°"

    fun asr(school: AsrSchool): String = s(if (school == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.asr_standard)

    fun highLatitude(mode: HighLatitudeMode): String = s(
        when (mode) {
            HighLatitudeMode.AUTO -> R.string.hl_auto
            HighLatitudeMode.MIDDLE_OF_NIGHT -> R.string.hl_middle
            HighLatitudeMode.SEVENTH_OF_NIGHT -> R.string.hl_seventh
            HighLatitudeMode.TWILIGHT_ANGLE -> R.string.hl_angle
        },
    )

    fun ramadan(mode: RamadanMode): String = s(if (mode == RamadanMode.OFF) R.string.ramadan_off else R.string.ramadan_auto)

    fun specialDays(setting: SpecialDaysSetting): String = s(
        when (setting) {
            SpecialDaysSetting.MAIN -> R.string.special_main
            SpecialDaysSetting.ALL -> R.string.special_all
            SpecialDaysSetting.NONE -> R.string.special_none
        },
    )

    fun imsak(minutes: Int): String = if (minutes == 0) s(R.string.imsak_zero) else s(R.string.imsak_value, minutes)

    fun hijriOffset(days: Int): String = if (days == 0) s(R.string.offset_none) else s(R.string.offset_value, signed(days, locale))

    /** « Fajr −4, Dhohr +5 » dans l'ordre de la journée, comme la montre ; vide sans ajustement. */
    fun adjustSummary(adjustments: Map<PrayerKind, Int>): String = adjustments.filterValues { it != 0 }.toSortedMap()
        .entries.joinToString(s(R.string.list_separator)) { (kind, minutes) -> prayer(kind) + " " + signed(minutes, locale) }

    /** Les délais d'iqama réglés, en une ligne (« Aucune » sinon), comme sur la montre. */
    fun iqamaSummary(settings: SeliSettings): String =
        adjustSummary(tech.bagaly.seli.core.iqama.Iqama.KINDS.associateWith { settings.iqamaMinutes(it) }).ifEmpty { s(R.string.iqama_none) }

    fun reminderAdvance(minutes: Int): String = if (minutes == 0) s(R.string.adjust_none) else s(R.string.jumuah_before, minutes)

    /** Rappel de la Joumou'a : « À l'heure », ou « Comme les autres prières » si elles ont un rappel en avance. */
    fun jumuahAdvance(minutes: Int, settings: SeliSettings): String = when {
        minutes > 0 -> s(R.string.jumuah_before, minutes)
        settings.safeReminderAdvance > 0 -> s(R.string.jumuah_like_others)
        else -> s(R.string.jumuah_at_time)
    }

    /** Ajustements et intervalles fixes en une ligne (« Aucun » sinon). */
    fun adjustLine(settings: SeliSettings): String {
        val c = settings.calc
        val parts = listOfNotNull(
            c.fajrBeforeSunrise?.let { s(R.string.mosque_fajr_interval, it) },
            c.ishaAfterMaghrib?.let { s(R.string.mosque_isha_interval, it) },
            adjustSummary(c.adjustments).takeIf { it.isNotEmpty() },
        )
        return if (parts.isEmpty()) s(R.string.adjust_none) else parts.joinToString(" · ")
    }

    fun reminders(settings: SeliSettings): String = when {
        !settings.remindersEnabled -> s(R.string.reminders_off)
        settings.reminderKinds.containsAll(SeliSettings.DEFAULT_REMINDERS) -> s(R.string.reminders_all)
        settings.reminderKinds.isEmpty() -> s(R.string.reminders_none_selected)
        else -> PrayerKind.entries.filter { it in settings.reminderKinds }.joinToString(s(R.string.list_separator)) { prayer(it) }
    }

    /** Le réglage de la Joumou'a en une ligne : « Comme le Dhohr », « 13:00, rappel 30 min avant ». */
    fun jumuah(settings: SeliSettings): String {
        val time = settings.jumuah?.let { clock(it.time) } ?: s(R.string.jumuah_like_dhuhr)
        val advance = settings.safeJumuahAdvance
        return if (advance == 0) time else s(R.string.jumuah_summary, time, s(R.string.jumuah_before, advance))
    }

    /** La méthode trouvée, ou « Personnalisée · Fajr 16° · Icha 15° ». */
    fun methodLabel(r: MosqueFitResult): String {
        val c = r.settings
        return if (c.method == Method.CUSTOM) methodName(Method.CUSTOM) + " · " + methodDetail(Method.CUSTOM, c.customFajrAngle, c.customIshaAngle)
        else methodName(c.method)
    }

    /** Ce que le calage règle, en plus de la méthode (mêmes lignes que sur la montre). */
    fun resultLines(r: MosqueFitResult): List<String> {
        val c = r.settings
        return listOfNotNull(
            s(R.string.mosque_asr, asr(c.asr)),
            c.fajrBeforeSunrise?.let { s(R.string.mosque_fajr_interval, it) },
            c.ishaAfterMaghrib?.let { s(R.string.mosque_isha_interval, it) },
            adjustSummary(c.adjustments).takeIf { it.isNotEmpty() }?.let { s(R.string.mosque_adjust, it) },
        )
    }

    fun gap(r: MosqueFitResult): String = if (r.maxGap == 0) s(R.string.mosque_gap_none) else s(R.string.mosque_gap, r.maxGap)

    fun warning(w: FitWarning): String = when (w) {
        is FitWarning.SunriseGap -> s(R.string.mosque_warn_sunrise, w.minutes)
        is FitWarning.LikelyIqama -> s(R.string.mosque_warn_iqama, prayer(w.prayer), w.minutes)
        is FitWarning.PoorFit -> s(R.string.mosque_warn_poor, w.minutes)
    }

    /** Une heure réglée, pour un fuseau sans importance (affichage d'une heure locale). */
    fun clockOf(time: LocalTime): String = time(PrayerTime(LocalDate.of(2000, 1, 1).atTime(time).toInstant(ZoneOffset.UTC)), ZoneOffset.UTC)
}
