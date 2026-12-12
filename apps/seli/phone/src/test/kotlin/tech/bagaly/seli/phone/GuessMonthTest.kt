package tech.bagaly.seli.phone

import org.junit.jupiter.api.Test
import tech.bagaly.seli.phone.scan.ScanViewModel
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import kotlin.test.assertEquals

/** Mois proposé pour une page lue : toujours modifiable, mais juste dans les cas courants. */
class GuessMonthTest {
    private val today = LocalDate.of(2026, 12, 12)

    @Test
    fun `mois ecrit sur l'affiche - le plus proche a venir`() {
        assertEquals(YearMonth.of(2027, 1), ScanViewModel.guessMonth(Month.JANUARY, null, today))
        assertEquals(YearMonth.of(2026, 12), ScanViewModel.guessMonth(Month.DECEMBER, null, today))
        // Le mois écoulé (affiche de novembre photographiée en décembre) reste dans l'année.
        assertEquals(YearMonth.of(2026, 11), ScanViewModel.guessMonth(Month.NOVEMBER, null, today))
    }

    @Test
    fun `pages suivantes - a la suite de la precedente`() {
        assertEquals(YearMonth.of(2027, 2), ScanViewModel.guessMonth(null, YearMonth.of(2027, 1), today))
        assertEquals(YearMonth.of(2027, 2), ScanViewModel.guessMonth(Month.FEBRUARY, YearMonth.of(2027, 1), today))
        assertEquals(YearMonth.of(2028, 1), ScanViewModel.guessMonth(Month.JANUARY, YearMonth.of(2027, 12), today))
        // Même mois photographié deux fois : pas d'année sautée.
        assertEquals(YearMonth.of(2027, 3), ScanViewModel.guessMonth(Month.MARCH, YearMonth.of(2027, 3), today))
    }

    @Test
    fun `rien d'ecrit - le mois en cours`() {
        assertEquals(YearMonth.of(2026, 12), ScanViewModel.guessMonth(null, null, today))
    }
}
