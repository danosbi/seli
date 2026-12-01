package tech.bagaly.seli.ui

import android.os.Looper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.seli
import java.time.ZoneId
import java.util.TimeZone

/**
 * Voyage avec l'appli restée ouverte (revue du 01/12, BC11) : au retour au premier plan, l'écran suit le nouveau
 * fuseau de la montre en position automatique, et garde celui de la ville pour une ville choisie.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ForegroundZoneTest {

    private val original = TimeZone.getDefault()

    @After
    fun restore() = TimeZone.setDefault(original)

    private fun settle() = repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }

    private fun zoneAfterTrip(mode: LocationMode): ZoneId {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        val app = RuntimeEnvironment.getApplication()
        runBlocking {
            app.seli.settings.update {
                it.copy(onboardingDone = true, locationMode = mode, place = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR"))
            }
        }
        val vm = SeliViewModel(app)
        settle()
        assertEquals(ZoneId.of("Europe/Paris"), vm.settings.value?.place?.zoneId)
        // Arrivée à Bamako, l'appli était restée ouverte en arrière-plan.
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Bamako"))
        vm.onForeground()
        settle()
        return vm.settings.value!!.place!!.zoneId
    }

    @Test
    fun `position automatique - nouveau fuseau au retour`() {
        assertEquals(ZoneId.of("Africa/Bamako"), zoneAfterTrip(LocationMode.AUTOMATIC))
    }

    @Test
    fun `ville choisie - fuseau de la ville garde`() {
        assertEquals(ZoneId.of("Europe/Paris"), zoneAfterTrip(LocationMode.CITY))
    }
}
