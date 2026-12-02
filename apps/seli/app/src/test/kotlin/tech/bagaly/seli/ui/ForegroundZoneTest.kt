package tech.bagaly.seli.ui

import android.location.Location
import android.os.Looper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.today.cityTimeDiffers
import java.time.ZoneId
import java.util.TimeZone

/**
 * Voyage avec l'appli restée ouverte (revue du 01/12, BC11 ; décision du 01/12, BC32). Au retour au premier plan dans
 * un autre fuseau, en position automatique, la position est relue :
 * - position fraîche obtenue → nouveau lieu, dans le fuseau de la montre ;
 * - aucune position fraîche → le lieu d'avant **garde son fuseau** (horaires justes, à son heure, avec la note
 *   « Horaires à l'heure de Paris ») et le bouton « Actualiser la position » reste proposé ;
 * - ville choisie → fuseau de la ville, rien n'est relu.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ForegroundZoneTest {

    private val original = TimeZone.getDefault()
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")

    @After
    fun restore() = TimeZone.setDefault(original)

    private fun settle() = repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }

    private fun fix(lat: Double, lon: Double) = Location("test").apply { latitude = lat; longitude = lon }

    /** Appli à Paris, puis arrivée à Bamako, l'appli restée ouverte ; [fix] : position lue au retour. */
    private fun afterTrip(mode: LocationMode, fix: Location?, refreshButton: Boolean = false): SeliViewModel {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = mode, place = paris, locationCheckedAt = System.currentTimeMillis()) } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        var asked = 0
        vm.readLocation = { asked++; fix }
        settle()
        assertEquals(ZoneId.of("Europe/Paris"), vm.settings.value?.place?.zoneId)
        assertFalse(vm.travelPending.value)
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Bamako"))
        if (refreshButton) vm.refreshLocationNow() else vm.onForeground()
        settle()
        // La lecture continue en tâche de fond (base des villes, écriture des réglages) : on attend sa fin.
        var waited = 0
        while (vm.locating.value && waited < 200) { settle(); waited++ }
        settle()
        if (mode == LocationMode.AUTOMATIC) assertEquals("position lue une fois", 1, asked) else assertEquals(0, asked)
        return vm
    }

    @Test
    fun `position automatique - position fraiche, nouveau lieu dans le fuseau de la montre`() {
        val vm = afterTrip(LocationMode.AUTOMATIC, fix(12.6392, -8.0029))
        val place = vm.settings.value!!.place!!
        assertEquals(ZoneId.of("Africa/Bamako"), place.zoneId)
        assertEquals(12.6392, place.latitude, 1e-6)
        assertFalse(vm.travelPending.value)
    }

    @Test
    fun `position automatique - sans position fraiche, le lieu d'avant garde son fuseau (BC32)`() {
        val vm = afterTrip(LocationMode.AUTOMATIC, fix = null)
        val place = vm.settings.value!!.place!!
        assertEquals("horaires de Paris à l'heure de Paris", ZoneId.of("Europe/Paris"), place.zoneId)
        assertEquals("Paris", place.name)
        assertTrue("bouton « Actualiser la position » proposé", vm.travelPending.value)
        // La note de l'écran Aujourd'hui s'affiche : « Horaires à l'heure de Paris (UTC+1) ».
        assertTrue(cityTimeDiffers(place.zoneId, ZoneId.of("Africa/Bamako")))
    }

    @Test
    fun `bouton Actualiser la position - relit tout de suite`() {
        val vm = afterTrip(LocationMode.AUTOMATIC, fix(12.6392, -8.0029), refreshButton = true)
        assertEquals(ZoneId.of("Africa/Bamako"), vm.settings.value!!.place!!.zoneId)
        assertFalse(vm.travelPending.value)
    }

    @Test
    fun `changement de fuseau sans deplacement - le fuseau suit la montre`() {
        val vm = afterTrip(LocationMode.AUTOMATIC, fix(48.8570, 2.3530))
        val place = vm.settings.value!!.place!!
        assertEquals(ZoneId.of("Africa/Bamako"), place.zoneId)
        assertEquals(48.8566, place.latitude, 1e-6)
    }

    @Test
    fun `ville choisie - fuseau de la ville garde, rien n'est relu`() {
        val vm = afterTrip(LocationMode.CITY, fix(12.6392, -8.0029))
        assertEquals(ZoneId.of("Europe/Paris"), vm.settings.value!!.place!!.zoneId)
        assertFalse(vm.travelPending.value)
    }

    private fun waitIdle(vm: SeliViewModel) {
        settle()
        var waited = 0
        while (vm.locating.value && waited < 200) { settle(); waited++ }
        settle()
    }

    /** Revue du 02/12 : la ville choisie pendant une lecture de position n'est pas écrasée par la position lue. */
    @Test
    fun `ville choisie pendant la lecture - pas ecrasee`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = paris, locationCheckedAt = 0L) } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        vm.readLocation = { gate.await(); fix(12.6392, -8.0029) }
        settle()
        vm.refreshLocationNow()
        settle()
        val makkah = Place(21.3891, 39.8579, ZoneId.of("Asia/Riyadh"), "Makkah", "SA")
        runBlocking { app.seli.settings.update { it.copy(locationMode = LocationMode.CITY, place = makkah) } }
        gate.complete(Unit)
        waitIdle(vm)
        assertEquals("Makkah", vm.settings.value!!.place!!.name)
        assertEquals(ZoneId.of("Asia/Riyadh"), vm.settings.value!!.place!!.zoneId)
    }

    /** Revue du 02/12 : sans position obtenue, nouvel essai dans 30 min (et non « vérifié » pour 6 h). */
    @Test
    fun `aucune position - nouvel essai dans 30 min`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = paris, locationCheckedAt = 0L) } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        vm.readLocation = { null }
        val before = System.currentTimeMillis()
        vm.onForeground()
        waitIdle(vm)
        val checked = vm.settings.value!!.locationCheckedAt
        val retryAt = checked + tech.bagaly.seli.core.settings.SeliSettings.LOCATION_REFRESH_MS
        assertTrue("nouvel essai vers 30 min : ${(retryAt - before) / 60000} min", retryAt - before in 25 * 60_000L..35 * 60_000L)
    }

    /** Revue du 02/12 : fuseau changé appli ouverte → position relue sans attendre la réouverture. */
    @Test
    fun `fuseau change appli ouverte - position relue`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = paris, locationCheckedAt = System.currentTimeMillis()) } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        var asked = 0
        vm.readLocation = { asked++; fix(12.6392, -8.0029) }
        settle()
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Bamako"))
        app.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_TIMEZONE_CHANGED))
        waitIdle(vm)
        assertEquals(1, asked)
        assertEquals(ZoneId.of("Africa/Bamako"), vm.settings.value!!.place!!.zoneId)
    }
}
