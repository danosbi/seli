package tech.bagaly.seli.geo

import android.location.Location
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Essai de voyage du 01/12 sur emulator-5554 : après un changement de fuseau, la position connue de la ville de
 * départ (moins de 6 h) ne doit plus être reprise ; seule une position de moins de 30 min l'est.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocationAfterTravelTest {

    private val minute = 60_000_000_000L
    private val now = 1_000 * minute

    private fun at(name: String, minutesAgo: Long) = Location(name).apply {
        latitude = 48.8566
        longitude = 2.3522
        elapsedRealtimeNanos = now - minutesAgo * minute
    }

    @Test
    fun `position connue - 6 h au plus en temps normal, 30 min apres un voyage`() {
        val paris3h = at("paris", 180)
        assertEquals(paris3h, LocationReader.freshest(listOf(paris3h), now, 6 * 3600 * 1000L))
        assertNull(LocationReader.freshest(listOf(paris3h), now, 30 * 60 * 1000L))
        val recent = at("recente", 10)
        assertEquals(recent, LocationReader.freshest(listOf(paris3h, recent), now, 30 * 60 * 1000L))
    }
}
