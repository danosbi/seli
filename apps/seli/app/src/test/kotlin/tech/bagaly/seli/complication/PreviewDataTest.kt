package tech.bagaly.seli.complication

import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Aperçu du cadran dans le sélecteur (revue du 01/12, BC22) : un seul exemple cohérent — Asr 15:42, puis Maghrib,
 * « Jours blancs » le 14 Rajab, décor hors Ramadan — et plus « Icha » après « Asr » ni « Ramadan · jour 12 » à
 * côté de « 18 Joumada II ».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class PreviewDataTest {

    private fun long(service: SeliComplicationService): String {
        val data = service.getPreviewData(ComplicationType.LONG_TEXT) as LongTextComplicationData
        return data.text.getTextAt(RuntimeEnvironment.getApplication().resources, java.time.Instant.now()).toString()
    }

    @Test
    fun `exemples coherents entre eux`() {
        assertTrue(long(Robolectric.buildService(NextPrayerService::class.java).create().get()).contains("Asr"))
        assertTrue(long(Robolectric.buildService(FollowingPrayerService::class.java).create().get()).startsWith("Maghrib"))
        assertTrue(long(Robolectric.buildService(SpecialDayService::class.java).create().get()) == "Jours blancs")
        assertTrue(long(Robolectric.buildService(HijriDateService::class.java).create().get()).startsWith("14 Rajab"))
    }
}
