package tech.bagaly.seli.phone

import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.phone.scan.MonthPage
import tech.bagaly.seli.phone.scan.PagesFile
import tech.bagaly.seli.phone.scan.ScanViewModel
import java.io.File
import java.time.Duration
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** 5e tour : pages du calendrier en cours (fichier gardé, relecture d'un mois). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScanViewModelTest {

    private val app = RuntimeEnvironment.getApplication()
    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val file = File(app.noBackupFilesDir, "calendrier-en-cours.txt")
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Attend la fin des tâches de fond (fil IO, puis retour sur le fil principal). */
    private fun settle(until: (() -> Boolean)? = null) {
        val probe = until != null
        repeat(if (probe) 600 else 100) {
            idle(50)
            if (until?.invoke() == true) return
            Thread.sleep(10)
        }
    }

    private fun page(verified: Boolean = false) = MonthPage(
        emptyList(), YearMonth.of(2027, 1),
        mapOf(1 to mapOf(PrayerKind.FAJR to LocalTime.of(6, 47))), emptySet(), verified,
    )

    private fun newVm(store: ViewModelStore): ScanViewModel =
        ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[ScanViewModel::class.java]

    @Test
    fun `mois verifie juste avant de quitter l'appli - garde dans le fichier`() {
        file.writeText(PagesFile.write(listOf(page()), niort))
        val store = ViewModelStore()
        val vm = newVm(store)
        vm.placeIs(niort)
        settle { vm.pages.size == 1 }
        assertEquals("page restaurée", 1, vm.pages.size)
        settle()
        vm.markVerified()
        assertTrue(vm.pages.single().verified)
        idle(100)
        // L'utilisateur quitte l'appli (retour) : le modèle est effacé moins de 300 ms après le changement.
        store.clear()
        settle()
        assertTrue("mois vérifié enregistré", PagesFile.read(file.readText()).single().verified)
    }

    @Test
    fun `calendrier pris par la montre puis appli quittee - les pages envoyees ne reviennent pas`() {
        file.writeText(PagesFile.write(listOf(page(verified = true)), niort))
        val store = ViewModelStore()
        val vm = newVm(store)
        vm.placeIs(niort)
        settle { vm.pages.size == 1 }
        assertEquals("page restaurée", 1, vm.pages.size)
        settle()
        vm.sent("Mosquée", vm.pages)
        assertEquals(0, vm.pages.size)
        idle(100)
        store.clear()
        settle()
        val store2 = ViewModelStore()
        val again = newVm(store2)
        settle()
        val back = again.pages.size
        store2.clear()
        settle()
        assertEquals("pages déjà envoyées revenues au lancement suivant", 0, back)
    }

    @Test
    fun `meme photo lue deux fois - le mois corrige est celui de la page affichee`() {
        file.writeText(PagesFile.write(listOf(page(), page()), niort))
        val store = ViewModelStore()
        val vm = newVm(store)
        vm.placeIs(niort)
        settle { vm.pages.size == 2 }
        assertEquals("pages restaurées", 2, vm.pages.size)
        vm.show(1)
        vm.changeMonth(1, YearMonth.of(2027, 2), SeliSettings(place = niort, onboardingDone = true))
        settle { vm.pages.any { it.month == YearMonth.of(2027, 2) } }
        assertEquals("page affichée (2e) corrigée", listOf(YearMonth.of(2027, 1), YearMonth.of(2027, 2)), vm.pages.map { it.month })
        store.clear()
        settle()
    }

    @Test
    fun `appli quittee pendant la lecture du fichier - pages gardees`() {
        file.writeText(PagesFile.write(listOf(page(verified = true)), niort))
        val store = ViewModelStore()
        val vm = newVm(store)
        vm.placeIs(niort)
        store.clear()
        settle()
        assertEquals("pages encore dans le fichier", 1, PagesFile.read(file.readText()).size)
    }

    /**
     * 6e tour : l'écriture différée (300 ms) part sur le fil IO juste avant que l'appli soit quittée, mais n'obtient le
     * verrou qu'après celle de onCleared (fil IO en retard, simulé en tenant le verrou du modèle). Elle ne doit pas
     * remettre dans le fichier un état plus ancien.
     */
    @Test
    fun `ecriture differee en retard apres onCleared - le fichier garde le dernier etat`() {
        file.writeText(PagesFile.write(listOf(page()), niort))
        val store = ViewModelStore()
        val vm = newVm(store)
        vm.placeIs(niort)
        settle { vm.pages.size == 1 }
        settle()
        vm.markVerified() // état A
        // Dans l'appli, Compose (GlobalSnapshotManager) signale les changements d'état ; ici, à la main.
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        synchronized(vm) {
            // 300 ms plus tard, l'écriture de A part sur le fil IO et attend le verrou.
            idle(350)
            Thread.sleep(200)
            // Case corrigée (état B) puis appli quittée tout de suite : onCleared écrit B.
            vm.set(1, PrayerKind.FAJR, LocalTime.of(6, 50))
            store.clear()
        }
        // Le fil IO reprend avec A.
        Thread.sleep(300)
        settle()
        val fajr = PagesFile.read(file.readText()).single().days[1]!![PrayerKind.FAJR]
        assertEquals("case corrigée juste avant de quitter", LocalTime.of(6, 50), fajr)
    }

    private val poitiers = Place(46.5802, 0.3404, ZoneId.of("Europe/Paris"), "Poitiers", "FR")

    @Test
    fun `ville du calendrier - celle de la montre par defaut, la ville choisie sinon`() {
        file.delete()
        val store = ViewModelStore()
        val vm = newVm(store)
        settle()
        assertEquals(poitiers, vm.cityFor(poitiers))
        vm.choose(niort)
        assertEquals("ville choisie (13/12)", niort, vm.cityFor(poitiers))
        // Calendrier envoyé : le suivant repart de la ville de la montre.
        vm.sent("Mosquée", vm.pages)
        assertEquals(poitiers, vm.cityFor(poitiers))
        store.clear()
        settle()
    }

    @Test
    fun `pages lues pour une autre ville que la montre - gardees avec leur ville`() {
        // Calendrier de Niort en cours de vérification, montre réglée sur Poitiers (décision du 13/12).
        file.writeText(PagesFile.write(listOf(page()), niort))
        val store = ViewModelStore()
        val vm = newVm(store)
        vm.placeIs(vm.cityFor(poitiers))
        settle { vm.pages.size == 1 }
        assertEquals("pages gardées", 1, vm.pages.size)
        assertEquals("ville des pages", niort, vm.cityFor(poitiers))
        // La ville affichée ne remet pas les pages à zéro.
        vm.placeIs(vm.cityFor(poitiers))
        assertEquals(1, vm.pages.size)
        store.clear()
        settle()
        file.delete()
    }

    @Test
    fun `autre ville choisie apres lecture - mois lus effaces`() {
        file.writeText(PagesFile.write(listOf(page()), niort))
        val store = ViewModelStore()
        val vm = newVm(store)
        vm.placeIs(vm.cityFor(niort))
        settle { vm.pages.size == 1 }
        vm.choose(poitiers)
        assertEquals(0, vm.pages.size)
        assertEquals(poitiers, vm.cityFor(niort))
        store.clear()
        settle()
        file.delete()
    }
}
