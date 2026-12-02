package tech.bagaly.seli.core.eve

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.RamadanNote
import tech.bagaly.seli.core.special.SpecialDay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Revue du 02/12 : après la réponse à la question de la veille, la pastille du soir suit la réponse. Avant, elle
 * restait « Ramadan demain ? » / « Aïd demain ? » même après « Non, après-demain », et gardait le « ? » après « Oui ».
 */
class EveAnswerBadgeTest {

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, place = paris, calc = CalcSettings(method = Method.MWL))

    private fun badgeAt(s: SeliSettings, iso: String): Badge? =
        SeliDay.snapshot(LocalDateTime.parse(iso).atZone(paris.zoneId).toInstant(), s)!!.badge

    private fun answered(eveDate: LocalDate, answer: EveAnswer): SeliSettings {
        val eve = assertNotNull(EveQuestion.eveOn(eveDate, settings))
        return EveQuestion.answer(eve, answer, settings)
    }

    @Test
    fun `veille du Ramadan - sans reponse, oui, non`() {
        // 29 Cha'bane 1448 = 6 février 2027 ; le calcul donne 30 jours.
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = true), badgeAt(settings, "2027-02-06T22:30"))
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = false), badgeAt(answered(LocalDate.of(2027, 2, 6), EveAnswer.TOMORROW), "2027-02-06T22:30"))
        val later = badgeAt(answered(LocalDate.of(2027, 2, 6), EveAnswer.DAY_AFTER), "2027-02-06T22:30")
        assertFalse(later is Badge.Tomorrow, "après « Non, après-demain » : plus « demain » ($later)")
    }

    @Test
    fun `veille de l'Aid - sans reponse, oui, non`() {
        // 29 Ramadan 1448 = 8 mars 2027 ; le calcul donne 29 jours (Aïd le 9 mars).
        val none = badgeAt(settings, "2027-03-08T22:30")
        assertTrue(none is Badge.Tomorrow && none.day == SpecialDay.EID_FITR && none.uncertain, "$none")
        val yes = badgeAt(answered(LocalDate.of(2027, 3, 8), EveAnswer.TOMORROW), "2027-03-08T22:30")
        assertTrue(yes is Badge.Tomorrow && yes.day == SpecialDay.EID_FITR && !yes.uncertain, "après « Oui » : sans « ? » ($yes)")
        val later = badgeAt(answered(LocalDate.of(2027, 3, 8), EveAnswer.DAY_AFTER), "2027-03-08T22:30")
        assertTrue(later is Badge.Ramadan, "après « Non, après-demain » : nuit du 30 de Ramadan ($later)")
        assertFalse((later as Badge.Ramadan).note is RamadanNote.EidTomorrow, "plus « Aïd demain ? » (${later.note})")
    }
}
