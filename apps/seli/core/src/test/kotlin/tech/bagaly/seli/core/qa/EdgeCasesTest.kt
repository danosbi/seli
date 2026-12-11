package tech.bagaly.seli.core.qa

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.eve.Eve
import tech.bagaly.seli.core.eve.EveAnswer
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.eve.EveTopic
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.reminders.Reminder
import tech.bagaly.seli.core.reminders.ReminderPlan
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Cas limites trouvés par la revue QA du 30/11/2026 (scénarios vérifiés avec Adhan 0.0.7 et HijrahDate). */
class EdgeCasesTest {

    private fun at(place: Place, iso: String) = ZonedDateTime.of(LocalDateTime.parse(iso), place.zoneId).toInstant()

    @Test
    fun `Apia et Tonga (UTC+13) - horaires du jour local, pas de plantage la nuit`() {
        for (place in listOf(
            Place(-13.8333, -171.7667, ZoneId.of("Pacific/Apia"), "Apia"),
            Place(-21.1394, -175.2018, ZoneId.of("Pacific/Tongatapu"), "Nuku'alofa"),
        )) {
            val s = SeliSettings(place = place)
            val night = assertNotNull(SeliDay.snapshot(at(place, "2026-12-01T02:00"), s), place.name)
            assertEquals(LocalDate.of(2026, 12, 1), night.today[PrayerKind.DHUHR].instant.atZone(place.zoneId).toLocalDate())
            for (kind in PrayerKind.entries) {
                assertEquals(LocalDate.of(2026, 12, 1), night.today[kind].instant.atZone(place.zoneId).toLocalDate(), "${place.name} $kind")
            }
            assertTrue(SeliTimeline.segments(at(place, "2026-12-01T02:00"), s).isNotEmpty())
        }
    }

    /** Kazan : le milieu de la nuit tombe avant minuit ; l'Icha et le Fajr étaient à 23:41 tous les deux (revue du 11/12). */
    @Test
    fun `Kazan milieu de la nuit - l'Icha avant le Fajr, et chaque Fajr rappele`() {
        val kazan = Place(55.7887, 49.1221, ZoneId.of("Europe/Moscow"), "Kazan", "RU")
        val calc = CalcSettings(method = Method.MWL, highLatitude = HighLatitudeMode.MIDDLE_OF_NIGHT)
        val s = SeliSettings(place = kazan, calc = calc, ramadanMode = tech.bagaly.seli.core.settings.RamadanMode.OFF)
        for (n in 0L..365L) {
            val date = LocalDate.of(2027, 1, 1).plusDays(n)
            val isha = PrayerCalculator.compute(date, kazan, calc)!![PrayerKind.ISHA].instant
            val fajr = PrayerCalculator.compute(date.plusDays(1), kazan, calc)!![PrayerKind.FAJR].instant
            assertTrue(isha < fajr, "$date : Icha $isha, Fajr $fajr")
            val after = ReminderPlan.next(isha, s, after = isha, delivered = ReminderPlan.due(isha, s)!!.id)
            assertEquals(fajr, after?.at, "$date : le rappel suivant est le Fajr")
        }
    }

    @Test
    fun `Oslo milieu de la nuit - l'Icha vient toujours avant le Fajr du lendemain`() {
        val oslo = Place(59.9139, 10.7522, ZoneId.of("Europe/Oslo"), "Oslo")
        val calc = CalcSettings(method = Method.MWL, highLatitude = HighLatitudeMode.MIDDLE_OF_NIGHT)
        var date = LocalDate.of(2026, 6, 1)
        while (date.isBefore(LocalDate.of(2026, 9, 1))) {
            val isha = PrayerCalculator.compute(date, oslo, calc)!![PrayerKind.ISHA].instant
            val fajr = PrayerCalculator.compute(date.plusDays(1), oslo, calc)!![PrayerKind.FAJR].instant
            assertTrue(isha < fajr, "$date : Icha $isha, Fajr du lendemain $fajr")
            date = date.plusDays(1)
        }
    }

    @Test
    fun `Ramadan commence aujourd'hui avec un decalage de +1 - compte depuis le debut observe`() {
        val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris")
        val s = SeliSettings(place = paris, hijriOffset = 1)
        val eve = assertNotNull(EveQuestion.eveOn(LocalDate.of(2027, 2, 5), s))
        assertEquals(Eve(EveTopic.RAMADAN, LocalDate.of(2027, 2, 5), 1448), eve)
        val after = EveQuestion.answer(eve, EveAnswer.TODAY, s)
        assertEquals(HijriDate(1448, 9, 1), after.hijriOf(LocalDate.of(2027, 2, 5)))
        assertEquals(HijriDate(1448, 9, 29), after.hijriOf(LocalDate.of(2027, 3, 5)))
    }

    @Test
    fun `imsak a 0 minute sans rappel du Fajr - le rappel de suhoor reste`() {
        val bamako = Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako"), "Bamako")
        val s = SeliSettings(place = bamako, imsakMinutes = 0, reminderKinds = setOf(PrayerKind.MAGHRIB))
        val fajr = SeliDay.snapshot(at(bamako, "2027-02-20T12:00"), s)!!.today[PrayerKind.FAJR].instant
        val r = assertIs<Reminder.Imsak>(ReminderPlan.next(fajr.minus(Duration.ofMinutes(20)), s))
        assertEquals(fajr, r.at)
    }

    @Test
    fun `Tromso 16 mai - la journee s'affiche malgre le soleil de minuit le surlendemain`() {
        val tromso = Place(69.6492, 18.9553, ZoneId.of("Europe/Oslo"), "Tromsø")
        assertNotNull(SeliDay.snapshot(at(tromso, "2027-05-16T12:00"), SeliSettings(place = tromso)))
    }
}
