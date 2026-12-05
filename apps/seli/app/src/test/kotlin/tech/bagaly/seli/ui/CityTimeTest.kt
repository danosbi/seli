package tech.bagaly.seli.ui

import org.junit.jupiter.api.Test
import tech.bagaly.seli.ui.today.cityTimeDiffers
import tech.bagaly.seli.ui.today.utcOffset
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Voyage avec une ville choisie (essai du 01/12, point 9) : l'écran dit à quelle heure sont les horaires. */
class CityTimeTest {
    private val winter = Instant.parse("2026-12-01T18:00:00Z")
    private val summer = Instant.parse("2027-07-01T18:00:00Z")

    @Test
    fun `ville a l'heure de la montre - rien a dire`() {
        assertFalse(cityTimeDiffers(ZoneId.of("Europe/Paris"), ZoneId.of("Europe/Paris"), winter))
        // Dakar et Bamako : même heure, fuseaux différents.
        assertFalse(cityTimeDiffers(ZoneId.of("Africa/Dakar"), ZoneId.of("Africa/Bamako"), winter))
    }

    @Test
    fun `Paris choisie, montre a Bamako - signale`() {
        assertTrue(cityTimeDiffers(ZoneId.of("Europe/Paris"), ZoneId.of("Africa/Bamako"), winter))
        assertEquals("UTC+1", utcOffset(ZoneId.of("Europe/Paris"), winter))
        assertEquals("UTC+2", utcOffset(ZoneId.of("Europe/Paris"), summer))
        assertEquals("UTC+0", utcOffset(ZoneId.of("Africa/Bamako"), winter))
        assertEquals("UTC+5:30", utcOffset(ZoneId.of("Asia/Kolkata"), winter))
    }
}
