package tech.bagaly.seli.core.day

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Créneaux des complications et de la tuile (cahier 7 et 18.2 : timeline, aucun réveil à chaque prière). */
class TimelineTest {

    private val paris = References.aladhanCity("paris")
    private val bamako = References.aladhanCity("bamako")

    private fun at(place: Place, iso: String): Instant = ZonedDateTime.of(LocalDateTime.parse(iso), place.zoneId).toInstant()

    /** Ce que voit l'utilisateur, sans l'instant exact. */
    private fun shown(s: DaySnapshot) = listOf(s.date, s.phase, s.previous, s.next, s.following, s.hijri, s.badge, Surface.of(s).primary, Surface.of(s).secondary)

    private fun checkSegments(place: Place, iso: String, settings: SeliSettings) {
        val now = at(place, iso)
        val all = SeliTimeline.segments(now, settings.copy(place = place))
        assertEquals(now, all.first().start)
        assertEquals(now.plus(SeliTimeline.DEFAULT_HORIZON), all.last().end)
        all.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start, "créneaux contigus") }
        // Le contenu ne change pas à l'intérieur d'un créneau : on compare au milieu et juste avant la fin.
        for (seg in all) {
            val mid = Instant.ofEpochMilli((seg.start.toEpochMilli() + seg.end.toEpochMilli()) / 2)
            val last = seg.end.minusMillis(1)
            for (t in listOf(mid, last)) {
                val s = assertNotNull(SeliDay.snapshot(t, settings.copy(place = place)))
                assertEquals(shown(seg.snapshot), shown(s), "créneau ${seg.start} → ${seg.end}, à $t")
            }
        }
    }

    @Test
    fun `Paris, jour ordinaire - creneaux contigus et contenu constant`() =
        checkSegments(paris, "2026-11-29T15:30", SeliSettings())

    @Test
    fun `Bamako, Ramadan - l'imsak et minuit decoupent aussi`() {
        checkSegments(bamako, "2027-02-20T12:00", SeliSettings())
        val starts = SeliTimeline.segments(at(bamako, "2027-02-20T12:00"), SeliSettings(place = bamako)).map { it.start }
        val day = SeliDay.snapshot(at(bamako, "2027-02-21T12:00"), SeliSettings(place = bamako))!!.today
        assertTrue(day[PrayerKind.FAJR].instant.minusSeconds(600) in starts, "imsak du 21")
        assertTrue(at(bamako, "2027-02-21T00:00") in starts, "minuit")
    }

    @Test
    fun `veille de l'Aid et changement d'heure - contenu constant`() {
        checkSegments(bamako, "2027-03-08T10:00", SeliSettings())
        checkSegments(paris, "2027-03-27T20:00", SeliSettings()) // passage à l'heure d'été le 28 mars
    }

    @Test
    fun `sept jours - dates consecutives, hegirien du jour`() {
        val week = SeliTimeline.week(LocalDate.of(2027, 2, 6), SeliSettings(place = bamako))
        assertEquals(7, week.size)
        assertEquals(LocalDate.of(2027, 2, 12), week.last().date)
        assertEquals(HijriDate(1448, 9, 1), week[2].hijri) // 8 février 2027 = 1 Ramadan 1448
        assertTrue(week.all { it.times != null })
    }

    @Test
    fun `cercle polaire - pas de creneau ni d'horaire`() {
        val tromso = Place(69.6492, 18.9553, ZoneId.of("Europe/Oslo"), "Tromsø")
        val now = ZonedDateTime.of(LocalDateTime.parse("2026-12-21T12:00"), tromso.zoneId).toInstant()
        assertTrue(SeliTimeline.segments(now, SeliSettings(place = tromso), Duration.ofHours(6)).isEmpty())
        assertEquals(null, SeliTimeline.week(LocalDate.of(2026, 12, 21), SeliSettings(place = tromso), 1).single().times)
    }

    @Test
    fun `position automatique relue au plus toutes les 6 h`() {
        val s = SeliSettings(locationMode = tech.bagaly.seli.core.settings.LocationMode.AUTOMATIC, locationCheckedAt = 1_000_000L)
        assertTrue(!s.locationIsStale(1_000_000L + 5 * 3600 * 1000L))
        assertTrue(s.locationIsStale(1_000_000L + 6 * 3600 * 1000L))
        assertTrue(!s.copy(locationMode = tech.bagaly.seli.core.settings.LocationMode.CITY).locationIsStale(Long.MAX_VALUE))
    }

    /** Revue du 01/12, BC3 : près du pôle, créneaux contigus puis fin explicite (jamais de trou). */
    @Test
    fun `pres du pole - creneaux contigus, fin explicite avant un jour sans horaires`() {
        val tromso = Place(69.6492, 18.9553, ZoneId.of("Europe/Oslo"), "Tromsø", "NO")
        val settings = SeliSettings(place = tromso)
        var day = LocalDate.of(2027, 1, 1)
        var stopsEarly = 0
        while (day.isBefore(LocalDate.of(2028, 1, 1))) {
            val now = at(tromso, "${day}T12:00")
            val segments = SeliTimeline.segments(now, settings)
            segments.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start, "trou le $day à ${a.end}") }
            val end = SeliTimeline.coverageEnd(segments, now)
            if (segments.isNotEmpty() && end != null) {
                stopsEarly++
                kotlin.test.assertNull(SeliDay.snapshot(end, settings), "$day : la liste s'arrête sur un instant sans horaires")
            }
            day = day.plusDays(1)
        }
        assertTrue(stopsEarly > 0, "l'année 2027 à Tromsø a des bords de nuit polaire")
    }
}
