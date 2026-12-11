package tech.bagaly.seli.core.jumuah

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.reminders.Reminder
import tech.bagaly.seli.core.reminders.ReminderPlan
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Heure de la Joumou'a (décision de Daouda du 11/12/2026). Cas réel : la mosquée de Daouda, à Niort, prie à 13:00 toute
 * l'année (page Mawaqit de la mosquée), alors que le Dhohr va de 12:51 à 14:14.
 */
class JumuahTest {

    private val niort = Place(46.3221, -0.4758, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val calc = CalcSettings(method = Method.MF12, adjustments = mapOf(PrayerKind.DHUHR to 5))
    private val base = SeliSettings(onboardingDone = true, place = niort, calc = calc)
    private val mosque = base.copy(jumuah = JumuahTime(LocalTime.of(13, 0), niort))
    private val summer = LocalDate.of(2027, 7, 9) // vendredi

    private fun at(date: LocalDate, time: String, place: Place = niort): Instant =
        date.atTime(LocalTime.parse(time)).atZone(place.zoneId).toInstant()

    private fun days(year: Int) = generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == year }

    private fun jumuahOf(s: SeliSettings, date: LocalDate) =
        SeliTimeline.week(date, s, 1).single().times!![PrayerKind.DHUHR].instant.atZone(s.place!!.zoneId).toLocalTime()

    @Test
    fun `par defaut - rien ne change, toute l'annee`() {
        for (d in days(2027)) {
            val shown = SeliDay.times(d, niort, base)!!
            assertEquals(PrayerCalculator.compute(d, niort, calc)!!.times - PrayerKind.ISHA, shown.times - PrayerKind.ISHA, "$d")
            assertNull(shown.fridayDhuhr)
        }
    }

    @Test
    fun `13 h toute l'annee - seulement le vendredi, seulement le Dhohr`() {
        for (d in days(2027)) {
            val plain = SeliDay.times(d, niort, base)!!
            val shown = SeliDay.times(d, niort, mosque)!!
            if (d.dayOfWeek != DayOfWeek.FRIDAY) {
                assertEquals(plain, shown, "$d")
                continue
            }
            assertEquals(at(d, "13:00"), shown[PrayerKind.DHUHR].instant, "$d")
            assertEquals(plain.times - PrayerKind.DHUHR, shown.times - PrayerKind.DHUHR, "$d")
            // L'heure du Dhohr reste connue, sauf quand c'est la même.
            assertEquals(plain[PrayerKind.DHUHR].takeIf { it.instant != at(d, "13:00") }, shown.fridayDhuhr, "$d")
        }
    }

    @Test
    fun `vendredi d'ete - la prochaine priere est la Joumou'a a 13 h, puis l'Asr`() {
        val before = SeliDay.snapshot(at(summer, "12:30"), mosque)!!
        assertTrue(before.next.isJumuah)
        assertEquals(at(summer, "13:00"), before.next.instant)
        assertEquals(PrayerKind.ASR, before.following.kind)
        // Entre 13:00 et le Dhohr calculé (14:13) : la Joumou'a est passée, pas de « Dhohr » en plus.
        val after = SeliDay.snapshot(at(summer, "13:30"), mosque)!!
        assertEquals(PrayerKind.ASR, after.next.kind)
        assertTrue(after.previous.isJumuah)
        // Les surfaces changent à 13:00.
        assertTrue(SeliTimeline.segments(at(summer, "12:30"), mosque).any { it.start == at(summer, "13:00") })
    }

    @Test
    fun `autre ville - heure du Dhohr, sans rien regler`() {
        val paris = mosque.copy(place = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR"))
        val day = PrayerCalculator.compute(summer, paris.place!!, calc)!!
        assertEquals(JumuahState.ELSEWHERE, Jumuah.state(day, paris.place!!, paris))
        assertEquals(day[PrayerKind.DHUHR].instant, SeliDay.times(summer, paris.place!!, paris)!![PrayerKind.DHUHR].instant)
        // À côté (moins de 25 km : Aiffres, la position au lieu de la ville), elle vaut toujours.
        val near = mosque.copy(place = niort.copy(latitude = 46.2886, longitude = -0.4144))
        assertEquals(LocalTime.of(13, 0), jumuahOf(near, summer))
    }

    @Test
    fun `heure impossible - ignoree, jamais de desordre`() {
        for (time in listOf("00:00", "05:00", "19:00", "23:59")) {
            val s = base.copy(jumuah = JumuahTime(LocalTime.parse(time), niort))
            assertEquals(SeliDay.times(summer, niort, base), SeliDay.times(summer, niort, s), time)
        }
        // 16:00 : avant l'Asr l'été, après l'Asr l'hiver.
        val four = base.copy(jumuah = JumuahTime(LocalTime.of(16, 0), niort))
        assertEquals(LocalTime.of(16, 0), jumuahOf(four, summer))
        val winter = LocalDate.of(2027, 1, 8)
        assertEquals(SeliDay.times(winter, niort, base), SeliDay.times(winter, niort, four))
    }

    @Test
    fun `l'ordre des six heures tient partout, quelle que soit l'heure reglee`() {
        val places = listOf(
            niort, Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako")), Place(21.3891, 39.8579, ZoneId.of("Asia/Riyadh")),
            Place(59.9139, 10.7522, ZoneId.of("Europe/Oslo")), Place(-13.8333, -171.7667, ZoneId.of("Pacific/Apia")),
            Place(-6.2088, 106.8456, ZoneId.of("Asia/Jakarta")),
        )
        for (place in places) for (asr in AsrSchool.entries) for (hour in 0..23) {
            val s = SeliSettings(place = place, calc = CalcSettings(asr = asr), jumuah = JumuahTime(LocalTime.of(hour, 30), place))
            for (d in days(2027).filter { it.dayOfWeek == DayOfWeek.FRIDAY && it.dayOfYear % 3 == 0 }) {
                val times = SeliDay.times(d, place, s) ?: continue
                val list = PrayerKind.entries.map { times[it].instant }
                assertEquals(list.sorted().distinct(), list, "$place $d ${hour}:30 $asr")
            }
        }
    }

    @Test
    fun `rappel 30 min avant - le vendredi seulement`() {
        val s = mosque.copy(jumuahAdvance = 30)
        val r = assertIs<Reminder.Prayer>(ReminderPlan.next(at(summer, "10:00"), s))
        assertEquals(at(summer, "12:30"), r.at)
        assertEquals(at(summer, "13:00"), r.event.instant)
        // Affiché jusqu'à l'Asr, pas jusqu'à la Joumou'a elle-même.
        assertEquals(SeliDay.times(summer, niort, s)!![PrayerKind.ASR].instant, ReminderPlan.shownUntil(r, s))
        // Une seule vibration : livré à 12:30, le rappel suivant est l'Asr, et rien n'est dû à 13:00.
        assertEquals(PrayerKind.ASR, assertIs<Reminder.Prayer>(ReminderPlan.next(at(summer, "12:31"), s, delivered = r.id)).event.kind)
        assertNull(ReminderPlan.due(at(summer, "13:00"), s, delivered = r.id))
        val thursday = assertIs<Reminder.Prayer>(ReminderPlan.next(at(summer.minusDays(1), "10:00"), s))
        assertEquals(thursday.event.instant, thursday.at)
        assertEquals(0, thursday.advanceMinutes)
    }

    /** Relecture du 11/12 : le rappel en avance manqué (montre éteinte, réglage changé trop tard) était perdu. */
    @Test
    fun `rappel en avance manque - a l'heure de la Joumou'a`() {
        val s = mosque.copy(jumuahAdvance = 45)
        // Montre rallumée à 12:40, ou avance choisie à 12:40 (12:15 est passé de plus de 20 min).
        val r = assertIs<Reminder.Prayer>(ReminderPlan.next(at(summer, "12:40"), s, scheduled = "", delivered = "$summer:FAJR"))
        assertEquals(at(summer, "13:00"), r.at)
        assertEquals(r, ReminderPlan.due(at(summer, "13:00"), s))
        // Dans les 20 min, le réveil en retard sonne encore, puis plus rien à 13:00.
        val late = assertIs<Reminder.Prayer>(ReminderPlan.due(at(summer, "12:30"), s))
        assertEquals(45, late.advanceMinutes)
        assertNull(ReminderPlan.due(at(summer, "13:00"), s, delivered = late.id))
    }

    /** Relecture du 11/12 : changer d'heure le vendredi même ne vibre pas tout de suite et ne supprime pas le vrai rappel. */
    @Test
    fun `heure changee le vendredi - pas de vibration immediate, le bon rappel ensuite`() {
        val dhuhr = assertIs<Reminder.Prayer>(ReminderPlan.next(at(summer, "13:05"), base))
        // À 13:05, le rappel du Dhohr (14:13) est programmé ; on règle 13:00 : passé, rien tout de suite.
        assertEquals(PrayerKind.ASR, assertIs<Reminder.Prayer>(ReminderPlan.next(at(summer, "13:05"), mosque, after = at(summer, "07:00"), scheduled = dhuhr.id)).event.kind)
        // Essai à 12:52 avec 30 min d'avance, puis retour « à l'heure » : il vibre à 13:00.
        val tried = ReminderPlan.next(at(summer, "12:10"), mosque.copy(jumuahAdvance = 30))!!
        assertEquals(at(summer, "13:00"), ReminderPlan.next(at(summer, "12:52"), mosque, delivered = tried.id)!!.at)
    }

    @Test
    fun `vendredi de Ramadan - imsak et iftar inchanges`() {
        val friday = LocalDate.of(2027, 2, 19)
        val plain = SeliDay.snapshot(at(friday, "12:00"), base)!!
        val shown = SeliDay.snapshot(at(friday, "12:00"), mosque)!!
        assertNotNull(plain.ramadan)
        assertEquals(plain.ramadan!!.imsak, shown.ramadan!!.imsak)
        assertEquals(plain.ramadan!!.iftar, shown.ramadan!!.iftar)
        assertEquals(at(friday, "13:00"), shown.today[PrayerKind.DHUHR].instant)
    }

    @Test
    fun `rappel en avance sans heure reglee - avant l'heure du Dhohr`() {
        val s = base.copy(jumuahAdvance = 15)
        val dhuhr = SeliDay.times(summer, niort, s)!![PrayerKind.DHUHR].instant
        assertEquals(dhuhr.minus(Duration.ofMinutes(15)), assertNotNull(ReminderPlan.next(at(summer, "10:00"), s)).at)
        // Avance illisible : à l'heure.
        assertEquals(dhuhr, ReminderPlan.next(at(summer, "10:00"), base.copy(jumuahAdvance = 999))!!.at)
    }

    @Test
    fun `rappel du Dhohr desactive - pas de rappel de la Joumou'a non plus`() {
        val s = mosque.copy(jumuahAdvance = 30, reminderKinds = SeliSettings.DEFAULT_REMINDERS - PrayerKind.DHUHR)
        assertEquals(PrayerKind.ASR, assertIs<Reminder.Prayer>(ReminderPlan.next(at(summer, "10:00"), s)).event.kind)
    }

    @Test
    fun `vendredi en cours ou prochain`() {
        assertEquals(summer, Jumuah.fridayFrom(summer))
        assertEquals(summer.plusDays(7), Jumuah.fridayFrom(summer.plusDays(1)))
    }
}
