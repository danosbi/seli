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
        const val DHUL_QIDA = 11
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

    /**
     * Date hégirienne avec les débuts de mois **observés** localement ([observed] : « 1448-9 » → jour civil du
     * 1 Ramadan 1448), donnés par la question de la veille (cahier 6.1). Entre deux débuts observés qui se
     * suivent, le jour se compte depuis le premier : un mois peut ainsi avoir 30 jours même si Umm al-Qura lui en
     * donne 29 (« l'Aïd est après-demain »). Ailleurs, le calcul avec le décalage.
     */
    fun of(date: LocalDate, offsetDays: Int, observed: Map<String, LocalDate>): HijriDate? {
        // Clés illisibles (réglages abîmés) écartées ; s'il n'en reste aucune, le calcul (revue du 01/12, BC4).
        val starts = observed.mapNotNull { (key, start) -> parseKey(key)?.let { it to start } }.sortedBy { it.second }
        if (starts.isNotEmpty()) {
            for (i in 0 until starts.size - 1) {
                val (month, start) = starts[i]
                val (next, nextStart) = starts[i + 1]
                val consecutive = (next.first == month.first && next.second == month.second + 1) ||
                    (month.second == 12 && next.second == 1 && next.first == month.first + 1)
                val length = java.time.temporal.ChronoUnit.DAYS.between(start, nextStart)
                if (consecutive && length in 29..30 && !date.isBefore(start) && date.isBefore(nextStart)) {
                    return HijriDate(month.first, month.second, (java.time.temporal.ChronoUnit.DAYS.between(start, date) + 1).toInt())
                }
            }
            // Dernier début observé, sans mois suivant observé : on compte depuis lui (le décalage, borné à
            // −2…+2, peut ne pas suffire à l'aligner — revue QA du 30/11). Jours 1 à 29 sûrs ; le 30e seulement si
            // le calcul dit encore ce mois-là ; au-delà, le calcul.
            val (month, start) = starts.last()
            val k = java.time.temporal.ChronoUnit.DAYS.between(start, date)
            if (k in 0..28) return HijriDate(month.first, month.second, (k + 1).toInt())
            if (k == 29L) {
                val computed = of(date, offsetDays)
                if (computed == null || (computed.year == month.first && computed.month == month.second)) {
                    return HijriDate(month.first, month.second, 30)
                }
            }
        }
        return of(date, offsetDays)
    }

    /** « 1448-9 » → (1448, 9). */
    fun key(year: Int, month: Int): String = "$year-$month"

    private fun parseKey(key: String): Pair<Int, Int>? =
        key.split("-").takeIf { it.size == 2 }?.let { (y, m) -> y.toIntOrNull()?.let { yy -> m.toIntOrNull()?.let { yy to it } } }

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
