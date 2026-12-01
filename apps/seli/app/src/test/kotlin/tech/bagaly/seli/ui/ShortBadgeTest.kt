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

    @Test
    fun `Ramadan - inchange`() {
        assertEquals("J26", labels.badgeParts(Badge.Ramadan(26, null)).first)
    }
}
