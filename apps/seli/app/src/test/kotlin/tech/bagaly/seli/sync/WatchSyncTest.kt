package tech.bagaly.seli.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.settings.SettingsRepository
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Messages du téléphone reçus par la montre (appli compagnon, 12/12) : réglages, calendrier, demande d'état. */
class WatchSyncTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")

    private fun <T> withRepo(dir: File, block: suspend (SettingsRepository, () -> Int) -> T): T {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var changes = 0
        return try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { File(dir, "s.preferences_pb") }
            runBlocking { block(SettingsRepository(store) { changes++ }) { changes } }
        } finally {
            scope.cancel()
        }
    }

    private val timetable = MosqueTimetable(
        "Mosquée de Niort", niort.latitude, niort.longitude,
        mapOf(LocalDate.of(2026, 12, 12) to PrayerKind.entries.associateWith { LocalTime.of(6 + it.ordinal * 2, 5) }),
    )

    @Test
    fun `reglages modifies - appliques, et etat republie par le rappel du depot`(@TempDir dir: File) = withRepo(dir) { repo, changes ->
        repo.update { it.copy(place = niort, onboardingDone = true) }
        val before = SeliSettings(place = niort, onboardingDone = true)
        val patch = SettingsCodec.patch(before, before.copy(calc = before.calc.copy(method = Method.MF12)))
        val again = WatchSync.receive(repo, SyncPaths.SETTINGS, patch.toByteArray())
        assertFalse(again, "le rappel du dépôt republie déjà l'état")
        assertEquals(Method.MF12, repo.readOrNull()!!.calc.method)
        assertEquals(niort, repo.readOrNull()!!.place, "les autres réglages ne bougent pas")
        assertEquals(2, changes())
    }

    @Test
    fun `calendrier recu, puis retire`(@TempDir dir: File) = withRepo(dir) { repo, _ ->
        WatchSync.receive(repo, SyncPaths.TIMETABLE, timetable.encode().toByteArray())
        assertEquals(timetable, repo.readOrNull()!!.timetable)
        WatchSync.receive(repo, SyncPaths.TIMETABLE, ByteArray(0))
        assertNull(repo.readOrNull()!!.timetable)
    }

    @Test
    fun `calendrier illisible - celui de la montre est garde et l'etat republie`(@TempDir dir: File) = withRepo(dir) { repo, _ ->
        WatchSync.receive(repo, SyncPaths.TIMETABLE, timetable.encode().toByteArray())
        assertTrue(WatchSync.receive(repo, SyncPaths.TIMETABLE, "n'importe quoi".toByteArray()))
        assertEquals(timetable, repo.readOrNull()!!.timetable)
    }

    @Test
    fun `demande d'etat - republication, chemin inconnu - rien`(@TempDir dir: File) = withRepo(dir) { repo, changes ->
        assertTrue(WatchSync.receive(repo, SyncPaths.HELLO, ByteArray(0)))
        assertFalse(WatchSync.receive(repo, "/seli/autre", "x".toByteArray()))
        assertEquals(0, changes())
    }

    @Test
    fun `etat publie - reglages lisibles par le telephone, calendrier compris`() {
        val s = SeliSettings(place = niort, onboardingDone = true, timetable = timetable)
        val state = WatchSync.state(s, 10002)
        assertEquals(10002L, state[SyncPaths.KEY_VERSION])
        assertEquals(niort, SettingsCodec.decode(state[SyncPaths.KEY_SETTINGS] as String)!!.place)
        assertEquals(timetable, MosqueTimetable.decode(state[SyncPaths.KEY_TIMETABLE] as String))
    }
}
