package tech.bagaly.seli.core.eve

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Question de la veille (cahier 6.1). Dates Umm al-Qura (java.time.chrono.HijrahDate) : 29 Cha'bane 1448 =
 * 6 février 2027, 1 Ramadan = 8 février ; 29 Ramadan = 8 mars 2027, 1 Chawwal = 9 mars.
 */
class EveQuestionTest {

    private val paris = References.aladhanCity("paris")
    private val settings = SeliSettings(place = paris)
    private fun at(iso: String): Instant = ZonedDateTime.of(LocalDateTime.parse(iso), paris.zoneId).toInstant()
    private val eveRamadan = Eve(EveTopic.RAMADAN, LocalDate.of(2027, 2, 6), 1448)
    private val eveEid = Eve(EveTopic.EID, LocalDate.of(2027, 3, 8), 1448)

    @Test
    fun `les veilles sont le 29 Cha'bane et le 29 Ramadan`() {
        assertEquals(eveRamadan, EveQuestion.eveOn(LocalDate.of(2027, 2, 6), settings))
        assertEquals(eveEid, EveQuestion.eveOn(LocalDate.of(2027, 3, 8), settings))
        assertNull(EveQuestion.eveOn(LocalDate.of(2027, 2, 7), settings))
        assertNull(EveQuestion.eveOn(LocalDate.of(2026, 11, 29), settings))
        // Avec un décalage de −1, le 29 Cha'bane tombe un jour plus tard.
        assertEquals(LocalDate.of(2027, 2, 7), EveQuestion.eveOn(LocalDate.of(2027, 2, 7), settings.copy(hijriOffset = -1))?.date)
    }

    private fun SeliSettings.h(y: Int, m: Int, d: Int) = hijriOf(LocalDate.of(y, m, d))

    @Test
    fun `Ramadan observe un jour plus tot - 1 Ramadan demain, et le mois suivant suit`() {
        val s = EveQuestion.answer(eveRamadan, EveAnswer.TOMORROW, settings)
        assertEquals(HijriDate(1448, 9, 1), s.h(2027, 2, 7))
        assertEquals(HijriDate(1448, 9, 29), s.h(2027, 3, 7))
        assertEquals("1448-9", s.eveAnsweredKey)
        assertEquals(LocalDate.of(2027, 2, 7), s.observedMonthStarts["1448-9"])
        // La veille de l'Aïd est alors le 7 mars.
        assertEquals(LocalDate.of(2027, 3, 7), EveQuestion.eveOn(LocalDate.of(2027, 3, 7), s)?.date)
    }

    @Test
    fun `Ramadan comme le calcul, ou commence aujourd'hui`() {
        val same = EveQuestion.answer(eveRamadan, EveAnswer.DAY_AFTER, settings)
        assertEquals(0, same.hijriOffset)
        assertEquals(HijriDate(1448, 9, 1), same.h(2027, 2, 8))
        val today = EveQuestion.answer(eveRamadan, EveAnswer.TODAY, settings)
        assertEquals(HijriDate(1448, 9, 1), today.h(2027, 2, 6))
    }

    @Test
    fun `Aid apres-demain - le Ramadan a 30 jours, puis l'Aid`() {
        val s = EveQuestion.answer(eveEid, EveAnswer.DAY_AFTER, settings)
        assertEquals(HijriDate(1448, 9, 29), s.h(2027, 3, 8))
        assertEquals(HijriDate(1448, 9, 30), s.h(2027, 3, 9))
        assertEquals(HijriDate(1448, 10, 1), s.h(2027, 3, 10))
        assertEquals(HijriDate(1448, 10, 2), s.h(2027, 3, 11))
        assertEquals(HijriDate(1448, 9, 1), s.h(2027, 2, 8), "le début du Ramadan ne bouge pas")
        assertEquals(LocalDate.of(2027, 2, 8), s.observedMonthStarts["1448-9"])
    }

    @Test
    fun `Aid demain - comme le calcul - jamais aujourd'hui`() {
        val s = EveQuestion.answer(eveEid, EveAnswer.TOMORROW, settings)
        assertEquals(HijriDate(1448, 10, 1), s.h(2027, 3, 9))
        assertEquals(settings, EveQuestion.answer(eveEid, EveAnswer.TODAY, settings))
        assertEquals(settings, EveQuestion.answer(eveEid, EveAnswer.NOT_YET, settings))
    }

    @Test
    fun `posee de l'Icha de la veille au Maghrib du lendemain (decision du 01-12)`() {
        val day = PrayerCalculator.compute(LocalDate.of(2027, 2, 6), paris, settings.calc)!!
        assertNull(EveQuestion.pending(at("2027-02-06T12:00"), settings), "avant le Maghrib")
        assertNull(EveQuestion.pending(day[PrayerKind.MAGHRIB].instant.plusSeconds(60), settings), "au Maghrib : rappel et iftar, pas la question")
        assertNull(EveQuestion.pending(day[PrayerKind.ISHA].instant.minusSeconds(60), settings), "avant l'Icha")
        assertEquals(eveRamadan, EveQuestion.pending(day[PrayerKind.ISHA].instant, settings), "dès l'Icha")
        assertEquals(eveRamadan, EveQuestion.pending(at("2027-02-06T21:00"), settings))
        assertEquals(eveRamadan, EveQuestion.pending(at("2027-02-07T09:00"), settings), "le lendemain matin")
        assertNull(EveQuestion.pending(at("2027-02-07T20:00"), settings), "après le Maghrib du lendemain")
    }

    @Test
    fun `une fois repondue ou desactivee, plus de question`() {
        assertNull(EveQuestion.pending(at("2027-02-06T21:00"), settings.copy(eveAnsweredKey = "1448-9")))
        assertNull(EveQuestion.pending(at("2027-02-06T21:00"), settings.copy(eveQuestion = false)))
        assertNull(EveQuestion.nextAsk(at("2027-02-01T12:00"), settings.copy(eveQuestion = false)))
    }

    @Test
    fun `pas encore annonce - reposee au Chourouq du lendemain`() {
        val day = PrayerCalculator.compute(LocalDate.of(2027, 2, 6), paris, settings.calc)!!
        val next = PrayerCalculator.compute(LocalDate.of(2027, 2, 7), paris, settings.calc)!!
        val late = day[PrayerKind.ISHA].instant.plusSeconds(600)
        val morning = assertNotNull(EveQuestion.snoozeUntil(late, eveRamadan, settings))
        assertEquals(next[PrayerKind.SUNRISE].instant, morning)
        val snoozed = settings.copy(eveSnoozeUntil = morning.toEpochMilli())
        assertNull(EveQuestion.pending(late, snoozed))
        assertEquals(eveRamadan, EveQuestion.pending(morning.plusSeconds(60), snoozed))
    }

    @Test
    fun `pas encore annonce apres le Chourouq - la question suivante revient (BC7)`() {
        // 7 février 2027, 10:00 : « Pas encore annoncé » touché après le Chourouq du lendemain de la veille.
        val s = EveQuestion.notYet(at("2027-02-07T10:00"), eveRamadan, settings)
        val end = PrayerCalculator.compute(LocalDate.of(2027, 2, 7), paris, settings.calc)!![PrayerKind.MAGHRIB].instant
        assertEquals(end.toEpochMilli(), s.eveSnoozeUntil, "report jusqu'à la fin de la fenêtre, jamais au-delà")
        assertNull(EveQuestion.pending(at("2027-02-07T12:00"), s), "plus reposée pour cette veille")
        // Un mois plus tard : la question de l'Aïd est posée et programmée normalement.
        val eidEve = assertNotNull(EveQuestion.ask(eveEid.date, settings))
        assertEquals(eveEid, EveQuestion.pending(eidEve.plusSeconds(600), s))
        assertEquals(eidEve, EveQuestion.nextAsk(at("2027-03-01T12:00"), s))
    }

    @Test
    fun `question due mais pas encore posee - reste a poser apres l'Icha (BC8)`() {
        val isha = PrayerCalculator.compute(eveRamadan.date, paris, settings.calc)!![PrayerKind.ISHA].instant
        val now = isha.plusSeconds(120)
        // Dernière question posée la veille au soir : celle de l'Icha reste à poser, tout de suite.
        assertEquals(isha, EveQuestion.nextAsk(now, settings, after = isha.minusSeconds(86_400)))
        // Déjà posée à l'Icha : prochain rappel au Chourouq.
        val sunrise = PrayerCalculator.compute(eveRamadan.date.plusDays(1), paris, settings.calc)!![PrayerKind.SUNRISE].instant
        assertEquals(sunrise, EveQuestion.nextAsk(now, settings, after = isha.plusSeconds(5)))
    }

    @Test
    fun `report pour toujours d'une ancienne version - ignore`() {
        val stuck = settings.copy(eveSnoozeUntil = Long.MAX_VALUE)
        assertEquals(eveRamadan, EveQuestion.pending(at("2027-02-06T21:00"), stuck))
        assertNotNull(EveQuestion.nextAsk(at("2027-02-01T12:00"), stuck))
    }

    @Test
    fun `pas encore annonce le soir - reposee au Chourouq du lendemain`() {
        val day = PrayerCalculator.compute(LocalDate.of(2027, 2, 6), paris, settings.calc)!!
        val next = PrayerCalculator.compute(LocalDate.of(2027, 2, 7), paris, settings.calc)!!
        val s = EveQuestion.notYet(day[PrayerKind.ISHA].instant.plusSeconds(600), eveRamadan, settings)
        assertEquals(next[PrayerKind.SUNRISE].instant.toEpochMilli(), s.eveSnoozeUntil)
    }

    @Test
    fun `prochain reveil - l'Icha de la veille`() {
        val ask = assertNotNull(EveQuestion.nextAsk(at("2027-02-01T12:00"), settings))
        val isha = PrayerCalculator.compute(LocalDate.of(2027, 2, 6), paris, settings.calc)!![PrayerKind.ISHA].instant
        assertEquals(isha, ask)
        assertTrue(EveQuestion.nextAsk(at("2027-02-06T21:00"), settings.copy(eveAnsweredKey = "1448-9"))!! > at("2027-03-08T12:00"))
    }

    @Test
    fun `reposee au Chourouq du lendemain si personne n'a repondu le soir`() {
        val next = PrayerCalculator.compute(LocalDate.of(2027, 2, 7), paris, settings.calc)!!
        val afterMidnight = at("2027-02-07T01:00")
        assertEquals(next[PrayerKind.SUNRISE].instant, EveQuestion.nextAsk(afterMidnight, settings))
        assertEquals(0, EveQuestion.daysAfterEve(eveRamadan, LocalDate.of(2027, 2, 6)))
        assertEquals(1, EveQuestion.daysAfterEve(eveRamadan, LocalDate.of(2027, 2, 7)))
    }

    private fun umm(y: Int, m: Int, d: Int): LocalDate = LocalDate.from(java.time.chrono.HijrahDate.of(y, m, d))

    @Test
    fun `Dhou al-hijja - veille le 29 Dhou al-qi'da, la reponse fixe l'Aid al-Adha`() {
        val eveDate = umm(1448, 11, 29)
        val eve = assertNotNull(EveQuestion.eveOn(eveDate, settings))
        assertEquals(EveTopic.DHUL_HIJJA, eve.topic)
        assertEquals("1448-12", eve.key)
        // Observé un jour plus tard que le calcul : l'Aïd al-Adha (10 Dhou al-hijja) recule d'un jour.
        val s = EveQuestion.answer(eve, EveAnswer.DAY_AFTER, settings)
        assertEquals(eveDate.plusDays(2), s.observedMonthStarts["1448-12"])
        assertEquals(HijriDate(1448, 12, 10), s.hijriOf(eveDate.plusDays(11)))
        // Dhou al-qi'da a alors 30 jours : le soir de la veille (jour hégirien du lendemain) est le 30.
        assertEquals(HijriDate(1448, 11, 30), s.hijriOf(eveDate.plusDays(1)))
        assertEquals(HijriDate(1448, 11, 29), s.hijriOf(eveDate))
        assertTrue(EveQuestion.recorded(s).none { it.key == "1448-11" }) // pas affiché dans les réglages
        // Mêmes réponses que pour le Ramadan : « commencé aujourd'hui » aussi (pas pour l'Aïd al-Fitr).
        assertEquals(eveDate, EveQuestion.startFor(eve, EveAnswer.TODAY))
        assertNull(EveQuestion.startFor(eveEid, EveAnswer.TODAY))
        // Sous-titre : « Si oui, l'Aïd al-Adha sera le … » = 10 Dhou al-hijja si le mois commence demain.
        val yes = EveQuestion.answer(eve, EveAnswer.TOMORROW, settings)
        assertEquals(HijriDate(1448, 12, 10), yes.hijriOf(EveQuestion.eidAdhaIfYes(eve)))
    }

    @Test
    fun `reponse donnee par erreur - corrigee dans les reglages`() {
        val wrong = EveQuestion.answer(eveRamadan, EveAnswer.TOMORROW, settings) // 7 février au lieu du 8
        val entry = EveQuestion.recorded(wrong).single()
        assertEquals(EveTopic.RAMADAN, entry.topic)
        assertEquals(LocalDate.of(2027, 2, 7), entry.start)
        assertEquals((6..8).map { LocalDate.of(2027, 2, it) }, EveQuestion.corrections(entry, wrong))
        val fixed = EveQuestion.correct(entry.key, LocalDate.of(2027, 2, 8), wrong)
        assertEquals(HijriDate(1448, 9, 1), fixed.h(2027, 2, 8))
        assertEquals(HijriDate(1448, 8, 30), fixed.h(2027, 2, 7))
        assertEquals(HijriDate(1448, 8, 29), fixed.h(2027, 2, 6))
        assertEquals("1448-9", fixed.eveAnsweredKey)
    }

    @Test
    fun `correction - le Ramadan garde 29 ou 30 jours quand l'Aid est note`() {
        val r = EveQuestion.answer(eveRamadan, EveAnswer.DAY_AFTER, settings) // 1 Ramadan = 8 février
        val both = EveQuestion.answer(eveEid, EveAnswer.DAY_AFTER, r) // 1 Chawwal = 10 mars : 30 jours
        val eid = EveQuestion.recorded(both).first()
        assertEquals(EveTopic.EID, eid.topic)
        // Le 11 mars ferait 31 jours.
        assertEquals(listOf(LocalDate.of(2027, 3, 9), LocalDate.of(2027, 3, 10)), EveQuestion.corrections(eid, both))
    }

    @Test
    fun `effacer une reponse - retour au calcul, la question peut etre reposee`() {
        val s = EveQuestion.answer(eveRamadan, EveAnswer.TOMORROW, settings)
        val forgotten = EveQuestion.forget("1448-9", s)
        assertTrue(forgotten.observedMonthStarts.isEmpty())
        assertEquals(0, forgotten.hijriOffset)
        assertNull(forgotten.eveAnsweredKey)
        assertEquals(HijriDate(1448, 9, 1), forgotten.h(2027, 2, 8))
        assertEquals(eveRamadan, EveQuestion.pending(at("2027-02-06T21:00"), forgotten))
    }

    /** Revue du 02/12 : une clé abîmée (« 1448 » sans tiret) plantait l'écran des réglages. */
    @Test
    fun `cle abimee - ignoree sans plantage`() {
        val s = settings.copy(observedMonthStarts = mapOf("1448" to LocalDate.of(2027, 2, 8), "1448-9" to LocalDate.of(2027, 2, 8)))
        assertEquals(listOf("1448-9"), EveQuestion.recorded(s).map { it.key })
    }
}
