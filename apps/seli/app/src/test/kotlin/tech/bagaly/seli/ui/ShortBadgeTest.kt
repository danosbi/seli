package tech.bagaly.seli.ui

import org.junit.Assert.assertEquals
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
        assertEquals("dans 12 j", labels.badgeParts(Badge.Reminder(SpecialDay.RAMADAN, 12)).second)
    }

    @Test
    fun `debut incertain - la question telle quelle`() {
        assertEquals("Ramadan demain\u00A0?" to null, labels.badgeParts(Badge.Tomorrow(SpecialDay.RAMADAN, uncertain = true)))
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
        assertEquals("J26", labels.badgeParts(Badge.Ramadan(26, null)).first)
    }

    /** Revue du 02/12 : en-tête de la tuile et du widget en Ramadan, forme abrégée du 30/11 (une ligne). */
    @Test
    fun `en-tete compact - J16 demain Badr`() {
        assertEquals("J16 · demain\u00A0: Badr", labels.badgeCompact(Badge.Ramadan(16, tech.bagaly.seli.core.special.RamadanNote.BadrTomorrow)))
        assertEquals("J26 · ce soir\u00A0: nuit 27", labels.badgeCompact(Badge.Ramadan(26, tech.bagaly.seli.core.special.RamadanNote.Tonight(27, isNight27 = true))))
        assertEquals("J3", labels.badgeCompact(Badge.Ramadan(3, null)))
    }
}
