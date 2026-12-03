package tech.bagaly.seli.core.special

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.special.DayPhase.DAY
import tech.bagaly.seli.core.special.DayPhase.EVENING
import tech.bagaly.seli.core.special.DayPhase.NIGHT_BEFORE_FAJR
import tech.bagaly.seli.core.special.SpecialDaysSetting.ALL
import tech.bagaly.seli.core.special.SpecialDaysSetting.MAIN
import tech.bagaly.seli.core.special.SpecialDaysSetting.NONE
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Règle de la pastille (cahier 6.3 et 12.1). Les dates viennent du calendrier Umm al-Qura
 * (vérifié dans HijriCalendarTest) : Ramadan 1448 du 8 février au 8 mars 2027 (29 jours),
 * Ramadan 1447 du 18 février au 19 mars 2026 (30 jours).
 */
class BadgeRuleTest {

    private val hijri: (LocalDate) -> HijriDate? = { HijriCalendar.of(it) }

    private fun civil(y: Int, m: Int, d: Int) = HijriCalendar.toGregorian(HijriDate(y, m, d))!!

    private fun badge(date: LocalDate, phase: DayPhase, setting: SpecialDaysSetting = MAIN, offset: Int = 0) =
        BadgeRule.compute(date, phase, setting, { HijriCalendar.of(it, offset) })

    private fun ramadan(day: Int) = civil(1448, 9, day)

    @Test
    fun `jour ordinaire - aucune pastille`() {
        assertNull(badge(LocalDate.of(2026, 11, 29), DAY, MAIN))
        assertNull(badge(LocalDate.of(2026, 11, 29), DAY, ALL))
    }

    @Test
    fun `reglage aucun - pas de jour special, mais le jour du Ramadan reste (Q11)`() {
        // Décision du 02/12 (Q11) : « Jour N » reste en Ramadan, sans note.
        assertEquals(Badge.Ramadan(12, null), badge(ramadan(12), DAY, NONE))
        assertEquals(Badge.Ramadan(26, null), badge(ramadan(26), DAY, NONE))
        assertNull(badge(ramadan(1).minusDays(1), EVENING, NONE), "pas d'annonce « Ramadan demain »")
        assertNull(badge(civil(1448, 10, 1), DAY, NONE))
    }

    // --- Ramadan ---

    @Test
    fun `veille du Ramadan - Ramadan demain jusqu'au soir, jour 1 seulement a partir du Fajr (BC26)`() {
        // Décision du 01/12 : le numéro change au Fajr ; « jour 1 » n'apparaît qu'une journée.
        val lastShaban = civil(1448, 8, 30)
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN), badge(lastShaban, DAY))
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN), badge(lastShaban, EVENING))
        assertEquals(Badge.Today(SpecialDay.RAMADAN), badge(ramadan(1), NIGHT_BEFORE_FAJR))
        assertEquals(Badge.Ramadan(1, null), badge(ramadan(1), DAY))
        assertEquals(Badge.Ramadan(1, null), badge(ramadan(1), EVENING))
        assertEquals(Badge.Ramadan(1, null), badge(ramadan(2), NIGHT_BEFORE_FAJR))
        assertEquals(Badge.Ramadan(2, null), badge(ramadan(2), DAY))
    }

    @Test
    fun `jour 1 n'apparait qu'une journee, de Fajr a Fajr (BC26)`() {
        val phases = listOf(NIGHT_BEFORE_FAJR, DAY, EVENING)
        val shown = (-2L..3L).flatMap { d -> phases.map { ramadan(1).plusDays(d) to it } }
            .filter { (date, phase) -> (badge(date, phase) as? Badge.Ramadan)?.day == 1 }
        assertEquals(
            listOf(ramadan(1) to DAY, ramadan(1) to EVENING, ramadan(2) to NIGHT_BEFORE_FAJR),
            shown,
        )
    }

    /** Décision du 01/12 (Q4) : les 6 jours de Chawwal restent au niveau « tous » seulement. */
    @Test
    fun `6 jours de Chawwal - niveau tous seulement (Q4)`() {
        assertEquals(SpecialDaysSetting.ALL.let { SpecialDay.SHAWWAL_SIX.shownWith(it) }, true)
        assertEquals(false, SpecialDay.SHAWWAL_SIX.shownWith(MAIN))
        val phases = listOf(NIGHT_BEFORE_FAJR, DAY, EVENING)
        for (d in 1..8) for (p in phases) {
            val b = badge(civil(1448, 10, d), p, MAIN)
            assertTrue(b !is Badge.Today || b.day != SpecialDay.SHAWWAL_SIX, "Chawwal $d $p : $b")
            assertTrue(b !is Badge.Tomorrow || b.day != SpecialDay.SHAWWAL_SIX, "Chawwal $d $p : $b")
        }
        assertEquals(Badge.Today(SpecialDay.SHAWWAL_SIX), badge(civil(1448, 10, 3), DAY, ALL))
    }

    @Test
    fun `rappel du Ramadan 14 jours avant au plus`() {
        assertEquals(Badge.Reminder(SpecialDay.RAMADAN, 12), badge(ramadan(1).minusDays(12), DAY))
        assertEquals(Badge.Reminder(SpecialDay.RAMADAN, 14), badge(ramadan(1).minusDays(14), DAY))
        assertNull(badge(ramadan(1).minusDays(15), DAY))
        assertEquals(Badge.Reminder(SpecialDay.RAMADAN, 2), badge(ramadan(1).minusDays(2), DAY))
    }

    @Test
    fun `le numero du jour suit la journee de jeune, pas le Maghrib`() {
        assertEquals(12, (badge(ramadan(12), DAY) as Badge.Ramadan).day)
        assertEquals(12, (badge(ramadan(12), EVENING) as Badge.Ramadan).day)
        // De minuit au Fajr, c'est encore le jeûne de la veille (BC26).
        assertEquals(12, (badge(ramadan(13), NIGHT_BEFORE_FAJR) as Badge.Ramadan).day)
    }

    @Test
    fun `nuit du 27 - ce soir pendant le 26, puis pendant la nuit`() {
        assertEquals(Badge.Ramadan(26, RamadanNote.Tonight(27, isNight27 = true)), badge(ramadan(26), DAY, ALL))
        assertEquals(Badge.Ramadan(26, RamadanNote.Tonight(27, isNight27 = false)), badge(ramadan(26), DAY, MAIN))
        assertEquals(Badge.Ramadan(26, RamadanNote.Night(27, isNight27 = true)), badge(ramadan(26), EVENING, ALL))
        assertEquals(Badge.Ramadan(26, RamadanNote.Night(27, isNight27 = true)), badge(ramadan(27), NIGHT_BEFORE_FAJR, ALL))
        assertEquals(Badge.Ramadan(27, RamadanNote.LastTenNights), badge(ramadan(27), DAY, ALL))
    }

    @Test
    fun `nuits impaires et 10 dernieres nuits a partir du 20 au soir`() {
        assertEquals(Badge.Ramadan(19, null), badge(ramadan(19), DAY))
        assertEquals(Badge.Ramadan(20, RamadanNote.Tonight(21, false)), badge(ramadan(20), DAY))
        assertEquals(Badge.Ramadan(20, RamadanNote.Night(21, false)), badge(ramadan(20), EVENING))
        assertEquals(Badge.Ramadan(21, RamadanNote.LastTenNights), badge(ramadan(21), DAY))
        assertEquals(Badge.Ramadan(21, RamadanNote.LastTenNights), badge(ramadan(21), EVENING))
        assertEquals(Badge.Ramadan(22, RamadanNote.Tonight(23, false)), badge(ramadan(22), DAY))
        assertEquals(Badge.Ramadan(28, RamadanNote.Tonight(29, false)), badge(ramadan(28), DAY))
    }

    @Test
    fun `Badr le 17, niveau tous seulement`() {
        assertEquals(Badge.Ramadan(17, RamadanNote.Badr), badge(ramadan(17), DAY, ALL))
        assertEquals(Badge.Ramadan(17, null), badge(ramadan(17), DAY, MAIN))
    }

    @Test
    fun `fin du mois - Aid demain avec point d'interrogation le 29, sans le 30`() {
        assertEquals(Badge.Ramadan(29, RamadanNote.EidTomorrow(uncertain = true)), badge(ramadan(29), DAY))
        val ramadan30 = civil(1447, 9, 30) // Ramadan 1447 : 30 jours
        assertEquals(Badge.Ramadan(30, RamadanNote.EidTomorrow(uncertain = false)), badge(ramadan30, DAY))
    }

    @Test
    fun `Aid al-Fitr - Demain du Maghrib du dernier jour a minuit, puis toute la journee, en or`() {
        val b = badge(ramadan(29), EVENING)
        // Le soir du 29 : « Aïd demain ? » (l'observation décide, comme la question de la veille).
        assertEquals(Badge.Tomorrow(SpecialDay.EID_FITR, uncertain = true), b)
        assertEquals(Tone.GOLD, b!!.tone)
        val eid = civil(1448, 10, 1)
        assertEquals(Badge.Today(SpecialDay.EID_FITR), badge(eid, NIGHT_BEFORE_FAJR))
        assertEquals(Badge.Today(SpecialDay.EID_FITR), badge(eid, DAY))
        // Jusqu'à minuit le soir de l'Aïd (en « tous », l'annonce des six jours de Chawwal passe avant).
        assertEquals(Badge.Today(SpecialDay.EID_FITR), badge(eid, EVENING, MAIN))
        assertEquals(Badge.Tomorrow(SpecialDay.SHAWWAL_SIX), badge(eid, EVENING, ALL))
    }

    @Test
    fun `six jours de Chawwal - niveau tous`() {
        assertEquals(Badge.Today(SpecialDay.SHAWWAL_SIX), badge(civil(1448, 10, 2), DAY, ALL))
        assertNull(badge(civil(1448, 10, 2), DAY, MAIN))
    }

    // --- Autres jours spéciaux ---

    @Test
    fun `Achoura - neutre, veille et rappel`() {
        val ashura = civil(1448, 1, 10)
        assertEquals(Badge.Today(SpecialDay.ASHURA), badge(ashura, DAY))
        assertEquals(Tone.NEUTRAL, badge(ashura, DAY)!!.tone)
        // La veille : « Demain : Achoura » en principaux ; Tassou'a passe avant en « tous ».
        assertEquals(Badge.Tomorrow(SpecialDay.ASHURA), badge(ashura.minusDays(1), DAY, MAIN))
        assertEquals(Badge.Today(SpecialDay.TASUA), badge(ashura.minusDays(1), DAY, ALL))
        assertEquals(Badge.Reminder(SpecialDay.ASHURA, 5), badge(ashura.minusDays(5), DAY, MAIN))
        assertEquals(Badge.Reminder(SpecialDay.ASHURA, 7), badge(ashura.minusDays(7), DAY, MAIN))
    }

    @Test
    fun `nouvel an - veille annoncee avant le rappel de l'Achoura`() {
        val newYear = civil(1449, 1, 1)
        assertEquals(Badge.Tomorrow(SpecialDay.NEW_YEAR), badge(newYear.minusDays(1), DAY))
        assertEquals(Badge.Tomorrow(SpecialDay.NEW_YEAR), badge(newYear.minusDays(1), EVENING))
        assertEquals(Badge.Today(SpecialDay.NEW_YEAR), badge(newYear, NIGHT_BEFORE_FAJR))
    }

    @Test
    fun `Arafat, Aid al-Adha, Tachriq - 13 Dhou al-hijja exclu des jours blancs`() {
        val arafat = civil(1448, 12, 9)
        assertEquals(Badge.Today(SpecialDay.ARAFAT), badge(arafat, DAY))
        assertEquals(Badge.Tomorrow(SpecialDay.ARAFAT), badge(arafat.minusDays(1), DAY))
        assertEquals(Badge.Tomorrow(SpecialDay.EID_ADHA), badge(arafat, EVENING))
        assertEquals(Badge.Today(SpecialDay.EID_ADHA), badge(arafat.plusDays(1), NIGHT_BEFORE_FAJR))
        assertEquals(Tone.GOLD, badge(arafat.plusDays(1), DAY)!!.tone)
        assertEquals(Badge.Today(SpecialDay.TASHRIQ), badge(civil(1448, 12, 13), DAY, ALL))
        assertEquals(false, SpecialDay.WHITE_DAYS.occursOn(HijriDate(1448, 12, 13)))
        assertEquals(true, SpecialDay.WHITE_DAYS.occursOn(HijriDate(1448, 12, 14)))
    }

    @Test
    fun `une periode cede la place a la veille d'un jour unique`() {
        // 14 Cha'bane : jour blanc, mais ce soir Mi-Cha'bane → annonce.
        assertEquals(Badge.Tonight(SpecialDay.MID_SHABAN), badge(civil(1448, 8, 14), DAY, ALL))
        // 8 Dhou al-hijja : dans les 10 premiers jours, demain Arafat.
        assertEquals(Badge.Tomorrow(SpecialDay.ARAFAT), badge(civil(1448, 12, 8), DAY, ALL))
        // 13 Cha'bane : jour blanc, demain encore jour blanc → reste « Jours blancs ».
        assertEquals(Badge.Today(SpecialDay.WHITE_DAYS), badge(civil(1448, 8, 13), DAY, ALL))
        // 9 Mouharram : Tassou'a (jour unique) reste affiché, même si Achoura est demain.
        assertEquals(Badge.Today(SpecialDay.TASUA), badge(civil(1448, 1, 9), DAY, ALL))
    }

    @Test
    fun `jours blancs - tous seulement`() {
        val d = civil(1448, 7, 13)
        assertEquals(Badge.Today(SpecialDay.WHITE_DAYS), badge(d, DAY, ALL))
        assertEquals(Badge.Tomorrow(SpecialDay.WHITE_DAYS), badge(d.minusDays(1), DAY, ALL))
        assertNull(badge(d, DAY, MAIN))
    }

    @Test
    fun `Mawlid jamais en principaux`() {
        val mawlid = civil(1448, 3, 12)
        assertNull(badge(mawlid, DAY, MAIN))
        assertEquals(Badge.Today(SpecialDay.MAWLID), badge(mawlid, DAY, ALL))
    }

    @Test
    fun `Mi-Chabane - veille garantie avant le rappel du Ramadan`() {
        val mid = civil(1448, 8, 15)
        assertEquals(Badge.Tonight(SpecialDay.MID_SHABAN), badge(mid.minusDays(1), DAY, ALL))
        // En principaux, seul le Ramadan est rappelé (16 jours après la Mi-Cha'bane → rien le 14).
        assertNull(badge(mid.minusDays(1), DAY, MAIN))
    }

    @Test
    fun `rappels - le plus proche l'emporte, a egalite le Ramadan`() {
        val ramadanStart = ramadan(1)
        // 15 Cha'bane 1448 : la Mi-Cha'bane est passée ; seul reste le Ramadan.
        assertEquals(Badge.Reminder(SpecialDay.RAMADAN, 14), badge(ramadanStart.minusDays(14), DAY, ALL))
        // Égalité fabriquée : 1 Ramadan et un jour fictif le même jour → le Ramadan.
        val fake: (LocalDate) -> HijriDate? = { d ->
            when (d) {
                LocalDate.of(2030, 1, 6) -> HijriDate(1500, 9, 1)
                else -> HijriDate(1500, 8, 1)
            }
        }
        assertEquals(
            Badge.Reminder(SpecialDay.RAMADAN, 5),
            BadgeRule.compute(LocalDate.of(2030, 1, 1), DAY, ALL, fake),
        )
    }

    @Test
    fun `option Arafat selon La Mecque - ignore le decalage local`() {
        val arafat = civil(1448, 12, 9)
        // Décalage local −1 : localement, Arafat tombe le lendemain.
        val local = BadgeRule.compute(arafat, DAY, MAIN, { HijriCalendar.of(it, -1) })
        assertEquals(Badge.Tomorrow(SpecialDay.ARAFAT), local)
        val mecca = BadgeRule.compute(arafat, DAY, MAIN, { HijriCalendar.of(it, -1) }, { HijriCalendar.of(it, 0) })
        assertEquals(Badge.Today(SpecialDay.ARAFAT), mecca)
    }

    @Test
    fun `decalage hegirien - tout se decale d'un jour`() {
        assertEquals(Badge.Ramadan(1, null), badge(ramadan(1).plusDays(1), DAY, offset = -1))
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN), badge(ramadan(1), DAY, offset = -1))
    }

    // --- Option « Jeûne du lundi et du jeudi » (désactivée par défaut) ---

    private fun weekly(date: LocalDate, phase: DayPhase, setting: SpecialDaysSetting = MAIN) =
        BadgeRule.compute(date, phase, setting, hijri, mondayThursdayFast = true)

    @Test
    fun `lundi et jeudi - la veille puis le jour meme, seulement si l'option est activee`() {
        val sunday = LocalDate.of(2026, 11, 29)
        assertNull(badge(sunday, DAY)) // option désactivée par défaut
        assertEquals(Badge.Tomorrow(SpecialDay.MONDAY_FAST), weekly(sunday, DAY))
        assertEquals(Badge.Tomorrow(SpecialDay.MONDAY_FAST), weekly(sunday, EVENING))
        assertEquals(Badge.Today(SpecialDay.MONDAY_FAST), weekly(sunday.plusDays(1), NIGHT_BEFORE_FAJR))
        assertEquals(Badge.Today(SpecialDay.MONDAY_FAST), weekly(sunday.plusDays(1), DAY))
        assertNull(weekly(sunday.plusDays(1), EVENING)) // après le Maghrib : mardi n'est pas concerné
        assertEquals(Badge.Tomorrow(SpecialDay.THURSDAY_FAST), weekly(sunday.plusDays(3), DAY))
        assertEquals(Badge.Today(SpecialDay.THURSDAY_FAST), weekly(sunday.plusDays(4), DAY))
        assertEquals(Tone.NEUTRAL, weekly(sunday.plusDays(4), DAY)!!.tone)
    }

    @Test
    fun `lundi et jeudi - jamais pendant le Ramadan, l'Aid ni les jours de Tachriq`() {
        val tashriqMonday = LocalDate.of(2027, 5, 17) // 11 Dhou al-hijja 1448, lundi
        assertEquals(java.time.DayOfWeek.MONDAY, tashriqMonday.dayOfWeek)
        assertNull(weekly(tashriqMonday, DAY))
        assertNull(weekly(tashriqMonday.minusDays(1), DAY)?.takeIf { it is Badge.Tomorrow })
        val ramadanMonday = LocalDate.of(2027, 2, 15) // 8 Ramadan 1448, lundi
        assertEquals(Badge.Ramadan(8, null), weekly(ramadanMonday, DAY))
    }

    @Test
    fun `lundi et jeudi - toujours apres les autres pastilles, et meme avec le niveau aucun`() {
        val ashura = civil(1448, 1, 10) // jeudi 25 juin 2026
        assertEquals(java.time.DayOfWeek.THURSDAY, ashura.dayOfWeek)
        assertEquals(Badge.Today(SpecialDay.ASHURA), weekly(ashura, DAY))
        assertEquals(Badge.Today(SpecialDay.MONDAY_FAST), weekly(LocalDate.of(2026, 11, 30), DAY, NONE))
    }

    @Test
    fun `lundi et jeudi - jamais affiches par les niveaux principaux ou tous`() {
        assertEquals(false, SpecialDay.MONDAY_FAST.shownWith(ALL))
        assertEquals(false, SpecialDay.THURSDAY_FAST.shownWith(MAIN))
    }

    @Test
    fun `hors de la table hegirienne - pas de pastille`() {
        assertNull(badge(LocalDate.of(2200, 1, 1), DAY))
    }

    @Test
    fun `29 Cha'bane suivi du 1 Ramadan - Ramadan demain, avec un point d'interrogation`() {
        // Une année où Cha'bane n'a que 29 jours dans Umm al-Qura.
        val year = (1440..1470).first { y ->
            val d29 = tech.bagaly.seli.core.hijri.HijriCalendar.toGregorian(HijriDate(y, 8, 29))
            val r1 = tech.bagaly.seli.core.hijri.HijriCalendar.toGregorian(HijriDate(y, 9, 1))
            d29 != null && r1 != null && d29.plusDays(1) == r1
        }
        val eve = tech.bagaly.seli.core.hijri.HijriCalendar.toGregorian(HijriDate(year, 8, 29))!!
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = true), badge(eve, DAY))
    }

    // --- Événements de jour et de nuit (décision du 30/11) ---

    @Test
    fun `chaque jour special est marque de jour ou de nuit`() {
        assertEquals(setOf(SpecialDay.ISRA_MIRAJ, SpecialDay.MID_SHABAN), SpecialDay.entries.filter { it.timing == Timing.NIGHT }.toSet())
    }

    @Test
    fun `evenement de jour - Demain du Maghrib de la veille a minuit, puis X de minuit a minuit`() {
        val ashura = civil(1448, 1, 10)
        val eve = ashura.minusDays(1)
        // La veille dans la journée : Tassou'a en « tous », l'annonce en « principaux ».
        assertEquals(Badge.Today(SpecialDay.TASUA), badge(eve, DAY, ALL))
        // Le soir de la veille : « Demain : Achoura », même en « tous » (la journée de Tassou'a est finie).
        assertEquals(Badge.Tomorrow(SpecialDay.ASHURA), badge(eve, EVENING, ALL))
        assertEquals(Badge.Tomorrow(SpecialDay.ASHURA), badge(eve, EVENING, MAIN))
        // À partir de minuit, et jusqu'à minuit suivant.
        assertEquals(Badge.Today(SpecialDay.ASHURA), badge(ashura, NIGHT_BEFORE_FAJR))
        assertEquals(Badge.Today(SpecialDay.ASHURA), badge(ashura, DAY))
        assertEquals(Badge.Today(SpecialDay.ASHURA), badge(ashura, EVENING))
        assertNull(badge(ashura.plusDays(1), NIGHT_BEFORE_FAJR))
    }

    @Test
    fun `evenement de nuit - Ce soir pendant la journee qui precede, puis X du Maghrib au Fajr`() {
        val isra = civil(1448, 7, 27)
        val before = isra.minusDays(1)
        assertEquals(Badge.Tonight(SpecialDay.ISRA_MIRAJ), badge(before, NIGHT_BEFORE_FAJR, ALL))
        assertEquals(Badge.Tonight(SpecialDay.ISRA_MIRAJ), badge(before, DAY, ALL))
        assertEquals(Badge.Today(SpecialDay.ISRA_MIRAJ), badge(before, EVENING, ALL))
        assertEquals(Badge.Today(SpecialDay.ISRA_MIRAJ), badge(isra, NIGHT_BEFORE_FAJR, ALL))
        // Après le Fajr, la nuit est passée.
        assertNull(badge(isra, DAY, ALL))
        // Mi-Cha'bane : la nuit passe avant le jour blanc du 15.
        val mid = civil(1448, 8, 15)
        assertEquals(Badge.Today(SpecialDay.MID_SHABAN), badge(mid.minusDays(1), EVENING, ALL))
        assertEquals(Badge.Today(SpecialDay.MID_SHABAN), badge(mid, NIGHT_BEFORE_FAJR, ALL))
        assertEquals(Badge.Today(SpecialDay.WHITE_DAYS), badge(mid, DAY, ALL))
    }

    @Test
    fun `Badr - evenement de jour dans le Ramadan`() {
        assertEquals(Badge.Ramadan(16, RamadanNote.BadrTomorrow), badge(ramadan(16), EVENING, ALL))
        assertEquals(Badge.Ramadan(16, RamadanNote.Badr), badge(ramadan(17), NIGHT_BEFORE_FAJR, ALL))
        assertEquals(Badge.Ramadan(17, RamadanNote.Badr), badge(ramadan(17), DAY, ALL))
        assertEquals(Badge.Ramadan(17, RamadanNote.Badr), badge(ramadan(17), EVENING, ALL))
        assertEquals(Badge.Ramadan(17, null), badge(ramadan(18), NIGHT_BEFORE_FAJR, ALL))
        assertEquals(Badge.Ramadan(16, null), badge(ramadan(16), EVENING, MAIN))
    }

    @Test
    fun `soir du 29 - la pastille rejoint la question de la veille, meme si le calcul donne 30 jours`() {
        // Cha'bane 1448 a 30 jours au calcul : 29 Cha'bane = 6 février 2027, 1 Ramadan = 8 février.
        val shaban29 = civil(1448, 8, 29)
        assertEquals(Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = true), badge(shaban29, EVENING))
        // Ramadan 1447 a 30 jours au calcul : le soir du 29, « Aïd demain ? ».
        val ramadan29 = civil(1447, 9, 29)
        assertEquals(Badge.Ramadan(29, RamadanNote.EidTomorrow(uncertain = true)), badge(ramadan29, EVENING))
    }
}
