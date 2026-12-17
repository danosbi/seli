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
import kotlin.test.assertTrue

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

    /** Revue du 02/12 : Oslo l'été (« milieu de la nuit »), Icha bornée à une minute avant le Fajr. */
    @Test
    fun `deux rappels a une minute - chacun le sien, jamais le suivant en avance`() {
        val oslo = tech.bagaly.seli.core.geo.Place(59.9139, 10.7522, java.time.ZoneId.of("Europe/Oslo"), "Oslo", "NO")
        val s = SeliSettings(
            place = oslo,
            calc = tech.bagaly.seli.core.calc.CalcSettings(
                method = tech.bagaly.seli.core.calc.Method.MWL,
                highLatitude = tech.bagaly.seli.core.calc.HighLatitudeMode.MIDDLE_OF_NIGHT,
            ),
        )
        val day = tech.bagaly.seli.core.calc.PrayerCalculator.compute(LocalDate.of(2027, 6, 21), oslo, s.calc)!!
        val next = tech.bagaly.seli.core.calc.PrayerCalculator.compute(LocalDate.of(2027, 6, 22), oslo, s.calc)!!
        val isha = day[PrayerKind.ISHA].instant
        val fajr = next[PrayerKind.FAJR].instant
        kotlin.test.assertTrue(java.time.Duration.between(isha, fajr).seconds in 60..120, "cas étudié : Icha $isha, Fajr $fajr")
        // Le réveil de l'Icha sonne : c'est l'Icha.
        val atIsha = ReminderPlan.due(isha, s)!!
        assertEquals(PrayerKind.ISHA, kind(atIsha))
        // Le suivant programmé est le Fajr, rappelé une fois à son heure.
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.next(isha, s, after = isha, delivered = atIsha.id)))
        val atFajr = ReminderPlan.due(fajr, s, delivered = atIsha.id)!!
        assertEquals(PrayerKind.FAJR, kind(atFajr))
        kotlin.test.assertTrue(ReminderPlan.next(fajr, s, after = fajr, delivered = atFajr.id)!!.at > fajr)
    }

    @Test
    fun `imsak a une minute du Fajr - l'imsak puis le Fajr`() {
        val ramadan = LocalDate.of(2027, 2, 20)
        val s = SeliSettings(place = bamako, imsakMinutes = 1)
        val fajr = SeliDay.snapshot(at(bamako, "2027-02-20T03:00"), s)!!.today[PrayerKind.FAJR].instant
        val imsak = assertIs<Reminder.Imsak>(ReminderPlan.due(fajr.minusSeconds(60), s))
        assertEquals("$ramadan:IMSAK", imsak.id)
        assertEquals(PrayerKind.FAJR, kind(ReminderPlan.due(fajr, s, delivered = imsak.id)))
    }

    @Test
    fun `reglage change apres coup - pas de rappel en double ni de rappel parasite`() {
        val s = SeliSettings(place = paris)
        val day = SeliDay.snapshot(at(paris, "2026-11-29T10:00"), s)!!.today
        val dhuhr = day[PrayerKind.DHUHR].instant
        val delivered = ReminderPlan.due(dhuhr, s)!!
        // Le Dhohr livré à 13:00 ; à 13:05, un ajustement de +2 min le déplace à 13:02 : pas de second rappel.
        val moved = s.copy(calc = s.calc.copy(adjustments = mapOf(PrayerKind.DHUHR to 2)))
        assertEquals(PrayerKind.ASR, kind(ReminderPlan.next(dhuhr.plusSeconds(300), moved, after = dhuhr, scheduled = "", delivered = delivered.id)))
        // Rappels réactivés à 13:10 (rien n'était programmé) : pas de rappel du Dhohr passé.
        assertEquals(PrayerKind.ASR, kind(ReminderPlan.next(dhuhr.plusSeconds(600), s, after = dhuhr.minusSeconds(86_400), scheduled = "")))
        // Le Dhohr programmé mais pas encore sonné (BC8) reste rattrapé.
        assertEquals(PrayerKind.DHUHR, kind(ReminderPlan.next(dhuhr.plusSeconds(120), s, after = dhuhr.minusSeconds(86_400), scheduled = delivered.id)))
    }

    /**
     * À moins d'une heure d'écart, c'est le même rappel (réglage changé) : un voyage qui décale une prière de 48 min
     * (Strasbourg-Brest) dure plus longtemps, elle est déjà passée à l'arrivée.
     *
     * Voyage (revue du 11/12) : une prière qui a sonné au départ sonne encore à l'arrivée, plus à l'ouest le même jour.
     * Le décalage d'une minute ou deux (ajustement, position relue) ne donne toujours pas de doublon.
     */
    @Test
    fun `voyage vers l'ouest le meme jour - la priere sonne encore a l'arrivee`() {
        fun place(lat: Double, lon: Double, zone: String) = tech.bagaly.seli.core.geo.Place(lat, lon, java.time.ZoneId.of(zone), zone)
        val date = LocalDate.of(2026, 12, 10)
        val trips = listOf(
            Triple(place(41.0082, 28.9784, "Europe/Istanbul"), place(48.8566, 2.3522, "Europe/Paris"), PrayerKind.MAGHRIB),
            Triple(place(48.8566, 2.3522, "Europe/Paris"), place(40.7128, -74.006, "America/New_York"), PrayerKind.DHUHR),
        )
        for ((from, to, kind) in trips) {
            val rang = ReminderPlan.due(SeliDay.times(date, from, SeliSettings(place = from))!![kind].instant, SeliSettings(place = from))!!
            val there = SeliDay.times(date, to, SeliSettings(place = to))!![kind].instant
            val s = SeliSettings(place = to)
            val next = ReminderPlan.next(rang.at.plusSeconds(600), s, after = rang.at, scheduled = "", delivered = rang.id, deliveredAt = rang.at)
            assertEquals(there, next?.at, "${to.zoneId} $kind")
            assertEquals(there, ReminderPlan.due(there, s, delivered = rang.id, deliveredAt = rang.at)?.at)
        }
        val s = SeliSettings(place = paris)
        val rang = ReminderPlan.due(SeliDay.times(date, paris, s)!![PrayerKind.DHUHR].instant, s)!!
        val moved = s.copy(calc = s.calc.copy(adjustments = mapOf(PrayerKind.DHUHR to 30)))
        // De −30 à +30 : une heure d'écart, pas de second rappel.
        val early = s.copy(calc = s.calc.copy(adjustments = mapOf(PrayerKind.DHUHR to -30)))
        val rangEarly = ReminderPlan.due(SeliDay.times(date, paris, early)!![PrayerKind.DHUHR].instant, early)!!
        assertEquals(PrayerKind.ASR, kind(ReminderPlan.next(rangEarly.at.plusSeconds(60), moved, after = rangEarly.at, delivered = rangEarly.id, deliveredAt = rangEarly.at)))
        assertEquals(PrayerKind.ASR, kind(ReminderPlan.next(rang.at.plusSeconds(60), moved, after = rang.at, delivered = rang.id, deliveredAt = rang.at)))
    }

    /** Joumou'a rappelée en avance : même règle pour le second rappel, à l'heure même. */
    @Test
    fun `Joumou'a rappelee en avance - jamais deux fois avec l'heure du rappel`() {
        val s = SeliSettings(place = paris, jumuahAdvance = 30)
        val early = assertIs<Reminder.Prayer>(ReminderPlan.next(at(paris, "2026-12-11T10:00"), s))
        assertEquals(30, early.advanceMinutes)
        assertEquals(PrayerKind.ASR, kind(ReminderPlan.next(early.at.plusSeconds(60), s, after = early.at, delivered = early.id, deliveredAt = early.at)))
        assertNull(ReminderPlan.due(early.event.instant, s, delivered = early.id, deliveredAt = early.at))
    }

    /** Décision du 17/12 : un rappel X minutes avant, en plus du rappel à l'heure. */
    @Test
    fun `rappel avant la priere - puis a l'heure, chacun une fois`() {
        val s = SeliSettings(place = paris, reminderAdvance = 10)
        val asr = SeliDay.snapshot(at(paris, "2026-11-29T13:30"), s)!!.today[PrayerKind.ASR].instant
        val early = assertIs<Reminder.Prayer>(ReminderPlan.next(at(paris, "2026-11-29T13:30"), s))
        assertEquals(asr.minusSeconds(600), early.at)
        assertEquals(PrayerKind.ASR to 10, early.event.kind to early.advanceMinutes)
        val onTime = assertIs<Reminder.Prayer>(ReminderPlan.next(early.at.plusSeconds(1), s, after = early.at, delivered = early.id, deliveredAt = early.at))
        assertEquals(asr to 0, onTime.at to onTime.advanceMinutes)
        assertEquals(onTime.id, ReminderPlan.due(asr, s, delivered = early.id, deliveredAt = early.at)?.id)
        // Réveil livré après l'heure : le rappel à l'heure seulement.
        assertEquals(onTime.id, ReminderPlan.due(asr.plusSeconds(60), s)?.id)
        // L'Asr a sonné, on le retarde de 15 min : ni lui ni son rappel en avance ne reviennent.
        val later = s.copy(calc = s.calc.copy(adjustments = mapOf(PrayerKind.ASR to 15)))
        assertEquals(PrayerKind.MAGHRIB, kind(ReminderPlan.next(asr.plusSeconds(60), later, after = asr, delivered = onTime.id, deliveredAt = asr)))
    }

    @Test
    fun `rappel avant - Chourouq s'il est choisi, jamais une priere decochee, valeur inconnue ignoree`() {
        val morning = at(paris, "2026-11-29T07:15")
        val s = SeliSettings(place = paris, reminderAdvance = 15, reminderKinds = setOf(PrayerKind.SUNRISE))
        val sunrise = SeliDay.snapshot(morning, s)!!.today[PrayerKind.SUNRISE].instant
        assertEquals(sunrise.minusSeconds(900), ReminderPlan.next(morning, s)!!.at)
        assertEquals(sunrise, ReminderPlan.next(morning, s.copy(reminderAdvance = 7))!!.at)
        assertEquals(PrayerKind.DHUHR, kind(ReminderPlan.next(morning, s.copy(reminderKinds = SeliSettings.DEFAULT_REMINDERS))))
    }

    @Test
    fun `rappel avant - Joumou'a comme les autres, sauf si elle a son propre delai`() {
        val s = SeliSettings(place = paris, reminderAdvance = 10)
        val morning = at(paris, "2026-12-11T10:00")
        val noon = SeliDay.snapshot(morning, s)!!.today[PrayerKind.DHUHR].instant
        assertEquals(noon.minusSeconds(600), ReminderPlan.next(morning, s)!!.at)
        assertEquals(noon.minusSeconds(1800), ReminderPlan.next(morning, s.copy(jumuahAdvance = 30))!!.at)
    }

    @Test
    fun `rappel avant - au meme instant que l'imsak, un seul des deux`() {
        val s = SeliSettings(place = bamako, reminderAdvance = 10)
        val fajr = SeliDay.snapshot(at(bamako, "2027-02-20T12:00"), s)!!.today[PrayerKind.FAJR].instant
        val imsak = assertIs<Reminder.Imsak>(ReminderPlan.next(fajr.minusSeconds(1200), s))
        assertEquals(fajr, ReminderPlan.next(imsak.at.plusSeconds(1), s, after = imsak.at, delivered = imsak.id, deliveredAt = imsak.at)!!.at)
        assertEquals(1200L, fajr.epochSecond - ReminderPlan.next(fajr.minusSeconds(1500), s.copy(reminderAdvance = 20))!!.at.epochSecond)
    }

    /** Décision du 09/12 : la notification reste jusqu'à la prière suivante (le Chourouq n'en est pas une). */
    @Test
    fun `notification affichee jusqu'a la priere suivante`() {
        val s = SeliSettings(place = paris)
        val day = SeliDay.snapshot(at(paris, "2026-11-29T12:00"), s)!!.listed
        fun prayer(kind: PrayerKind, d: tech.bagaly.seli.core.calc.PrayerDay = day, date: LocalDate = LocalDate.of(2026, 11, 29)) =
            Reminder.Prayer(tech.bagaly.seli.core.day.TimedEvent(kind, d[kind], date))
        assertEquals(day[PrayerKind.DHUHR].instant, ReminderPlan.shownUntil(prayer(PrayerKind.FAJR), s), "Fajr → Dhohr, pas le Chourouq")
        assertEquals(day[PrayerKind.ASR].instant, ReminderPlan.shownUntil(prayer(PrayerKind.DHUHR), s))
        assertEquals(day[PrayerKind.DHUHR].instant, ReminderPlan.shownUntil(prayer(PrayerKind.SUNRISE), s))
        val tomorrow = SeliDay.snapshot(at(paris, "2026-11-30T03:00"), s)!!.listed
        assertEquals(LocalDate.of(2026, 11, 30), tomorrow.date)
        assertEquals(tomorrow[PrayerKind.FAJR].instant, ReminderPlan.shownUntil(prayer(PrayerKind.ISHA), s), "Icha → Fajr du lendemain")
        val imsak = Reminder.Imsak(day[PrayerKind.FAJR].instant.minusSeconds(600), day[PrayerKind.FAJR], 10, LocalDate.of(2026, 11, 29))
        assertEquals(day[PrayerKind.FAJR].instant, ReminderPlan.shownUntil(imsak, s), "imsak → Fajr")
        assertNull(ReminderPlan.shownUntil(prayer(PrayerKind.FAJR), SeliSettings()), "sans lieu")
    }

    /** Ramadan : le Fajr vient de sonner, on le retarde de 15 min ; ni l'imsak ni le Fajr ne resonnent (revue du 11/12). */
    @Test
    fun `Fajr retarde juste apres avoir sonne - l'imsak ne revient pas`() {
        val s = SeliSettings(place = paris)
        val date = LocalDate.of(2027, 2, 17)
        val fajr = SeliDay.times(date, paris, s)!![PrayerKind.FAJR].instant
        val rang = ReminderPlan.due(fajr, s)!!
        val later = s.copy(calc = s.calc.copy(adjustments = mapOf(PrayerKind.FAJR to 15)))
        assertTrue(ReminderPlan.next(fajr.minusSeconds(3600), later) is Reminder.Imsak, "jour de jeûne")
        val next = ReminderPlan.next(fajr.plusSeconds(60), later, after = fajr, delivered = rang.id, deliveredAt = rang.at)
        assertEquals(PrayerKind.DHUHR, kind(next))
    }

    /** Reykjavik en juin : le Maghrib à 00:03 reste affiché jusqu'à l'Icha (00:28), pas jusqu'au Fajr (revue du 11/12). */
    @Test
    fun `Maghrib apres minuit - affiche jusqu'a l'Icha`() {
        val reykjavik = tech.bagaly.seli.core.geo.Place(64.1466, -21.9426, java.time.ZoneId.of("Atlantic/Reykjavik"), "Reykjavik", "IS")
        val s = SeliSettings(place = reykjavik)
        val times = SeliDay.times(LocalDate.of(2027, 6, 18), reykjavik, s)!!
        val maghrib = times[PrayerKind.MAGHRIB].instant
        assertEquals(LocalDate.of(2027, 6, 19), maghrib.atZone(reykjavik.zoneId).toLocalDate(), "Maghrib après minuit")
        val due = ReminderPlan.due(maghrib, s)!!
        assertEquals(times[PrayerKind.ISHA].instant, ReminderPlan.shownUntil(due, s))
    }
}
