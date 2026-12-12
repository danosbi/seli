package tech.bagaly.seli.phone

import android.os.Looper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncMessage
import tech.bagaly.seli.phone.link.Link
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchState
import java.time.Duration
import java.time.ZoneId

/** File des demandes : demandes nombreuses ou en route pendant le délai d'une autre (revue du 12/12, 5e tour). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncQueueTest {

    /** Liaison simulée : un envoi à la fois (comme WatchLink), durée et résultat réglables par envoi. */
    private class SlowLink : Link {
        val states = MutableSharedFlow<WatchState?>(replay = 1)
        val sent = mutableListOf<Pair<String, String>>()
        val plan = ArrayDeque<Pair<Long, Boolean>>()
        private val lock = Mutex()
        override fun states(): Flow<WatchState?> = states
        override fun reachabilityChanges(): Flow<Unit> = emptyFlow()
        override suspend fun status() = LinkStatus.CONNECTED
        override suspend fun watchesWithoutSeli() = emptyList<String>()
        override suspend fun send(path: String, payload: ByteArray): Boolean = lock.withLock {
            val (ms, ok) = plan.removeFirstOrNull() ?: (0L to true)
            delay(ms)
            if (ok) sent += path to payload.toString(Charsets.UTF_8)
            ok
        }
        fun id(i: Int) = SyncMessage.unwrap(sent[i].second).first
    }

    private val start = SeliSettings(place = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR"), onboardingDone = true)
    private val link = SlowLink()
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun vm(): PhoneViewModel {
        link.states.tryEmit(WatchState(start, 100021))
        return PhoneViewModel(RuntimeEnvironment.getApplication(), link).also { idle() }
    }

    /**
     * Neuf interrupteurs touchés vite (l'écran Réglages n'attend pas la confirmation) ; la montre les applique tous,
     * le téléphone ne lit que l'état final, qui porte les 8 derniers résultats ([SyncMessage.RECENT]).
     */
    @Test
    fun `neuf demandes appliquees, etat final lu - aucune erreur attendue`() {
        val vm = vm()
        val done = BooleanArray(9)
        repeat(9) { i -> vm.update({ it.copy(eveQuestion = !it.eveQuestion) }) { done[i] = true } }
        idle()
        assertEquals(9, link.sent.size)
        var watch = start
        var recent = ""
        for (i in 0 until 9) {
            watch = SettingsCodec.applyPatch(watch, SyncMessage.unwrap(link.sent[i].second).second)
            recent = SyncMessage.record(recent, link.id(i), "")
        }
        link.states.tryEmit(WatchState(watch, 100021, recent))
        idle()
        assertEquals("état affiché juste", watch.eveQuestion, vm.watch!!.settings.eveQuestion)
        assertTrue("toutes appliquées : chaque rappel attendu (le 1er : ${done[0]})", done.all { it })
        assertNull("aucune erreur attendue, obtenu : ${vm.error?.let { RuntimeEnvironment.getApplication().getString(it) }}", vm.error)
    }

    /**
     * A part et attend son écho ; B ne part pas (8 s + 8 s de délai) ; C attend derrière B puis part. Le délai de A
     * (12 + 9 s) tombe pendant l'envoi de C : C est abandonné (« non confirmé », état réel affiché)… puis part quand
     * même, et la montre l'applique.
     */
    @Test
    fun `demande en route abandonnee par le delai d'une autre - elle part quand meme`() {
        val vm = vm()
        link.plan += 0L to true      // A
        link.plan += 16_000L to false // B : échec après 16 s
        link.plan += 10_000L to true  // C : part à 26 s
        var cSent = false
        vm.update({ it.copy(eveQuestion = !it.eveQuestion) })
        vm.update({ it.copy(mondayThursdayFast = !it.mondayThursdayFast) })
        vm.sendTimetable(null) { cSent = true }
        idle(27_500)
        // C est parti (à 26 s) ; la montre l'applique et publie son résultat.
        assertEquals("C envoyé à la montre", 2, link.sent.size)
        link.states.tryEmit(WatchState(start, 100021, link.id(1)))
        idle()
        assertTrue("C fait sur la montre mais jamais cru fait par le téléphone", cSent)
    }

    /**
     * 6e tour : un envoi qui se termine par une CancellationException qui n'est pas un délai (tâche des services Google
     * annulée : `Task.await()` lève CancellationException, que WatchLink relance). La demande ne doit pas rester en
     * attente pour toujours, boutons d'envoi bloqués.
     */
    @Test
    fun `envoi annule par les services Google - la demande ne reste pas en attente`() {
        val cancelling = object : Link by link {
            override suspend fun send(path: String, payload: ByteArray): Boolean =
                throw kotlinx.coroutines.CancellationException("Task was cancelled normally.")
        }
        link.states.tryEmit(WatchState(start, 100021))
        val vm = PhoneViewModel(RuntimeEnvironment.getApplication(), cancelling).also { idle() }
        vm.update({ it.copy(eveQuestion = !it.eveQuestion) })
        idle(60_000)
        assertTrue("toujours « en cours d'envoi » une minute après", !vm.sending)
        assertEquals("état réel de la montre", start.eveQuestion, vm.watch!!.settings.eveQuestion)
        assertTrue("un message attendu", vm.error != null)
    }
}
