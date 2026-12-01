package tech.bagaly.seli.core.reminders

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Rappels vibrants (cahier 11, décision du 29/11 : toutes les prières ou certaines). */
class ReminderPlanTest {

    private val paris = References.aladhanCity("paris")
    private val bamako = References.aladhanCity("bamako")
    private fun at(place: tech.bagaly.seli.core.geo.Place, iso: String): Instant =
        ZonedDateTime.of(LocalDateTime.parse(iso), place.zoneId).toInstant()

    private fun kind(r: Reminder?) = assertIs<Reminder.Prayer>(r).event.kind

    @Test
    fun `par defaut - les cinq prieres, jamais le Chourouq`() {
        val s = SeliSettings(place = paris)
        assertEquals(PrayerKind.MAGHRIB, kind(ReminderPlan.next(at(paris, "2026-11-29T15:30"), s)))
        // À 7 h, après le Fajr : le Chourouq est sauté, le prochain rappel est le Dhohr.
        assertEquals(PrayerKind.DHUHR, kind(ReminderPlan.next(at(paris, "2026-11-29T07:00"), s)))
        // Après l'Icha : le Fajr du lendemain.
        val late = assertIs<Reminder.Prayer>(ReminderPlan.next(at(paris, "2026-11-29T23:00"), s))
        assertEquals(PrayerKind.FAJR, late.event.kind)
        assertEquals(LocalDate.of(2026, 11, 30), late.event.date)
    }

    @Test
    fun `recalcul juste apres l'heure d'un rappel pas encore livre - il reste le prochain (BC8)`() {
        val s = SeliSettings(place = paris)
        val dhuhr = SeliDay.snapshot(at(paris, "2026-11-29T10:00"), s)!!.today[PrayerKind.DHUHR].instant
        val lastDelivered = at(paris, "2026-11-29T07:30") // le Fajr a été livré
        // Ouverture de l'appli 2 min après le Dhohr, son réveil (fenêtre inexacte) n'a pas encore sonné.
        val r = ReminderPlan.next(dhuhr.plusSeconds(120), s, after = lastDelivered)
        assertEquals(PrayerKind.DHUHR, kind(r))
        // Une fois livré, le suivant est l'Asr.
        assertEquals(PrayerKind.ASR, kind(ReminderPlan.next(dhuhr.plusSeconds(130), s, after = dhuhr.plusSeconds(125))))
        // Trop vieux (plus de 20 min) : abandonné, comme au réveil.
        assertEquals(PrayerKind.ASR, kind(ReminderPlan.next(dhuhr.plusSeconds(25 * 60), s, after = lastDelivered)))
        // Horloge remise en arrière (dernier rappel « dans le futur ») : pas de rappel sauté.
        assertEquals(PrayerKind.DHUHR, kind(ReminderPlan.next(dhuhr.minusSeconds(60), s, after = dhuhr.plusSeconds(3600))))
    }

    @Test
    fun `certaines prieres seulement, Chourouq possible`() {
        val noMaghrib = SeliSettings(place = paris, reminderKinds = setOf(PrayerKind.FAJR, PrayerKind.ISHA))
        assertEquals(PrayerKind.ISHA, kind(ReminderPlan.next(at(paris, "2026-11-29T15:30"), noMaghrib)))
        val withSunrise = SeliSettings(place = paris, reminderKinds = setOf(PrayerKind.SUNRISE))
        assertEquals(PrayerKind.SUNRISE, kind(ReminderPlan.next(at(paris, "2026-11-29T07:00"), withSunrise)))
    }

    @Test
    fun `rappels desactives ou aucune priere choisie - rien`() {
        assertNull(ReminderPlan.next(at(paris, "2026-11-29T15:30"), SeliSettings(place = paris, remindersEnabled = false)))
        assertNull(ReminderPlan.next(at(paris, "2026-11-29T15:30"), SeliSettings(place = paris, reminderKinds = emptySet())))
        assertNull(ReminderPlan.next(at(paris, "2026-11-29T15:30"), SeliSettings()))
    }

    @Test
    fun `Ramadan - l'imsak avant le Fajr, sauf marge nulle, option ou mode desactives`() {
        val s = SeliSettings(place = bamako)
        val day = SeliDay.snapshot(at(bamako, "2027-02-20T12:00"), s)!!.today
        val fajr = day[PrayerKind.FAJR].instant
        val imsak = assertIs<Reminder.Imsak>(ReminderPlan.next(fajr.minusSeconds(20 * 60), s))
        assertEquals(fajr.minusSeconds(600), imsak.at)
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.next(fajr.minusSeconds(5 * 60), s)))
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.next(fajr.minusSeconds(20 * 60), s.copy(imsakMinutes = 0))))
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.next(fajr.minusSeconds(20 * 60), s.copy(imsakReminder = false))))
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.next(fajr.minusSeconds(20 * 60), s.copy(ramadanMode = RamadanMode.OFF))))
    }

    @Test
    fun `hors Ramadan - pas d'imsak`() {
        val s = SeliSettings(place = bamako)
        val day = SeliDay.snapshot(at(bamako, "2027-04-20T12:00"), s)!!.today
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.next(day[PrayerKind.FAJR].instant.minusSeconds(20 * 60), s)))
    }

    @Test
    fun `reveil qui sonne - au Fajr c'est le Fajr et non l'imsak`() {
        val s = SeliSettings(place = bamako)
        val day = SeliDay.snapshot(at(bamako, "2027-02-20T12:00"), s)!!.today
        val fajr = day[PrayerKind.FAJR].instant
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.due(fajr.plusSeconds(2), s)))
        assertIs<Reminder.Imsak>(ReminderPlan.due(fajr.minusSeconds(598), s))
        assertNull(ReminderPlan.due(fajr.plusSeconds(25 * 60), s), "trop tard : rien")
        assertNull(ReminderPlan.due(fajr.minusSeconds(30 * 60), s), "trop tôt : rien")
    }
}

