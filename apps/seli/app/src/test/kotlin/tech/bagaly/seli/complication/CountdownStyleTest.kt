package tech.bagaly.seli.complication

import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Revue du 02/12 : en français, le compte à rebours du cadran arrondissait à l'heure supérieure (« Imsak dans 3 h »
 * pour 2 h 50). Il doit être exact à la minute près, à tout moment du créneau.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CountdownStyleTest {

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, place = paris)

    /** Texte affiché à [at] par la timeline construite à [now]. */
    private fun shownAt(now: Instant, at: Instant): String {
        val service = Robolectric.buildService(CountdownService::class.java).create().get()
        val timeline = service.timeline(ComplicationType.LONG_TEXT, now, settings)
        val entry = timeline.timelineEntries.firstOrNull { !at.isBefore(it.validity.start) && at.isBefore(it.validity.end) }
        val data = (entry?.complicationData ?: timeline.defaultComplicationData) as LongTextComplicationData
        return data.text.getTextAt(RuntimeEnvironment.getApplication().resources, at).toString().replace("\u00A0", " ").replace("\u202F", " ")
    }

    private fun check(lang: String, expected: (Long, Long) -> String) {
        RuntimeEnvironment.setQualifiers(lang)
        val now = LocalDateTime.parse("2026-12-01T12:00").atZone(paris.zoneId).toInstant()
        val target = Surface.of(SeliDay.snapshot(now, settings)!!).primary.instant
        // Toutes les 7 minutes jusqu'à l'heure du moment : la durée affichée est exacte (jamais arrondie vers le haut).
        var t = now
        while (t.isBefore(target.minusSeconds(60))) {
            val left = java.time.Duration.between(t, target).toMinutes() // minutes pleines restantes
            val text = shownAt(now, t)
            val h = left / 60
            val m = left % 60
            val ok = expected(h, m).let { text.contains(it) } || expected(h, m + 1).let { text.contains(it) } ||
                (m == 59L && text.contains(expected(h + 1, 0)))
            assertTrue("$lang à $t (reste ${h}h${m}) : « $text »", ok)
            t = t.plusSeconds(7 * 60)
        }
    }

    @Test
    fun `francais - exact, chronometre au-dela d'une heure`() =
        check("fr") { h, m -> if (h > 0) "$h:%02d".format(m) else "$m m" }

    @Test
    fun `anglais - deux unites exactes`() =
        check("en") { h, m -> if (h > 0) "${h}h ${m}m" else "${m}m" }

    /** Revue du 11/12 : Seli en anglais sur une montre en français ; le cadran écrit la durée en français. */
    @Test
    fun `seli en anglais sur une montre en francais - style choisi d'apres la montre`() {
        RuntimeEnvironment.setQualifiers("fr")
        val manager = RuntimeEnvironment.getApplication().getSystemService(android.app.LocaleManager::class.java)
        manager.applicationLocales = android.os.LocaleList.forLanguageTags("en")
        val service = Robolectric.buildService(CountdownService::class.java).create().get()
        assertEquals("en", service.resources.configuration.locales[0].language)
        assertFalse(service.dualUnitFits())
    }

    /** Revue du 02/12 : après les 36 h de la timeline sans recalcul, « pas de donnée » et non une prière passée. */
    @Test
    fun `apres 36 h sans recalcul - pas de donnee`() {
        val service = Robolectric.buildService(CountdownService::class.java).create().get()
        val now = LocalDateTime.parse("2026-12-01T12:00").atZone(paris.zoneId).toInstant()
        val timeline = service.timeline(ComplicationType.LONG_TEXT, now, settings)
        val later = now.plus(java.time.Duration.ofHours(40))
        val entry = timeline.timelineEntries.first { !later.isBefore(it.validity.start) && later.isBefore(it.validity.end) }
        assertTrue(entry.complicationData is androidx.wear.watchface.complications.data.NoDataComplicationData)
    }
}
