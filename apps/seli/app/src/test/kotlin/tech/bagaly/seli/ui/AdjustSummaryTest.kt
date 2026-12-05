package tech.bagaly.seli.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind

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
}
