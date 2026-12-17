package tech.bagaly.seli.core.iqama

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Duration
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Iqama : délai facultatif après l'adhan, par prière (décision du 17/12/2026). */
class IqamaTest {
    private val paris = References.aladhanCity("paris")
    private val sunday = LocalDate.of(2026, 11, 29)
    private fun settings(vararg delays: Pair<PrayerKind, Int>) = SeliSettings(place = paris, iqama = mapOf(*delays))
    private fun iqama(date: LocalDate, kind: PrayerKind, s: SeliSettings) = Iqama.of(SeliDay.times(date, paris, s)!!, kind, s)

    @Test
    fun `aucune par defaut`() = PrayerKind.entries.forEach { assertNull(iqama(sunday, it, SeliSettings(place = paris))) }

    @Test
    fun `le delai de la priere reglee seulement`() {
        val s = settings(PrayerKind.ASR to 10)
        val asr = SeliDay.times(sunday, paris, s)!![PrayerKind.ASR].instant
        assertEquals(Duration.ofMinutes(10), Duration.between(asr, iqama(sunday, PrayerKind.ASR, s)!!.instant))
        assertNull(iqama(sunday, PrayerKind.ISHA, s))
    }

    @Test
    fun `ni Chourouq, ni Joumou'a`() {
        val s = settings(PrayerKind.SUNRISE to 10, PrayerKind.DHUHR to 15)
        assertNull(iqama(sunday, PrayerKind.SUNRISE, s))
        assertNull(iqama(LocalDate.of(2026, 12, 4), PrayerKind.DHUHR, s), "vendredi")
        assertEquals(15 * 60L, iqama(sunday, PrayerKind.DHUHR, s)!!.instant.epochSecond - SeliDay.times(sunday, paris, s)!![PrayerKind.DHUHR].instant.epochSecond)
    }

    @Test
    fun `valeur hors bornes ramenee dans les bornes`() {
        assertEquals(60, settings(PrayerKind.ISHA to 500).iqamaMinutes(PrayerKind.ISHA))
        assertEquals(0, settings(PrayerKind.ISHA to -5).iqamaMinutes(PrayerKind.ISHA))
    }
}
