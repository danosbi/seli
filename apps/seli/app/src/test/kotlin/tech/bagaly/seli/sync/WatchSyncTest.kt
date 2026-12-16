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
import tech.bagaly.seli.core.sync.SyncMessage
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.settings.SettingsRepository
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    private fun msg(id: String, body: String) = SyncMessage.wrap(id, body).toByteArray()

    @Test
    fun `reglages modifies - appliques, surfaces et etat a refaire`(@TempDir dir: File) = withRepo(dir) { repo, changes ->
        repo.update { it.copy(place = niort, onboardingDone = true) }
        val before = SeliSettings(place = niort, onboardingDone = true)
        val patch = SettingsCodec.patch(before, before.copy(calc = before.calc.copy(method = Method.MF12)))
        assertEquals(WatchSync.Received.CHANGED, WatchSync.receive(repo, SyncPaths.SETTINGS, msg("a1", patch)))
        assertEquals(Method.MF12, repo.readOrNull()!!.calc.method)
        assertEquals(niort, repo.readOrNull()!!.place, "les autres réglages ne bougent pas")
        assertEquals(2, changes())
    }

    @Test
    fun `calendrier recu, puis retire`(@TempDir dir: File) = withRepo(dir) { repo, _ ->
        WatchSync.receive(repo, SyncPaths.TIMETABLE, msg("b1", timetable.encode()))
        assertEquals(timetable, repo.readOrNull()!!.timetable)
        WatchSync.receive(repo, SyncPaths.TIMETABLE, msg("b2", ""))
        assertNull(repo.readOrNull()!!.timetable)
    }

    @Test
    fun `calendrier illisible - celui de la montre est garde et l'etat republie`(@TempDir dir: File) = withRepo(dir) { repo, _ ->
        WatchSync.receive(repo, SyncPaths.TIMETABLE, msg("c1", timetable.encode()))
        assertEquals(WatchSync.Received.STATE, WatchSync.receive(repo, SyncPaths.TIMETABLE, msg("c2", "n'importe quoi")))
        assertEquals(timetable, repo.readOrNull()!!.timetable)
    }

    @Test
    fun `demande d'etat - republication, chemin inconnu - rien`(@TempDir dir: File) = withRepo(dir) { repo, changes ->
        assertEquals(WatchSync.Received.STATE, WatchSync.receive(repo, SyncPaths.HELLO, msg("d1", "")))
        assertEquals(WatchSync.Received.NONE, WatchSync.receive(repo, "/seli/autre", "x".toByteArray()))
        assertEquals(0, changes())
    }

    @Test
    fun `etat publie - reglages lisibles par le telephone, calendrier et numero de demande compris`() {
        val s = SeliSettings(place = niort, onboardingDone = true, timetable = timetable)
        val state = WatchSync.state(s, 100021, "e7")
        assertEquals(100021L, state[SyncPaths.KEY_VERSION])
        assertEquals("e7", state[SyncPaths.KEY_UPDATED])
        assertEquals(niort, SettingsCodec.decode(state[SyncPaths.KEY_SETTINGS] as String)!!.place)
        assertEquals(timetable, MosqueTimetable.decode(state[SyncPaths.KEY_TIMETABLE] as String))
    }

    @Test
    fun `enveloppe des messages - numero puis contenu, contenu sur plusieurs lignes garde`() {
        assertEquals("42" to "a\nb", SyncMessage.unwrap(SyncMessage.wrap("42", "a\nb")))
        assertEquals("" to "{}", SyncMessage.unwrap("{}"))
    }

    @Test
    fun `demande refusee - calendrier illisible ou champ inconnu, numero marque refuse`(@TempDir dir: File) = withRepo(dir) { repo, _ ->
        WatchSync.receive(repo, SyncPaths.TIMETABLE, msg("f1", timetable.encode()))
        assertEquals("", SyncMessage.outcomes(WatchSync.lastRequest)["f1"])
        WatchSync.receive(repo, SyncPaths.TIMETABLE, msg("f2", "seli-timetable-2;1;2"))
        assertEquals(SyncMessage.REFUSED, SyncMessage.outcomes(WatchSync.lastRequest)["f2"])
        // Un champ d'une version plus récente du téléphone, ou une valeur qu'elle seule connaît (nouvelle méthode) :
        // rien n'est appliqué à moitié (3e tour : les ajustements calculés pour cette méthode étaient appliqués).
        val before = repo.readOrNull()!!
        assertEquals(WatchSync.Received.STATE, WatchSync.receive(repo, SyncPaths.SETTINGS, msg("f3", """{"method":"mf12","champ_futur":1}""")))
        assertEquals(WatchSync.Received.STATE, WatchSync.receive(repo, SyncPaths.SETTINGS, msg("f4", """{"method":"future","adjustments":{"FAJR":3}}""")))
        assertEquals(before, repo.readOrNull())
        // Les résultats des dernières demandes restent publiés : l'écho de f5 ne masque pas le refus de f4.
        WatchSync.receive(repo, SyncPaths.SETTINGS, msg("f5", """{"imsak_minutes":15}"""))
        assertEquals(mapOf("f1" to "", "f2" to SyncMessage.REFUSED, "f3" to SyncMessage.REFUSED, "f4" to SyncMessage.REFUSED, "f5" to ""),
            SyncMessage.outcomes(WatchSync.lastRequest).filterKeys { it.startsWith("f") })
    }

    @Test
    fun `configuration terminee sur le telephone - accuse de reception, aucun reglage change`(@TempDir dir: File) = withRepo(dir) { repo, changes ->
        assertEquals(WatchSync.Received.STATE, WatchSync.receive(repo, SyncPaths.SETUP_DONE, msg("g1", "")))
        assertEquals("", SyncMessage.outcomes(WatchSync.lastRequest)["g1"])
        assertEquals(0, changes())
    }

    @Test
    fun `lieu choisi sur le telephone - pas de carte de changement de fuseau, un autre reglage n'y touche pas`(@TempDir dir: File) = withRepo(dir) { repo, _ ->
        val before = SeliSettings(zoneAcknowledged = "Asia/Tokyo")
        repo.update { before }
        WatchSync.receive(repo, SyncPaths.SETTINGS, msg("h1", SettingsCodec.patch(before, before.copy(imsakMinutes = 15))))
        assertEquals("Asia/Tokyo", repo.readOrNull()!!.zoneAcknowledged)
        val bamako = Place(12.65, -8.0, ZoneId.of("Africa/Bamako"), "Bamako", "ML")
        WatchSync.receive(repo, SyncPaths.SETTINGS, msg("h2", SettingsCodec.patch(before, before.copy(place = bamako))))
        assertEquals(bamako, repo.readOrNull()!!.place)
        assertEquals(ZoneId.systemDefault().id, repo.readOrNull()!!.zoneAcknowledged)
    }
}
