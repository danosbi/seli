package tech.bagaly.seli.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.SpecialDay

/**
 * Complication courte « Jour spécial » sur les autres cadrans (revue du 01/12, BC19) : le nom du jour en texte,
 * le moment en titre, pour que l'emplacement de ≈ 7 caractères ne montre plus seulement « Demain… ».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class ShortBadgeTest {

    private val labels get() = Labels(RuntimeEnvironment.getApplication())

    @Test
    fun `le nom d'abord, le moment en titre`() {
        assertEquals("Achoura" to "Demain", labels.badgeParts(Badge.Tomorrow(SpecialDay.ASHURA)))
        assertEquals("Achoura" to null, labels.badgeParts(Badge.Today(SpecialDay.ASHURA)))
        assertEquals("Ce soir", labels.badgeParts(Badge.Tonight(SpecialDay.MID_SHABAN)).second)
        assertEquals("J-12", labels.badgeParts(Badge.Reminder(SpecialDay.RAMADAN, 12)).second)
    }

    /** Décision de Daouda du 02/12 (BC53) : formes courtes de la complication « Jour spécial ». */
    @Test
    fun `formes courtes decidees - francais`() {
        val dhulHijja = tech.bagaly.seli.core.hijri.HijriDate(1448, 12, 25)
        assertEquals("An 1449" to "Demain", labels.badgeParts(Badge.Tomorrow(SpecialDay.NEW_YEAR), dhulHijja))
        assertEquals("An 1449" to "Nouvel", labels.badgeParts(Badge.Today(SpecialDay.NEW_YEAR), tech.bagaly.seli.core.hijri.HijriDate(1449, 1, 1)))
        assertEquals("10 j." to "Dhul-hij.", labels.badgeParts(Badge.Today(SpecialDay.DHUL_HIJJA_TEN)))
        assertEquals("6 jours" to "Chawwal", labels.badgeParts(Badge.Today(SpecialDay.SHAWWAL_SIX)))
        assertEquals("½ Chab." to null, labels.badgeParts(Badge.Today(SpecialDay.MID_SHABAN)))
        assertEquals("Blanc" to "Jour", labels.badgeParts(Badge.Today(SpecialDay.WHITE_DAYS)))
        assertEquals("Fitr" to "Aïd", labels.badgeParts(Badge.Today(SpecialDay.EID_FITR)))
        assertEquals("Adha" to "Aïd", labels.badgeParts(Badge.Today(SpecialDay.EID_ADHA)))
        assertEquals("Ram. 26" to null, labels.badgeParts(Badge.Ramadan(26, null)))
        assertEquals("Nuit 27" to "Ce soir", labels.badgeParts(Badge.Ramadan(26, tech.bagaly.seli.core.special.RamadanNote.Tonight(27, isNight27 = true))))
        assertEquals("Nuit 23" to "Ce soir", labels.badgeParts(Badge.Ramadan(23, tech.bagaly.seli.core.special.RamadanNote.Night(23, isNight27 = false))))
        assertEquals("Fitr" to "Demain", labels.badgeParts(Badge.Tomorrow(SpecialDay.EID_FITR)))
        assertEquals("Achoura" to "J-3", labels.badgeParts(Badge.Reminder(SpecialDay.ASHURA, 3)))
        for (d in listOf(SpecialDay.ARAFAT to "Arafat", SpecialDay.MAWLID to "Mawlid", SpecialDay.ISRA_MIRAJ to "Isra", SpecialDay.TASHRIQ to "Tachriq")) {
            assertEquals(d.second, labels.badgeParts(Badge.Today(d.first)).first)
        }
        assertEquals("Badr" to null, labels.badgeParts(Badge.Ramadan(17, tech.bagaly.seli.core.special.RamadanNote.Badr)))
    }

    @Test
    @Config(qualifiers = "en")
    fun `formes courtes decidees - anglais`() {
        val en = Labels(RuntimeEnvironment.getApplication())
        assertEquals("Yr 1449" to "Tmrw", en.badgeParts(Badge.Tomorrow(SpecialDay.NEW_YEAR), tech.bagaly.seli.core.hijri.HijriDate(1448, 12, 29)))
        assertEquals("10 d." to "Dhul-hij.", en.badgeParts(Badge.Today(SpecialDay.DHUL_HIJJA_TEN)))
        assertEquals("6 days" to "Shawwal", en.badgeParts(Badge.Today(SpecialDay.SHAWWAL_SIX)))
        assertEquals("½ Shab." to null, en.badgeParts(Badge.Today(SpecialDay.MID_SHABAN)))
        assertEquals("White" to "Day", en.badgeParts(Badge.Today(SpecialDay.WHITE_DAYS)))
        assertEquals("Fitr" to "Eid", en.badgeParts(Badge.Today(SpecialDay.EID_FITR)))
        assertEquals("Night 27" to "Tonight", en.badgeParts(Badge.Ramadan(26, tech.bagaly.seli.core.special.RamadanNote.Tonight(27, isNight27 = true))))
        assertEquals("Ashura" to "D-3", en.badgeParts(Badge.Reminder(SpecialDay.ASHURA, 3)))
    }

    /**
     * Décisions de Daouda du 03/12 : sur Utilita (titre et texte sur une ligne), on accepte la troncature du titre mais
     * on raccourcit « 10 j. » / « 10 d. » ; Tassou'a a sa forme courte ; jeûne du lundi et du jeudi « Mon. » / « Thu. »
     * en anglais (« Lundi » / « Jeudi » en français), titre « Jeûne » / « Fast ».
     */
    @Test
    fun `formes courtes du 03-12 - francais`() {
        assertEquals("10 j." to "Dhul-hij.", labels.badgeParts(Badge.Today(SpecialDay.DHUL_HIJJA_TEN)))
        assertEquals("Tassoua" to null, labels.badgeParts(Badge.Today(SpecialDay.TASUA)))
        assertEquals("Tassoua" to "Demain", labels.badgeParts(Badge.Tomorrow(SpecialDay.TASUA)))
        assertEquals("Lundi" to "Jeûne", labels.badgeParts(Badge.Today(SpecialDay.MONDAY_FAST)))
        assertEquals("Jeudi" to "Jeûne", labels.badgeParts(Badge.Today(SpecialDay.THURSDAY_FAST)))
        assertEquals("Lundi" to "Demain", labels.badgeParts(Badge.Tomorrow(SpecialDay.MONDAY_FAST)))
    }

    @Test
    @Config(qualifiers = "en")
    fun `formes courtes du 03-12 - anglais`() {
        val en = Labels(RuntimeEnvironment.getApplication())
        assertEquals("10 d." to "Dhul-hij.", en.badgeParts(Badge.Today(SpecialDay.DHUL_HIJJA_TEN)))
        assertEquals("Tasu'a" to null, en.badgeParts(Badge.Today(SpecialDay.TASUA)))
        assertEquals("Tasu'a" to "D-2", en.badgeParts(Badge.Reminder(SpecialDay.TASUA, 2)))
        assertEquals("Mon." to "Fast", en.badgeParts(Badge.Today(SpecialDay.MONDAY_FAST)))
        assertEquals("Thu." to "Fast", en.badgeParts(Badge.Today(SpecialDay.THURSDAY_FAST)))
        assertEquals("Thu." to "Tmrw", en.badgeParts(Badge.Tomorrow(SpecialDay.THURSDAY_FAST)))
    }

    /** Toutes les pastilles possibles tiennent dans un emplacement court : texte ≤ 8, titre ≤ 9 caractères. */
    @Test
    fun `toutes les formes courtes tiennent`() {
        val badges = SpecialDay.entries.flatMap { d ->
            listOf(Badge.Today(d), Badge.Tomorrow(d), Badge.Tomorrow(d, uncertain = true), Badge.Tonight(d), Badge.Reminder(d, 14))
        } + (1..30).map { Badge.Ramadan(it, null) } + listOf(
            Badge.Ramadan(26, tech.bagaly.seli.core.special.RamadanNote.LastTenNights),
            Badge.Ramadan(16, tech.bagaly.seli.core.special.RamadanNote.BadrTomorrow),
            Badge.Ramadan(29, tech.bagaly.seli.core.special.RamadanNote.EidTomorrow(uncertain = true)),
        )
        for (lang in listOf("fr", "en", "ar", "tr", "ur")) {
            RuntimeEnvironment.setQualifiers(lang)
            val l = Labels(RuntimeEnvironment.getApplication())
            for (b in badges) {
                val (text, title) = l.badgeParts(b, tech.bagaly.seli.core.hijri.HijriDate(1448, 12, 20))
                assertTrue("$lang $b : « $text »", text.length <= 8)
                assertTrue("$lang $b : titre « $title »", (title?.length ?: 0) <= 9)
            }
            for (m in 1..12) assertTrue(l.hijriMonthTiny(tech.bagaly.seli.core.hijri.HijriDate(1448, m, 1)).length <= 9)
        }
    }

    /** Décision du 01/12 (BC26) : le soir de la veille, « Ramadan demain », plus « jour 1 ». */
    @Test
    fun `veille du Ramadan - Ramadan demain, puis Ramadan sans numero avant le Fajr`() {
        assertEquals("Ramadan demain", labels.badge(Badge.Tomorrow(SpecialDay.RAMADAN)))
        assertEquals("Ramadan demain\u00A0?", labels.badge(Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = true)))
        assertEquals("Ramadan", labels.badge(Badge.Today(SpecialDay.RAMADAN)))
        assertEquals("Ramadan · jour 1", labels.badge(Badge.Ramadan(1, null)))
    }

    @Test
    fun `Ramadan - inchange`() {
        assertEquals("Ram. 26", labels.badgeParts(Badge.Ramadan(26, null)).first)
    }

    /** Revue du 02/12 : en-tête de la tuile en Ramadan, forme abrégée du 30/11 (une ligne). */
    @Test
    fun `en-tete compact - J16 demain Badr`() {
        assertEquals("J16 · demain\u00A0: Badr", labels.badgeCompact(Badge.Ramadan(16, tech.bagaly.seli.core.special.RamadanNote.BadrTomorrow)))
        assertEquals("J26 · ce soir\u00A0: nuit 27", labels.badgeCompact(Badge.Ramadan(26, tech.bagaly.seli.core.special.RamadanNote.Tonight(27, isNight27 = true))))
        assertEquals("J3", labels.badgeCompact(Badge.Ramadan(3, null)))
    }

    /** Décision du 02/12 (Q4) : minuscule après « : », sauf nom propre. */
    @Test
    fun `minuscule apres deux-points sauf nom propre`() {
        assertEquals("Demain\u00A0: jeûne du lundi", labels.badge(Badge.Tomorrow(SpecialDay.MONDAY_FAST)))
        assertEquals("Demain\u00A0: jours blancs", labels.badge(Badge.Tomorrow(SpecialDay.WHITE_DAYS)))
        assertEquals("Demain\u00A0: jour d'Arafat", labels.badge(Badge.Tomorrow(SpecialDay.ARAFAT)))
        assertEquals("Demain\u00A0: Achoura", labels.badge(Badge.Tomorrow(SpecialDay.ASHURA)))
        assertEquals("Demain\u00A0: Aïd al-Fitr", labels.badge(Badge.Tomorrow(SpecialDay.EID_FITR)))
    }
}
