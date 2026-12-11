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
 * carte propose de mettre à jour la ville (« Garder » la masque jusqu'au prochain changement). Dans les deux modes
 * (position automatique ou ville choisie), rien n'est relu tant que la carte attend : l'utilisateur décide (décision
 * du 05/12 au soir, question 2).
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
    private val dakar = Place(14.6928, -17.4467, ZoneId.of("Africa/Dakar"), "Dakar", "SN")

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
    fun `position automatique - Niort, montre sur Bamako - horaires et etiquette de Niort, carte, rien relu`() {
        val (vm, asked) = trip(LocationMode.AUTOMATIC, niort, "Europe/Paris", "Africa/Bamako", found(niort))
        assertEquals("pas de relecture automatique : l'utilisateur décide", 0, asked)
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
        assertTrue("fuseau changé : la carte demande quoi faire", vm.zoneChange.value)
    }

    @Test
    fun `position automatique - Bamako, montre sur Paris - etiquette UTC+0`() {
        val (vm, asked) = trip(LocationMode.AUTOMATIC, bamako, "Africa/Bamako", "Europe/Paris", found(bamako))
        assertEquals(0, asked)
        val place = vm.settings.value!!.place!!
        assertEquals(bamakoZone, place.zoneId)
        assertEquals("UTC+0", utcOffset(place.zoneId, Instant.parse("2026-12-04T12:00:00Z")))
        assertTrue(vm.zoneChange.value)
    }

    @Test
    fun `position automatique - arrivee a Dakar - le lieu ne change pas seul, la carte attend`() {
        val (vm, asked) = trip(LocationMode.AUTOMATIC, niort, "Europe/Paris", "Africa/Dakar", found(dakar))
        assertEquals(0, asked)
        assertEquals("Niort", vm.settings.value!!.place!!.name)
        assertTrue(vm.zoneChange.value)
    }

    @Test
    fun `position automatique - relecture des 6 h suspendue tant que la carte attend, reprise apres Garder`() {
        val (vm, asked) = trip(LocationMode.AUTOMATIC, niort, "Europe/Paris", "Africa/Bamako", found(niort))
        assertEquals(0, asked)
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(locationCheckedAt = 0L) } }
        var reads = 0
        vm.readLocation = { reads++; found(niort) }
        vm.onForeground()
        waitIdle(vm)
        assertEquals("position de plus de 6 h, carte en attente : rien n'est relu", 0, reads)
        vm.keepCity()
        settle()
        vm.onForeground()
        waitIdle(vm)
        assertEquals("après « Garder » : relecture des 6 h reprise", 1, reads)
        assertEquals(paris, vm.settings.value!!.place!!.zoneId)
        assertFalse(vm.zoneChange.value)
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
    fun `ville choisie - Dakar puis montre sur Bamako, meme heure - pas de carte`() {
        // Dakar (UTC+0) choisie, montre passée sur Bamako (UTC+0) : autre fuseau, même heure, rien à signaler. (Casablanca,
        // utilisée jusqu'au 05/12, n'est à UTC+0 qu'à partir de tzdata 2026e : le test dépendait de la base du JDK.)
        val (vm, _) = trip(LocationMode.CITY, dakar, "Africa/Dakar", "Africa/Bamako", null)
        assertFalse(vm.zoneChange.value)
    }

    @Test
    fun `fuseau pris autrefois sur la montre - corrige a la relecture des 6 h`() {
        // Réglages d'avant le 05/12 : Niort enregistré à l'heure de Bamako après un essai de voyage, montre sur Bamako.
        device("Africa/Bamako")
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = niort.copy(zoneId = bamakoZone), locationCheckedAt = 0L, zoneAcknowledged = null) } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        vm.readLocation = { found(niort) }
        vm.onForeground()
        waitIdle(vm)
        assertEquals(paris, vm.settings.value!!.place!!.zoneId)
        assertTrue("Niort à l'heure de Paris, montre sur Bamako : la carte le signale", vm.zoneChange.value)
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

    /** Cahier 18.4 : jamais de lecture de la position sans écran visible (revue du 11/12). */
    @Test
    fun `fuseau annonce, appli en arriere-plan - la position n'est pas lue`() {
        device("Europe/Paris")
        val app = RuntimeEnvironment.getApplication()
        runBlocking { app.seli.settings.update { it.copy(onboardingDone = true, locationMode = LocationMode.AUTOMATIC, place = niort, locationCheckedAt = 0L, zoneAcknowledged = "Europe/Paris") } }
        val vm = SeliViewModel(app)
        vm.canLocate = { true }
        var reads = 0
        vm.readLocation = { reads++; LocationReader.Result.NotFound }
        settle()
        fun announce(zone: String) {
            app.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_TIMEZONE_CHANGED).putExtra(android.content.Intent.EXTRA_TIMEZONE, zone))
            waitIdle(vm)
        }
        announce("Europe/Brussels")
        assertEquals(0, reads)
        vm.onForeground()
        waitIdle(vm)
        assertEquals("au retour dans l'appli", 1, reads)
        vm.onBackground()
        runBlocking { app.seli.settings.update { it.copy(locationCheckedAt = 0L) } }
        settle()
        announce("Europe/Paris")
        assertEquals(1, reads)
        assertEquals(paris, vm.zone.value)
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
