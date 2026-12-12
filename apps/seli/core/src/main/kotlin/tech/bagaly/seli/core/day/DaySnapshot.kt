package tech.bagaly.seli.core.day

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.jumuah.Jumuah
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.BadgeRule
import tech.bagaly.seli.core.special.DayPhase
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Un horaire daté. Le vendredi, le Dhohr s'appelle « Joumou'a » ([isJumuah]). */
data class TimedEvent(val kind: PrayerKind, val time: PrayerTime, val date: LocalDate) {
    val instant: Instant get() = time.instant
    val isJumuah: Boolean get() = kind == PrayerKind.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY
}

/**
 * Contenu Ramadan (cahier 6.2) pour le jeûne en cours ou à venir.
 * Imsak = Fajr − marge de précaution (0 à 20 min) ; le jeûne commence au Fajr ; Iftar = Maghrib.
 */
data class RamadanInfo(
    val dayNumber: Int,
    val imsak: Instant,
    val fajr: Instant,
    val iftar: Instant,
    val imsakMinutes: Int,
    /** Vrai de l'imsak à l'iftar (« Iftar dans … ») ; faux de l'iftar à l'imsak (« Imsak dans … »). */
    val iftarIsNext: Boolean,
    /** Le dernier Maghrib passé : point de départ de l'anneau quand l'imsak est le prochain moment. */
    val previousIftar: Instant,
    /** Vrai si l'heure du Fajr (donc de l'imsak) est estimée (haute latitude). */
    val fajrApproximate: Boolean = false,
    /** Faux le dernier jour du mois : le lendemain est l'Aïd, il n'y a pas d'imsak. */
    val fastsTomorrow: Boolean = true,
    /** Horaires du jour de jeûne en cours ou à venir, et du jour qui le suit (imsak suivant, Icha du dernier jour). */
    val fastDay: PrayerDay? = null,
    val afterFast: PrayerDay? = null,
)

/** Le modèle « journée » : tout ce qu'affichent les surfaces à un instant donné. */
data class DaySnapshot(
    val now: Instant,
    val place: Place,
    /** Date civile locale du lieu. */
    val date: LocalDate,
    val phase: DayPhase,
    val today: PrayerDay,
    /** Horaires du lendemain ; ceux du jour si le lendemain n'en a pas ([tomorrowKnown] faux, veille de nuit polaire). */
    val tomorrow: PrayerDay,
    val previous: TimedEvent,
    val next: TimedEvent,
    /** La prière d'après la prochaine (colonne de droite du cadran, complication « Prière suivante »). */
    val following: TimedEvent,
    /** Date hégirienne en cours (change au Maghrib), null hors de la table Umm al-Qura. */
    val hijri: HijriDate?,
    val ramadan: RamadanInfo?,
    val badge: Badge?,
    /** Horaires de la veille (null au bord de la nuit polaire). */
    val yesterday: PrayerDay? = null,
    /** Faux la veille d'une nuit polaire ou du soleil de minuit : pas d'horaires le lendemain. */
    val tomorrowKnown: Boolean = true,
) {
    /**
     * Après l'Icha, la liste des horaires (écran Aujourd'hui, tuile) montre ceux du lendemain, sous le titre
     * « Demain » (décision du 01/12, Q3) : la journée est finie, la prochaine prière est le Fajr de demain.
     */
    val showsTomorrow: Boolean get() = tomorrowKnown && now >= today[PrayerKind.ISHA].instant

    /**
     * Les six horaires à lister : ceux du jour, ceux du lendemain après l'Icha, ou ceux de la veille tant que son Icha
     * (après minuit : Paris en 15° fin juin, 00:23) n'est pas passée (revue du 02/12).
     */
    val listed: PrayerDay get() = when {
        yesterday != null && next.date == yesterday.date -> yesterday
        showsTomorrow -> tomorrow
        else -> today
    }
}

object SeliDay {

    /**
     * Les six horaires d'une date, tels que les montre Seli : calendrier de la mosquée s'il couvre ce jour, puis heure
     * de la Joumou'a réglée ; null au pôle.
     */
    fun times(date: LocalDate, place: Place, settings: SeliSettings): PrayerDay? = PrayerCalculator.compute(
        date, place, settings.calc,
        // L'Icha d'un jour appartient au jour hégirien suivant (qui commence au Maghrib).
        ramadanNight = settings.hijriOf(date.plusDays(1))?.month == HijriDate.RAMADAN,
    )?.let { day -> settings.timetable?.applyTo(day, place) ?: day }
        ?.let { Jumuah.applyTo(it, place, settings) }

    /** null si le lieu n'est pas défini ou si le soleil ne se lève/couche pas (cercle polaire). */
    fun snapshot(now: Instant, settings: SeliSettings): DaySnapshot? {
        val place = settings.place ?: return null
        val hijriOf: (LocalDate) -> HijriDate? = settings::hijriOf

        fun day(date: LocalDate): PrayerDay? = times(date, place, settings)

        val date = now.atZone(place.zoneId).toLocalDate()
        // La veille et le surlendemain peuvent manquer (bord du soleil de minuit, Tromsø) sans empêcher la journée.
        val yesterday = day(date.minusDays(1))
        val today = day(date) ?: return null
        // Veille d'une nuit polaire (Tromsø, 26 novembre) : la journée garde ses horaires (revue du 02/12).
        val tomorrowOrNull = day(date.plusDays(1))
        val tomorrow = tomorrowOrNull ?: today
        val dayAfter = day(date.plusDays(2))

        // Au-delà de 60° l'été (Reykjavik, Fairbanks), le Maghrib de la veille tombe après minuit : tant qu'il n'est pas
        // passé, c'est encore la journée de la veille pour la date hégirienne, la pastille et le jeûne (décision du
        // 02/12 : la date hégirienne basculait jusqu'à 44 min trop tôt). Les listes gardent la date civile.
        val lateDay = yesterday != null && now < yesterday[PrayerKind.MAGHRIB].instant &&
            yesterday[PrayerKind.MAGHRIB].instant.atZone(place.zoneId).toLocalDate() == date
        val dDate = if (lateDay) date.minusDays(1) else date
        val dToday = if (lateDay) yesterday!! else today
        val dTomorrow = if (lateDay) today else tomorrow
        val dYesterday = if (lateDay) day(date.minusDays(2)) else yesterday
        val dTomorrowKnown = lateDay || tomorrowOrNull != null

        val phase = when {
            lateDay -> DayPhase.DAY
            now < today[PrayerKind.FAJR].instant -> DayPhase.NIGHT_BEFORE_FAJR
            now < today[PrayerKind.MAGHRIB].instant -> DayPhase.DAY
            else -> DayPhase.EVENING
        }

        val events = listOfNotNull(yesterday, today, tomorrowOrNull, tomorrowOrNull?.let { dayAfter }).flatMap { d ->
            PrayerKind.entries.map { TimedEvent(it, d[it], d.date) }
        }.sortedBy { it.instant }
        val nextIndex = events.indexOfFirst { it.instant > now }
        if (nextIndex < 1 || nextIndex + 1 >= events.size) return null

        val hijri = settings.hijriAt(dDate, afterMaghrib = phase == DayPhase.EVENING)

        val ramadan = if (settings.ramadanMode == RamadanMode.AUTO && hijri?.month == HijriDate.RAMADAN &&
            (dTomorrowKnown || phase != DayPhase.EVENING)
        ) {
            val fastDay = if (phase == DayPhase.EVENING) dTomorrow else dToday
            val afterFast = if (phase == DayPhase.EVENING) day(dDate.plusDays(2)) else dTomorrow
            val fast = hijriOf(dDate)
            val margin = settings.safeImsakMinutes
            val fajr = fastDay[PrayerKind.FAJR].instant
            val imsak = fajr.minusSeconds(margin * 60L)
            val iftar = fastDay[PrayerKind.MAGHRIB].instant
            val lastIftar = if (phase == DayPhase.EVENING || dYesterday == null) {
                dToday[PrayerKind.MAGHRIB].instant.let { if (phase == DayPhase.EVENING) it else it.minusSeconds(86_400) }
            } else {
                dYesterday[PrayerKind.MAGHRIB].instant
            }
            RamadanInfo(
                dayNumber = if (fast?.month == HijriDate.RAMADAN) fast.day else 1,
                imsak = imsak,
                fajr = fajr,
                iftar = iftar,
                imsakMinutes = margin,
                iftarIsNext = now >= imsak && now < iftar,
                previousIftar = lastIftar,
                fajrApproximate = fastDay[PrayerKind.FAJR].approximate,
                fastsTomorrow = hijriOf(fastDay.date.plusDays(1))?.month == HijriDate.RAMADAN,
                fastDay = fastDay,
                afterFast = afterFast,
            )
        } else {
            null
        }

        val badge = BadgeRule.compute(
            date = dDate,
            phase = phase,
            setting = settings.specialDays,
            hijriOf = hijriOf,
            meccaHijriOf = if (settings.arafatFollowsMecca) ({ HijriCalendar.of(it, 0) }) else null,
            mondayThursdayFast = settings.mondayThursdayFast,
            observed = settings.observedMonthStarts,
        )

        return DaySnapshot(
            now = now,
            place = place,
            date = date,
            phase = phase,
            today = today,
            tomorrow = tomorrow,
            previous = events[nextIndex - 1],
            next = events[nextIndex],
            following = events[nextIndex + 1],
            hijri = hijri,
            ramadan = ramadan,
            badge = badge,
            yesterday = yesterday,
            tomorrowKnown = tomorrowOrNull != null,
        )
    }
}
