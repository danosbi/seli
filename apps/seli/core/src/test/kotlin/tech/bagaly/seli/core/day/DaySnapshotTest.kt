package tech.bagaly.seli.core.day

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.DayPhase
import tech.bagaly.seli.core.special.SpecialDay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DaySnapshotTest {

    private val paris = References.aladhanCity("paris")
    private val bamako = References.aladhanCity("bamako")
    private val makkah = References.aladhanCity("makkah")

    private fun at(place: tech.bagaly.seli.core.geo.Place, iso: String) =
        ZonedDateTime.of(LocalDateTime.parse(iso), place.zoneId).toInstant()

    private fun snap(place: tech.bagaly.seli.core.geo.Place, iso: String, settings: SeliSettings = SeliSettings()) =
        SeliDay.snapshot(at(place, iso), settings.copy(place = place))!!

    /** Décision du 01/12 (Q3) : après l'Icha, la liste montre le lendemain (titre « Demain »). */
    @Test
    fun `apres l'Icha - les horaires du lendemain (Q3)`() {
        val day = snap(paris, "2026-12-01T12:00")
        val isha = day.today[PrayerKind.ISHA].instant
        val before = SeliDay.snapshot(isha.minusSeconds(60), SeliSettings(place = paris))!!
        assertFalse(before.showsTomorrow)
        assertEquals(LocalDate.of(2026, 12, 1), before.listed.date)
        val after = SeliDay.snapshot(isha, SeliSettings(place = paris))!!
        assertTrue(after.showsTomorrow)
        assertEquals(LocalDate.of(2026, 12, 2), after.listed.date)
        assertEquals(after.tomorrow, after.listed)
        // Après minuit, le jour civil a changé : « aujourd'hui » de nouveau, sans titre « Demain ».
        val night = snap(paris, "2026-12-02T02:00")
        assertFalse(night.showsTomorrow)
        assertEquals(LocalDate.of(2026, 12, 2), night.listed.date)
        // Le prochain moment est bien dans la liste affichée : le Fajr de demain.
        assertEquals(PrayerKind.FAJR, after.next.kind)
        assertEquals(after.listed.date, after.next.date)
    }

    /** Revue du 02/12 : la veille de la nuit polaire, la journée garde ses horaires (avant : « pas d'horaires »). */
    @Test
    fun `veille de la nuit polaire - horaires du jour affiches`() {
        val tromso = tech.bagaly.seli.core.geo.Place(69.6492, 18.9553, java.time.ZoneId.of("Europe/Oslo"), "Tromsø", "NO")
        val s = SeliSettings(place = tromso)
        // Dernier jour avec horaires : le lendemain n'en a pas.
        var d = LocalDate.of(2027, 11, 15)
        while (tech.bagaly.seli.core.calc.PrayerCalculator.compute(d.plusDays(1), tromso, s.calc) != null) d = d.plusDays(1)
        val noon = SeliDay.snapshot(at(tromso, "${d}T11:00"), s)
        assertNotNull(noon, "le $d a des horaires et doit les afficher")
        assertFalse(noon.tomorrowKnown)
        assertFalse(noon.showsTomorrow)
        assertEquals(d, noon.listed.date)
    }

    /** Revue du 02/12 : Icha après minuit (Paris, 15°, fin juin) : de minuit à l'Icha, la liste reste celle de la veille. */
    @Test
    fun `Icha apres minuit - la liste de la veille jusqu'a l'Icha`() {
        val s = SeliSettings(place = paris, calc = CalcSettings(method = Method.FR15))
        val june20 = tech.bagaly.seli.core.calc.PrayerCalculator.compute(LocalDate.of(2027, 6, 20), paris, s.calc)!!
        val isha = june20[PrayerKind.ISHA].instant
        assertEquals(LocalDate.of(2027, 6, 21), isha.atZone(paris.zoneId).toLocalDate(), "cas étudié : Icha après minuit")
        val night = SeliDay.snapshot(isha.minusSeconds(300), s.copy())!!
        assertEquals(PrayerKind.ISHA, night.next.kind)
        assertEquals(LocalDate.of(2027, 6, 20), night.listed.date)
        assertEquals(night.next.date, night.listed.date, "la prochaine prière est repérée dans la liste")
        val after = SeliDay.snapshot(isha.plusSeconds(60), s)!!
        assertEquals(LocalDate.of(2027, 6, 21), after.listed.date)
    }

    /**
     * Décision du 02/12 (pas de bug en V1) : au-delà de 60° l'été, le Maghrib tombe après minuit. Tant qu'il n'est pas
     * passé, c'est encore le jour hégirien de la veille et le jeûne de la veille (Fairbanks, 20 Ramadan 1438 :
     * Maghrib le 16/06/2017 à 00:44 ; avant, la date et la pastille basculaient à minuit et « Imsak » s'affichait).
     */
    @Test
    fun `Maghrib apres minuit - encore la veille jusqu'au Maghrib`() {
        val fairbanks = tech.bagaly.seli.core.geo.Place(64.8378, -147.7164, java.time.ZoneId.of("America/Anchorage"), "Fairbanks", "US")
        val s = SeliSettings(place = fairbanks)
        val june15 = tech.bagaly.seli.core.calc.PrayerCalculator.compute(LocalDate.of(2017, 6, 15), fairbanks, s.calc)!!
        val maghrib = june15[PrayerKind.MAGHRIB].instant
        assertEquals(LocalDate.of(2017, 6, 16), maghrib.atZone(fairbanks.zoneId).toLocalDate(), "cas étudié : Maghrib après minuit")
        val before = SeliDay.snapshot(maghrib.minusSeconds(20 * 60), s)!!
        assertEquals(LocalDate.of(2017, 6, 16), before.date, "date civile")
        assertEquals(HijriDate(1438, 9, 20), before.hijri, "encore le 20 Ramadan avant le Maghrib")
        assertEquals(DayPhase.DAY, before.phase)
        val r = assertNotNull(before.ramadan)
        assertTrue(r.iftarIsNext, "l'iftar est le prochain moment")
        assertEquals(maghrib, Surface.of(before).primary.instant)
        assertEquals(20, (before.badge as Badge.Ramadan).day, "jour 20 jusqu'au Maghrib")
        val after = SeliDay.snapshot(maghrib.plusSeconds(60), s)!!
        assertEquals(HijriDate(1438, 9, 21), after.hijri, "21 Ramadan dès le Maghrib")
        assertFalse(after.ramadan!!.iftarIsNext)
    }

    @Test
    fun `sans lieu - pas de journee`() {
        assertNull(SeliDay.snapshot(at(paris, "2026-11-29T12:00"), SeliSettings()))
    }

    @Test
    fun `Paris 29 novembre 15 h 30 - prochaine Maghrib, puis Icha`() {
        val s = snap(paris, "2026-11-29T15:30")
        assertEquals(DayPhase.DAY, s.phase)
        assertEquals(PrayerKind.ASR, s.previous.kind)
        assertEquals(PrayerKind.MAGHRIB, s.next.kind)
        assertEquals(PrayerKind.ISHA, s.following.kind)
        assertEquals(HijriDate(1448, 6, 19), s.hijri)
        assertNull(s.ramadan)
        assertNull(s.badge)
    }

    @Test
    fun `apres le Maghrib - la date hegirienne passe au lendemain`() {
        val s = snap(paris, "2026-11-29T18:00")
        assertEquals(DayPhase.EVENING, s.phase)
        assertEquals(HijriDate(1448, 6, 20), s.hijri)
    }

    @Test
    fun `apres l'Icha - la prochaine est le Fajr du lendemain - avant le Fajr - la precedente est l'Icha de la veille`() {
        val late = snap(paris, "2026-11-29T23:30")
        assertEquals(PrayerKind.FAJR, late.next.kind)
        assertEquals(LocalDate.of(2026, 11, 30), late.next.date)
        assertEquals(PrayerKind.SUNRISE, late.following.kind)
        val early = snap(paris, "2026-11-29T03:00")
        assertEquals(DayPhase.NIGHT_BEFORE_FAJR, early.phase)
        assertEquals(PrayerKind.ISHA, early.previous.kind)
        assertEquals(LocalDate.of(2026, 11, 28), early.previous.date)
    }

    @Test
    fun `vendredi - le Dhohr devient Joumou'a`() {
        val friday = snap(paris, "2026-11-27T10:00")
        assertEquals(PrayerKind.DHUHR, friday.next.kind)
        assertTrue(friday.next.isJumuah)
        val saturday = snap(paris, "2026-11-28T10:00")
        assertFalse(saturday.next.isJumuah)
    }

    @Test
    fun `Ramadan a Bamako - jour, imsak 10 min avant le Fajr, iftar au Maghrib`() {
        val noon = snap(bamako, "2027-02-20T12:00") // 13 Ramadan 1448
        val r = assertNotNull(noon.ramadan)
        assertEquals(13, r.dayNumber)
        assertEquals(Duration.ofMinutes(10), Duration.between(r.imsak, r.fajr))
        assertEquals(noon.today[PrayerKind.FAJR].instant, r.fajr)
        assertEquals(noon.today[PrayerKind.MAGHRIB].instant, r.iftar)
        assertTrue(r.iftarIsNext)
        assertEquals(Badge.Ramadan(13, null), noon.badge)

        val evening = snap(bamako, "2027-02-20T21:00")
        val re = assertNotNull(evening.ramadan)
        assertFalse(re.iftarIsNext, "après l'iftar : Imsak dans …")
        assertEquals(LocalDate.of(2027, 2, 21), re.fajr.atZone(bamako.zoneId).toLocalDate())
        assertEquals(13, re.dayNumber)
    }

    @Test
    fun `imsak a 0 - l'imsak est le Fajr - marge bornee a 20 min`() {
        val zero = snap(bamako, "2027-02-20T12:00", SeliSettings(imsakMinutes = 0)).ramadan!!
        assertEquals(zero.fajr, zero.imsak)
        val big = snap(bamako, "2027-02-20T12:00", SeliSettings(imsakMinutes = 45)).ramadan!!
        assertEquals(Duration.ofMinutes(20), Duration.between(big.imsak, big.fajr))
    }

    @Test
    fun `mode Ramadan desactive - pas de contenu Ramadan`() {
        assertNull(snap(bamako, "2027-02-20T12:00", SeliSettings(ramadanMode = RamadanMode.OFF)).ramadan)
    }

    @Test
    fun `premier soir du Ramadan - contenu Ramadan des le Maghrib`() {
        val s = snap(bamako, "2027-02-07T20:30")
        assertEquals(HijriDate(1448, 9, 1), s.hijri)
        assertEquals(1, s.ramadan!!.dayNumber)
        assertEquals(LocalDate.of(2027, 2, 8), s.ramadan!!.fajr.atZone(bamako.zoneId).toLocalDate())
    }

    @Test
    fun `soir du dernier jour - Demain Aid al-Fitr, fin du contenu Ramadan, la date hegirienne change au Maghrib`() {
        val s = snap(bamako, "2027-03-08T20:30")
        assertEquals(HijriDate(1448, 10, 1), s.hijri)
        assertNull(s.ramadan)
        assertEquals(Badge.Tomorrow(SpecialDay.EID_FITR, uncertain = true), s.badge)
        assertEquals(Badge.Today(SpecialDay.EID_FITR), snap(bamako, "2027-03-09T00:30").badge)
    }

    @Test
    fun `Umm al-Qura a La Mecque - Icha a 120 min les nuits de Ramadan seulement`() {
        val settings = SeliSettings(calc = CalcSettings(method = Method.UMM_AL_QURA))
        fun ishaGap(iso: String): Long {
            val t = snap(makkah, iso, settings).today
            return Duration.between(t[PrayerKind.MAGHRIB].instant, t[PrayerKind.ISHA].instant).toMinutes()
        }
        assertEquals(90, ishaGap("2027-02-06T12:00"))  // 29 Cha'bane, nuit du 30 Cha'bane
        assertEquals(120, ishaGap("2027-02-07T12:00")) // 30 Cha'bane : la nuit est la 1re du Ramadan
        assertEquals(120, ishaGap("2027-02-20T12:00"))
        assertEquals(90, ishaGap("2027-03-08T12:00"))  // 29 Ramadan : la nuit est celle de l'Aïd
    }

    @Test
    fun `decalage hegirien applique a la date et au Ramadan`() {
        val s = snap(bamako, "2027-02-08T12:00", SeliSettings(hijriOffset = -1))
        assertEquals(HijriDate(1448, 8, 30), s.hijri)
        assertNull(s.ramadan)
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN), s.badge)
    }
}
