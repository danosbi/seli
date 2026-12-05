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
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.geo.LocationReader
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.today.cityTimeDiffers
import tech.bagaly.seli.ui.today.utcOffset
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * Voyage (recette du 04/12, points 1 et 2 ; décisions du 05/12, = BC32) : les horaires d'un lieu sont **toujours à
 * l'heure de ce lieu** et l'étiquette donne le décalage **du lieu** ; après un changement de fuseau de la montre, une
 * carte propose de mettre à jour la ville (« Garder » la masque jusqu'au prochain changement).
 *
 * Défaut trouvé : en position automatique, une position relue au même endroit faisait prendre au lieu le fuseau de la
 * montre (Niort passait à l'heure de Bamako : Fajr 06:12 au lieu de 07:12, étiquette « Niort (UTC) »).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ForegroundZoneTest {

    private val original = TimeZone.getDefault()
    private val paris = ZoneId.of("Europe/Paris")
    private val bamakoZone = ZoneId.of("Africa/Bamako")
    private val niort = Place(46.3221052, -0.4758444, paris, "Niort", "FR") // mosquée ACMDS (Mawaqit)
    private val bamako = Place(12.6392, -8.0029, bamakoZone, "Bamako", "ML")
    private val newYork = Place(40.7128, -74.0060, ZoneId.of("America/New_York"), "New York", "US")
    private val casablanca = Place(33.5731, -7.5898, ZoneId.of("Africa/Casablanca"), "Casablanca", "MA")

    @After
    fun restore() = TimeZone.setDefault(original)

    private fun settle() = repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }

    private fun waitIdle(vm: SeliViewModel) {
        settle()
        var waited = 0
        while (vm.locating.value && waited < 200) { settle(); waited++ }
        settle()
    }

    private fun found(place: Place) = LocationReader.Result.Found(Location("test").apply { latitude = place.latitude; longitude = place.longitude })

    private fun device(zone: String) = TimeZone.setDefault(TimeZone.getTimeZone(zone))

    /**
     * Lieu [place] choisi (ou trouvé) avec la montre sur [before], puis montre passée sur [after] ; [read] : issue de
     * la lecture de la position au retour (position automatique seulement).
     */
    private fun trip(mode: LocationMode, place: Place, before: String, after: String, read: LocationReader.Result?): Pair<SeliViewModel, Int> {
        device(before)
        val app = RuntimeEnvironment.getApplication()
        runBlocking {
            app.seli.settings.update {
                it.copy(onboardingDone = true, locationMode = mode, place = place, locationCheckedAt = System.currentTimeMillis(), zoneAcknowledged = before)
            }
        }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        var asked = 0
        vm.readLocation = { asked++; read ?: LocationReader.Result.NotFound }
        settle()
        assertFalse("avant le changement de fuseau : pas de carte", vm.zoneChange.value)
        device(after)
        vm.onForeground()
        waitIdle(vm)
        return vm to asked
    }

    @Test
    fun `position automatique - Niort, montre sur Bamako, position a Niort - horaires et etiquette de Niort`() {
        val (vm, asked) = trip(LocationMode.AUTOMATIC, niort, "Europe/Paris", "Africa/Bamako", found(niort))
        assertEquals("position relue après le changement de fuseau", 1, asked)
        val place = vm.settings.value!!.place!!
        assertEquals("Niort reste à l'heure de Paris", paris, place.zoneId)
        assertEquals("Niort", place.name)
        val winter = Instant.parse("2026-12-04T12:00:00Z")
        assertTrue(cityTimeDiffers(place.zoneId, bamakoZone, winter))
        assertEquals("UTC+1", utcOffset(place.zoneId, winter))
        // Fajr du 04/12 avec les réglages de Daouda (Musulmans de France, Fajr −4) : 07:12 à la mosquée, 07:11 dans Seli
        // (minute inférieure) ; à l'heure de Niort, et non 06:1x (heure de Bamako, défaut de la recette).
        val day = PrayerCalculator.compute(LocalDate.of(2026, 12, 4), place, CalcSettings(method = Method.MF12, adjustments = mapOf(PrayerKind.FAJR to -4)))!!
        assertEquals("07:11", day[PrayerKind.FAJR].instant.atZone(place.zoneId).toLocalTime().toString())
        assertTrue("même ville, fuseau changé : la carte demande quoi faire", vm.zoneChange.value)
    }

    @Test
    fun `position automatique - Bamako, montre sur Paris, position a Bamako - etiquette UTC+0`() {
        val (vm, _) = trip(LocationMode.AUTOMATIC, bamako, "Africa/Bamako", "Europe/Paris", found(bamako))
        val place = vm.settings.value!!.place!!
        assertEquals(bamakoZone, place.zoneId)
        assertEquals("UTC+0", utcOffset(place.zoneId, Instant.parse("2026-12-04T12:00:00Z")))
        assertTrue(vm.zoneChange.value)
    }

    @Test
    fun `position automatique - arrivee a Casablanca - nouveau lieu a son heure, plus de carte`() {
        val (vm, _) = trip(LocationMode.AUTOMATIC, niort, "Europe/Paris", "Africa/Casablanca", found(casablanca))
        val place = vm.settings.value!!.place!!
        assertEquals(ZoneId.of("Africa/Casablanca"), place.zoneId)
        assertEquals(33.5731, place.latitude, 1e-6)
        assertFalse("lieu trouvé dans le fuseau de la montre : question réglée", vm.zoneChange.value)
    }

    @Test
    fun `position automatique - sans position, le lieu garde son fuseau et la carte reste`() {
        val (vm, _) = trip(LocationMode.AUTOMATIC, niort, "Europe/Paris", "America/New_York", LocationReader.Result.Disabled)
        assertEquals(paris, vm.settings.value!!.place!!.zoneId)
        assertTrue(vm.zoneChange.value)
    }

    @Test
    fun `ville choisie - New York, montre sur Paris - rien n'est relu, carte, Garder la masque jusqu'au prochain changement`() {
        val (vm, asked) = trip(LocationMode.CITY, newYork, "America/New_York", "Europe/Paris", found(niort))
        assertEquals(0, asked)
        assertEquals(ZoneId.of("America/New_York"), vm.settings.value!!.place!!.zoneId)
        assertTrue(vm.zoneChange.value)
        vm.keepCity()
        settle()
        assertFalse("Garder New York", vm.zoneChange.value)
        assertEquals("Europe/Paris", vm.settings.value!!.zoneAcknowledged)
        // Nouveau changement de fuseau : la carte revient.
        device("Asia/Tokyo")
        vm.onForeground()
        waitIdle(vm)
        assertTrue(vm.zoneChange.value)
    }

    @Test
    fun `ville choisie - Casablanca et Niort a la meme heure en hiver - pas de carte`() {
        // Casablanca (UTC+0 depuis le 20/09/2026) choisie à Bamako (UTC+0) : rien à signaler.
        val (vm, _) = trip(LocationMode.CITY, casablanca, "Africa/Casablanca", "Africa/Bamako", null)
        assertFalse(vm.zoneChange.value)
    }

    @Test
    fun `fuseau pris autrefois sur la montre - corrige a la relecture`() {
        // Réglages d'avant le 05/12 : Niort enregistré à l'heure de Bamako après un essai de voyage.
        device("Europe/Paris")
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = niort.copy(zoneId = bamakoZone), locationCheckedAt = 0L, zoneAcknowledged = null) } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        vm.readLocation = { found(niort) }
        vm.onForeground()
        waitIdle(vm)
        assertEquals(paris, vm.settings.value!!.place!!.zoneId)
        assertFalse(vm.zoneChange.value)
    }

    /** L'étiquette apparaît tout de suite : le fuseau annoncé est appliqué avant même qu'Android ne le fasse. */
    @Test
    fun `fuseau annonce - applique tout de suite`() {
        device("Europe/Paris")
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.CITY, place = niort, zoneAcknowledged = "Europe/Paris") } }
        val vm = SeliViewModel(app)
        settle()
        app.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_TIMEZONE_CHANGED).putExtra(android.content.Intent.EXTRA_TIMEZONE, "Africa/Bamako"))
        waitIdle(vm)
        assertEquals(bamakoZone, vm.zone.value)
        assertTrue(vm.zoneChange.value)
    }

    /** Revue du 02/12 : la ville choisie pendant une lecture de position n'est pas écrasée par la position lue. */
    @Test
    fun `ville choisie pendant la lecture - pas ecrasee`() {
        device("Europe/Paris")
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = niort, locationCheckedAt = 0L) } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        vm.readLocation = { gate.await(); found(bamako) }
        settle()
        vm.onForeground()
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
        device("Europe/Paris")
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = niort, locationCheckedAt = 0L, zoneAcknowledged = "Europe/Paris") } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        vm.readLocation = { LocationReader.Result.NotFound }
        val before = System.currentTimeMillis()
        vm.onForeground()
        waitIdle(vm)
        val checked = vm.settings.value!!.locationCheckedAt
        val retryAt = checked + tech.bagaly.seli.core.settings.SeliSettings.LOCATION_REFRESH_MS
        assertTrue("nouvel essai vers 30 min : ${(retryAt - before) / 60000} min", retryAt - before in 25 * 60_000L..35 * 60_000L)
    }
}
