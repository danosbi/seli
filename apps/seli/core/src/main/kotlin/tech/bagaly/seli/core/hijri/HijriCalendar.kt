package tech.bagaly.seli.core.hijri

import java.time.DateTimeException
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** Date hégirienne (mois 1 = Mouharram … 9 = Ramadan … 12 = Dhou al-hijja). */
data class HijriDate(val year: Int, val month: Int, val day: Int) {
    companion object {
        const val MUHARRAM = 1
        const val SHABAN = 8
        const val RAMADAN = 9
        const val SHAWWAL = 10
        const val DHUL_HIJJA = 12
    }
}

/**
 * Calendrier hégirien Umm al-Qura (`java.time.chrono.HijrahDate`), avec le décalage de l'utilisateur.
 *
 * - Décalage de −2 à +2 jours (cahier 6.1) ; les valeurs hors bornes sont ramenées dans les bornes.
 * - La table Umm al-Qura de Java couvre 1300–1600 AH (1882–2174) : au-delà, `HijrahDate` lève une
 *   `DateTimeException` ; on renvoie alors `null` et l'appli masque la date (cahier 18.3).
 * - Le jour hégirien commence au Maghrib : [at] prend la date du lendemain après le Maghrib.
 */
object HijriCalendar {

    val OFFSET_RANGE = -2..2

    /** Date hégirienne qui couvre la journée (du lever au coucher du soleil) de [date]. */
    fun of(date: LocalDate, offsetDays: Int = 0): HijriDate? = try {
        val h = HijrahDate.from(date.plusDays(offsetDays.coerceIn(OFFSET_RANGE).toLong()))
        HijriDate(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH))
    } catch (_: DateTimeException) {
        null
    }

    /** Date hégirienne en cours : celle du lendemain une fois le Maghrib passé. */
    fun at(date: LocalDate, afterMaghrib: Boolean, offsetDays: Int = 0): HijriDate? =
        of(if (afterMaghrib) date.plusDays(1) else date, offsetDays)

    /** Date grégorienne du jour hégirien donné (sans décalage), ou null hors de la table. */
    fun toGregorian(hijri: HijriDate): LocalDate? = try {
        LocalDate.from(HijrahDate.of(hijri.year, hijri.month, hijri.day))
    } catch (_: DateTimeException) {
        null
    }
}
