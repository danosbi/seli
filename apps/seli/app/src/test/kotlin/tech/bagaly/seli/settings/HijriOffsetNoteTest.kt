package tech.bagaly.seli.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.settings.hijriOffsetNote
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Décision du 02/12 (Q9) : le décalage est sans effet pendant un mois dont le début a été noté ; on le dit. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class HijriOffsetNoteTest {

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val app get() = RuntimeEnvironment.getApplication()
    private val noon = LocalDateTime.parse("2027-02-20T12:00").atZone(paris.zoneId).toInstant()

    @Test
    fun `debut du mois note - sans effet ce mois-ci`() {
        val s = SeliSettings(place = paris, observedMonthStarts = mapOf("1448-9" to LocalDate.of(2027, 2, 8)))
        assertEquals("Sans effet ce mois-ci\u00A0: réponse du lundi 8 février", hijriOffsetNote(s, noon, Labels(app), app))
    }

    @Test
    fun `aucun debut note - pas de note`() {
        assertNull(hijriOffsetNote(SeliSettings(place = paris), noon, Labels(app), app))
    }
}
