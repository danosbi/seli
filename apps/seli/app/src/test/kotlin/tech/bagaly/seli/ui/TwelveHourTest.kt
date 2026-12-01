package tech.bagaly.seli.ui

import android.provider.Settings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.calc.PrayerTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Format 12 h (décision du 01/12, BC27) : l'heure sans zéro initial, « AM » / « PM » à part (les surfaces l'écrivent
 * plus petit) ; en texte simple, une seule espace insécable U+00A0 entre les deux : le cadran coupe sur ce caractère
 * et sa police n'a pas l'espace fine U+202F.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class TwelveHourTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val zone = ZoneId.of("Europe/Paris")
    private fun at(h: Int, m: Int) = PrayerTime(ZonedDateTime.of(2026, 12, 1, h, m, 0, 0, zone).toInstant())

    @After
    fun reset() {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, null)
    }

    @Test
    fun `12 h - heure sans zero initial, AM PM a part`() {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "12")
        val labels = Labels(app)
        assertEquals(TimeParts("5:53", "AM"), labels.timeParts(at(5, 53), zone))
        assertEquals(TimeParts("12:53", "PM"), labels.timeParts(at(12, 53), zone))
        assertEquals("12:53 PM", labels.time(at(12, 53), zone))
        // Pire cas des colonnes du cadran : « ≈ 12:53 PM » ; le cadran retire les 3 derniers caractères.
        val approx = labels.time(PrayerTime(at(0, 53).instant, approximate = true), zone)
        assertEquals("PM".length + 1, approx.length - approx.lastIndexOf(' '))
        assertEquals(" AM", approx.takeLast(3).replace(' ', ' '))
    }

    @Test
    fun `24 h - inchange`() {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        val labels = Labels(app)
        assertEquals(TimeParts("05:53", null), labels.timeParts(at(5, 53), zone))
        assertEquals("17:53", labels.time(at(17, 53), zone))
    }
}
