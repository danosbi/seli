package tech.bagaly.seli.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import java.time.LocalDate
import java.time.ZoneId

/** Décision du 01/12 (Q17) : après l'Icha, le grand widget montre les horaires de demain sous le titre « Demain ». */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class WidgetAfterIshaTest {

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)

    @Test
    fun `apres l'Icha - titre Demain et horaires du lendemain`() {
        val app = RuntimeEnvironment.getApplication()
        val labels = Labels(app)
        val noon = SeliDay.snapshot(LocalDate.of(2026, 12, 1).atTime(12, 0).atZone(paris.zoneId).toInstant(), settings)!!
        val isha = noon.today[PrayerKind.ISHA].instant

        val before = SeliWidget.content(app, settings, isha.minusSeconds(60), small = false) as WidgetContent.Day
        assertNotEquals("Demain", before.header)
        assertEquals(labels.time(noon.today[PrayerKind.FAJR], paris.zoneId), before.rows.flatten().first().time.toString())

        val after = SeliWidget.content(app, settings, isha.plusSeconds(60), small = false) as WidgetContent.Day
        assertEquals("Demain", after.header)
        val cells = after.rows.flatten()
        assertEquals(labels.time(noon.tomorrow[PrayerKind.FAJR], paris.zoneId), cells.first().time.toString())
        assertTrue("Fajr de demain : prochaine prière, rien d'atténué", cells.first().next && cells.none { it.past })
    }
}
