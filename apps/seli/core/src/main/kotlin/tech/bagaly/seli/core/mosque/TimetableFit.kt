package tech.bagaly.seli.core.mosque

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month

/**
 * Calage du calcul sur un calendrier de mosquée importé (décision de Daouda du 14/12/2026) : les jours du calendrier
 * sont suivis tels quels ; pour les autres (mois non importés, année suivante), Seli propose le calcul qui retrouve
 * ce calendrier ([MosqueFit]), appliqué seulement si l'utilisateur le veut.
 *
 * - Jours du Ramadan écartés : certaines mosquées y décalent leurs horaires (Icha retardé pour les tarawih, Fajr
 *   avancé par précaution). Un calendrier du Ramadan seul sert quand même, avec une mise en garde.
 * - Fajr et Icha : un angle et un écart fixe ne se distinguent qu'entre l'été et l'hiver ; sans un mois près de
 *   juin et un près de décembre, Seli demande d'ajouter le mois qui manque.
 */
object TimetableFit {

    /** Jours donnés au calage, au plus : assez pour toute l'année, calcul rapide sur le téléphone. */
    const val MAX_DAYS = 24

    /**
     * @param days jours donnés au calage (complets, répartis sur la période) ;
     * @param ramadanOnly le calendrier n'a que des jours du Ramadan (ou ses abords) ;
     * @param missing mois à ajouter pour un Fajr et un Icha justes toute l'année (juin, décembre), vide sinon.
     */
    data class Plan(val days: List<MosqueDay>, val ramadanOnly: Boolean, val missing: List<Month>)

    /** Les jours à caler, pris dans [timetable] ; null s'il n'a aucun jour complet (cinq prières). */
    fun plan(timetable: Map<LocalDate, Map<PrayerKind, LocalTime>>): Plan? {
        val complete = timetable.filterValues { t -> PrayerKind.entries.filter { it.isPrayer }.all { it in t } }.toSortedMap()
        if (complete.isEmpty()) return null
        val (ramadan, others) = complete.keys.partition(::nearRamadan)
        val chosen = others.ifEmpty { ramadan }
        val step = (chosen.size + MAX_DAYS - 1) / MAX_DAYS
        val days = chosen.filterIndexed { i, _ -> i % step == 0 }.map { MosqueDay(it, complete.getValue(it)) }
        val months = chosen.map { it.month }.toSet()
        val missing = listOfNotNull(
            Month.JUNE.takeIf { months.none { it in Month.MAY..Month.JULY } },
            Month.DECEMBER.takeIf { months.none { it == Month.NOVEMBER || it == Month.DECEMBER || it == Month.JANUARY } },
        )
        return Plan(days, ramadanOnly = others.isEmpty(), missing = missing)
    }

    /** Jour du Ramadan, à un jour près : le début observé peut différer du calendrier Umm al-Qura. */
    private fun nearRamadan(date: LocalDate): Boolean =
        (-1..1).any { HijriCalendar.of(date.plusDays(it.toLong()))?.month == HijriDate.RAMADAN }
}
