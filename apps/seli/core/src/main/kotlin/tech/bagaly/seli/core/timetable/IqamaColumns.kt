package tech.bagaly.seli.core.timetable

import tech.bagaly.seli.core.PrayerKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Iqamas écrites sur l'affiche de la mosquée (décision du 24/12/2026), lues par [TimetableReader].
 *
 * Seulement les colonnes **nommées** « Iqama » ou « Jama'a » : sans nom, rien ne dit qu'une colonne à dix minutes de
 * l'adhan est une iqama. L'utilisateur ne corrige pas ces cases une à une : une case qui ne colle pas à ses voisines est
 * laissée vide, jamais devinée.
 */
internal class IqamaColumns(
    /** Colonne → prière dite par l'en-tête (« Iqama Fajr »), ou null si l'en-tête dit seulement « Iqama ». */
    private val named: Map<Int, PrayerKind?>,
    /** Colonne de l'adhan de chaque prière. */
    private val adhans: Map<PrayerKind, Int>,
    /** Colonnes de gauche à droite. */
    leftToRight: List<Int>,
) {
    /** Colonnes dans le sens de lecture de l'affiche : le Fajr avant l'Icha. */
    private val readingOrder: List<Int> = run {
        val fajr = adhans[PrayerKind.FAJR]?.let(leftToRight::indexOf) ?: 0
        val isha = adhans[PrayerKind.ISHA]?.let(leftToRight::indexOf) ?: leftToRight.lastIndex
        if (fajr <= isha) leftToRight else leftToRight.reversed()
    }

    /**
     * Les iqamas de chaque jour. [timeAt] donne l'heure lue dans une colonne un jour donné, comprise comme proche de la
     * prière demandée (affiches sur 12 h) ; [days] : les heures d'adhan déjà lues.
     */
    fun read(
        days: Map<LocalDate, Map<PrayerKind, LocalTime>>,
        timeAt: (column: Int, prayer: PrayerKind, date: LocalDate) -> LocalTime?,
    ): Map<LocalDate, Map<PrayerKind, LocalTime>> {
        val iqamas = sortedMapOf<LocalDate, MutableMap<PrayerKind, LocalTime>>()
        for (column in named.keys) {
            val prayer = prayerOf(column) ?: continue
            val written = days.keys.mapNotNull { date -> timeAt(column, prayer, date)?.let { date to it } }.toMap()
            for ((date, time) in trusted(written, prayer, days)) iqamas.getOrPut(date) { mutableMapOf() }[prayer] = time
        }
        return iqamas
    }

    /** La prière de cette colonne : celle de son nom, sinon celle de la colonne juste avant, si c'est un adhan. */
    private fun prayerOf(column: Int): PrayerKind? {
        val prayer = named[column] ?: run {
            val before = readingOrder.getOrNull(readingOrder.indexOf(column) - 1)
            adhans.entries.firstOrNull { it.value == before }?.key
        }
        return prayer?.takeIf { it.isPrayer && it in adhans }
    }

    /** Les heures sûres d'une colonne ; aucune si trop peu tombent juste après l'adhan (colonne mal comprise). */
    private fun trusted(
        written: Map<LocalDate, LocalTime>,
        prayer: PrayerKind,
        days: Map<LocalDate, Map<PrayerKind, LocalTime>>,
    ): Map<LocalDate, LocalTime> {
        // La Joumou'a a son propre horaire : une iqama du Dhohr écrite un vendredi ne dit rien de sûr.
        val expected = written.filterKeys { prayer != PrayerKind.DHUHR || it.dayOfWeek != DayOfWeek.FRIDAY }
        val afterAdhan = expected.filter { (date, time) ->
            days[date]?.get(prayer)?.let { adhan -> minutesBetween(adhan, time) in DELAY } == true
        }
        if (afterAdhan.size < MIN_DAYS || afterAdhan.size < expected.size * MOSTLY) return emptyMap()
        return afterAdhan.filter { (date, time) -> isSteady(date, time, afterAdhan) }
    }

    /**
     * L'iqama suit l'adhan (une ou deux minutes par jour) ou reste la même des semaines entières : elle est donc proche de
     * celle d'un jour voisin. Un chiffre mal lu (3 et 8, 1 et 7) s'en écarte de cinq minutes ou plus. On regarde à deux
     * jours : le voisin du Dhohr peut être un vendredi, écarté.
     */
    private fun isSteady(date: LocalDate, time: LocalTime, column: Map<LocalDate, LocalTime>): Boolean =
        listOf(-2L, -1L, 1L, 2L).mapNotNull { column[date.plusDays(it)] }
            .any { neighbour -> minutesApart(neighbour, time) <= STEADY }

    private fun minutesApart(a: LocalTime, b: LocalTime): Int = minOf(minutesBetween(a, b), minutesBetween(b, a))

    /** Minutes de [from] à [to], minuit passé s'il le faut (Icha tardive de l'été). */
    private fun minutesBetween(from: LocalTime, to: LocalTime): Int =
        Math.floorMod(to.hour * 60 + to.minute - from.hour * 60 - from.minute, MINUTES_PER_DAY)

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60

        /** De l'adhan à l'iqama, en minutes. Zéro n'en est pas une : la colonne répète l'adhan. */
        val DELAY = 1..90

        /** Écart accepté avec un jour voisin, en minutes. */
        const val STEADY = 3

        /** En dessous, rien ne confirme que la colonne est bien une iqama. */
        const val MIN_DAYS = 5
        const val MOSTLY = 0.8
    }
}
