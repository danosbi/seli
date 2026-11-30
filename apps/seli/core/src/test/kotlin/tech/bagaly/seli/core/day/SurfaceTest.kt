package tech.bagaly.seli.core.day

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Contenu des complications : prochaine prière, ou imsak / iftar en Ramadan (cahier 2, 6.2, 12.1 D). */
class SurfaceTest {

    private val paris = References.aladhanCity("paris")
    private val bamako = References.aladhanCity("bamako")

    private fun at(place: Place, iso: String): Instant = ZonedDateTime.of(LocalDateTime.parse(iso), place.zoneId).toInstant()

    private fun surface(place: Place, iso: String, settings: SeliSettings = SeliSettings()): Pair<DaySnapshot, Surface> {
        val s = SeliDay.snapshot(at(place, iso), settings.copy(place = place))!!
        return s to Surface.of(s)
    }

    private fun Moment.kind(): PrayerKind = assertIs<Moment.Prayer>(this).event.kind

    @Test
    fun `hors Ramadan - prochaine prière, la suivante, anneau depuis la precedente`() {
        val (s, f) = surface(paris, "2026-11-29T15:30")
        assertEquals(PrayerKind.MAGHRIB, f.primary.kind())
        assertEquals(PrayerKind.ISHA, f.secondary.kind())
        assertEquals(s.previous.instant, f.since)
        val mid = Instant.ofEpochMilli((f.since.toEpochMilli() + f.primary.instant.toEpochMilli()) / 2)
        assertEquals(0.5f, f.progress(mid), 0.001f)
        assertEquals(0f, f.progress(f.since.minusSeconds(60)))
        assertEquals(1f, f.progress(f.primary.instant.plusSeconds(60)))
    }

    @Test
    fun `Ramadan le jour - Iftar, puis l'imsak de demain - anneau depuis l'imsak`() {
        val (s, f) = surface(bamako, "2027-02-20T12:00")
        val r = s.ramadan!!
        assertEquals(Moment.Iftar(r.iftar), f.primary)
        assertEquals(r.imsak, f.since)
        val next = assertIs<Moment.Imsak>(f.secondary)
        assertEquals(LocalDate.of(2027, 2, 21), next.instant.atZone(bamako.zoneId).toLocalDate())
        assertEquals(s.tomorrow[PrayerKind.FAJR].instant.minusSeconds(600), next.instant)
    }

    @Test
    fun `Ramadan le soir - Imsak de demain, puis l'iftar de demain - anneau depuis l'iftar`() {
        val (s, f) = surface(bamako, "2027-02-20T21:00")
        val imsak = assertIs<Moment.Imsak>(f.primary)
        assertEquals(10, imsak.minutes)
        assertEquals(s.today[PrayerKind.MAGHRIB].instant, f.since)
        val iftar = assertIs<Moment.Iftar>(f.secondary)
        assertEquals(LocalDate.of(2027, 2, 21), iftar.instant.atZone(bamako.zoneId).toLocalDate())
    }

    @Test
    fun `Ramadan - entre l'imsak et le Fajr, le prochain moment est le Fajr (on peut encore manger)`() {
        val day = SeliDay.snapshot(at(bamako, "2027-02-20T12:00"), SeliSettings(place = bamako))!!
        val betweenImsakAndFajr = day.today[PrayerKind.FAJR].instant.minusSeconds(300)
        val s = SeliDay.snapshot(betweenImsakAndFajr, SeliSettings(place = bamako))!!
        val f = Surface.of(s)
        assertEquals(PrayerKind.FAJR, f.primary.kind())
        assertIs<Moment.Iftar>(f.secondary)
        // Au Fajr : « Iftar dans … ».
        assertIs<Moment.Iftar>(Surface.of(SeliDay.snapshot(day.today[PrayerKind.FAJR].instant, SeliSettings(place = bamako))!!).primary)
        val beforeImsak = Surface.of(SeliDay.snapshot(day.today[PrayerKind.FAJR].instant.minusSeconds(900), SeliSettings(place = bamako))!!)
        assertIs<Moment.Imsak>(beforeImsak.primary)
        // L'anneau part de l'iftar de la veille.
        assertEquals(LocalDate.of(2027, 2, 19), beforeImsak.since.atZone(bamako.zoneId).toLocalDate())
    }

    @Test
    fun `dernier jour du Ramadan - apres l'iftar vient l'Icha, pas d'imsak le jour de l'Aid`() {
        val (s, f) = surface(bamako, "2027-03-08T12:00") // 29 Ramadan 1448, 1 Chawwal le 9 mars
        assertIs<Moment.Iftar>(f.primary)
        assertEquals(PrayerKind.ISHA, f.secondary.kind())
        assertEquals(s.today[PrayerKind.ISHA].instant, f.secondary.instant)
    }

    @Test
    fun `mode Ramadan desactive - les prieres comme d'habitude`() {
        val (_, f) = surface(bamako, "2027-02-20T12:00", SeliSettings(ramadanMode = RamadanMode.OFF))
        assertTrue(f.primary is Moment.Prayer)
    }
}
