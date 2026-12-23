package tech.bagaly.seli.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.text.signed
import java.util.Locale

/** Recette du 04/12 au soir, point 13 : résumé des ajustements dans Réglages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AdjustSummaryTest {

    private val mosque = mapOf(PrayerKind.ISHA to 5, PrayerKind.FAJR to -4, PrayerKind.MAGHRIB to 3, PrayerKind.DHUHR to 5, PrayerKind.ASR to 0)
    private fun labels() = Labels(RuntimeEnvironment.getApplication())

    @Test
    @Config(qualifiers = "fr")
    fun `francais - ordre de la journee, vrai signe moins, sans min`() {
        assertEquals("Fajr −4, Dhohr +5, Maghrib +3, Icha +5", labels().adjustSummary(mosque))
        assertEquals(
            "Fajr −4, Dhohr +5, Asr +2, Maghrib +3, Icha +5",
            labels().adjustSummary(mosque + (PrayerKind.ASR to 2)),
        )
        assertEquals("", labels().adjustSummary(emptyMap()))
    }

    @Test
    @Config(qualifiers = "en")
    fun anglais() {
        assertEquals("Fajr −4, Dhuhr +5, Maghrib +3, Isha +5", labels().adjustSummary(mosque))
    }

    /** Recette finale du 11/12 : le réglage montrait « -4 min » (trait d'union), le résumé « −4 ». */
    @Test
    @Config(qualifiers = "fr")
    fun `reglage et decalage - meme signe moins que le resume`() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("\u22124 min", app.getString(R.string.adjust_value, signed(-4, Locale.FRANCE)))
        assertEquals("+5 min", app.getString(R.string.adjust_value, signed(5, Locale.FRANCE)))
        assertEquals("\u22121 j", app.getString(R.string.offset_value, signed(-1, Locale.FRANCE)))
        assertEquals("+2 j", app.getString(R.string.offset_value, signed(2, Locale.FRANCE)))
    }

    @Test
    @Config(qualifiers = "en")
    fun `anglais - reglage et decalage`() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("\u221230 min", app.getString(R.string.adjust_value, signed(-30, Locale.ENGLISH)))
        assertEquals("\u22121 d", app.getString(R.string.offset_value, signed(-1, Locale.ENGLISH)))
    }
}
