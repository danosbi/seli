package tech.bagaly.seli.core.qibla

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Références : cap initial du grand cercle vers la Kaaba, calculé indépendamment d'Adhan par
 * `tools/seli/qibla_reference.py` (formule « Bearing » de https://www.movable-type.co.uk/scripts/latlong.html).
 * Mêmes valeurs que les tests publiés d'Adhan (Paris 119,163°, Londres 118,987°, New York 58,48°).
 */
class QiblaTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(
        "paris, 48.8566, 2.3522, 119.163",
        "bamako, 12.6392, -8.0029, 72.341",
        "dakar, 14.6928, -17.4467, 73.927",
        "london, 51.5074, -0.1278, 118.987",
        "new_york, 40.7128, -74.0060, 58.482",
        "jakarta, -6.2088, 106.8456, 295.152",
        "sydney, -33.8688, 151.2093, 277.500",
        "oslo, 59.9139, 10.7522, 139.028",
    )
    fun `direction de la Qibla a 0,01 degre pres`(city: String, lat: Double, lon: Double, expected: Double) {
        assertEquals(expected, Qibla.bearing(lat, lon), 0.01, city)
    }

    @Test
    fun `distance Paris - La Mecque, environ 4 500 km`() {
        assertEquals(4500.0, Qibla.distanceKm(48.8566, 2.3522), 50.0)
    }

    @Test
    fun `angle de la fleche selon le cap de la montre`() {
        assertEquals(119.0, Qibla.pointerAngle(119.0, 0.0), 1e-9)
        assertEquals(0.0, Qibla.pointerAngle(119.0, 119.0), 1e-9)
        assertEquals(339.0, Qibla.pointerAngle(119.0, 140.0), 1e-9)
        assertEquals(10.0, Qibla.pointerAngle(5.0, 355.0), 1e-9)
        assertTrue(Qibla.isAligned(119.0, 116.0))
        assertTrue(Qibla.isAligned(2.0, 358.0))
        assertFalse(Qibla.isAligned(119.0, 100.0))
    }

    @Test
    fun `lissage du cap - passe par le nord sans faire le tour`() {
        // De 350° vers 10° : le cap avance de 20 % de 20°, soit 354°, et non vers 278°.
        assertEquals(354.0, Qibla.smoothHeading(350.0, 10.0), 1e-9)
        assertEquals(6.0, Qibla.smoothHeading(10.0, 350.0), 1e-9)
        assertEquals(42.0, Qibla.smoothHeading(null, 42.0), 1e-9)
    }
}
