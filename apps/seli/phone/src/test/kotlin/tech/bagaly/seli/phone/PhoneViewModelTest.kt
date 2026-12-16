package tech.bagaly.seli.phone

import android.os.Looper
import org.robolectric.RuntimeEnvironment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncMessage
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.phone.link.Link
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchState
import java.time.Duration
import java.time.ZoneId

/** Envois du téléphone confirmés par l'écho de la montre (revue du 12/12). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhoneViewModelTest {

    private class FakeLink : Link {
        val states = MutableSharedFlow<WatchState?>(replay = 1)
        val sent = mutableListOf<Pair<String, String>>()
        var reachable = true
        override fun states(): Flow<WatchState?> = states
        override fun reachabilityChanges(): Flow<Unit> = emptyFlow()
        override suspend fun status() = if (reachable) LinkStatus.CONNECTED else LinkStatus.NO_WATCH
        override suspend fun watchesWithoutSeli() = emptyList<String>()
        override suspend fun send(path: String, payload: ByteArray): Boolean {
            if (!reachable) return false
            sent += path to payload.toString(Charsets.UTF_8)
            return true
        }

        /** Numéro de la dernière demande envoyée. */
        fun lastId() = SyncMessage.unwrap(sent.last().second).first
        fun id(i: Int) = SyncMessage.unwrap(sent[i].second).first

        /** État publié par la montre mais pas encore lu par le téléphone : rendu à la relecture. */
        var unread: WatchState? = null
        var reloads = 0
        override fun reload() {
            reloads++
            unread?.let { states.tryEmit(it) }
        }
    }

    private val start = SeliSettings(place = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR"), onboardingDone = true)
    private val link = FakeLink()
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun vm(): PhoneViewModel {
        link.states.tryEmit(WatchState(start, 100021))
        return PhoneViewModel(RuntimeEnvironment.getApplication(), link).also { idle() }
    }

    private fun mf12(s: SeliSettings) = s.copy(calc = s.calc.copy(method = Method.MF12))

    @Test
    fun `changement affiche tout de suite, confirme par l'echo de la montre`() {
        val vm = vm()
        var confirmed = false
        vm.update(::mf12) { confirmed = true }
        idle()
        assertEquals(Method.MF12, vm.watch!!.settings.calc.method)
        assertTrue(vm.sending)
        assertEquals(SyncPaths.SETTINGS, link.sent.last().first)
        assertEquals(Method.MF12, SettingsCodec.applyPatch(start, SyncMessage.unwrap(link.sent.last().second).second).calc.method)
        // Un état publié pour une autre raison (sans le numéro) ne confirme rien et n'efface pas le changement.
        link.states.tryEmit(WatchState(start, 100021, "autre"))
        idle()
        assertEquals(Method.MF12, vm.watch!!.settings.calc.method)
        assertFalse(confirmed)
        link.states.tryEmit(WatchState(mf12(start), 100021, link.lastId()))
        idle()
        assertTrue(confirmed)
        assertFalse(vm.sending)
        assertNull(vm.error)
    }

    /** Une montre d'avant la 1.0.4 refuse tout l'envoi pour un champ inconnu : la journée gardée et le rappel n'y vont pas. */
    @Test
    fun `calage - la journee gardee et le rappel ne partent que vers une montre qui les connait`() {
        fun calage(s: SeliSettings) = mf12(s).copy(mosqueRemindOn = java.time.LocalDate.of(2027, 6, 21))
        val vm = vm()
        vm.update(::calage)
        idle()
        val old = SyncMessage.unwrap(link.sent.last().second).second
        assertTrue("method" in old && "mosque_" !in old)
        link.states.tryEmit(WatchState(start, 100041, link.lastId()))
        idle()
        vm.update(::calage)
        idle()
        assertTrue("mosque_remind_on" in SyncMessage.unwrap(link.sent.last().second).second)
    }

    @Test
    fun `sans echo dans le delai - l'etat reel revient, avec un message`() {
        val vm = vm()
        var confirmed = false
        vm.update(::mf12) { confirmed = true }
        idle(22_000)
        assertEquals(start.calc.method, vm.watch!!.settings.calc.method)
        assertEquals(R.string.error_not_confirmed, vm.error)
        assertFalse(confirmed)
        assertFalse(vm.sending)
    }

    @Test
    fun `envoi rate - l'etat le plus recent de la montre revient, pas l'instantane d'avant l'envoi`() {
        val vm = vm()
        val elsewhere = start.copy(calc = start.calc.copy(method = Method.MWL))
        link.reachable = false
        vm.update(::mf12)
        // La montre a changé entre-temps (réglage fait sur la montre).
        link.states.tryEmit(WatchState(elsewhere, 100021))
        idle()
        assertEquals(Method.MWL, vm.watch!!.settings.calc.method)
        assertEquals(R.string.error_not_sent, vm.error)
    }

    @Test
    fun `deux envois rapproches - un seul etat publie confirme les deux`() {
        val vm = vm()
        var first = false
        var second = false
        vm.update(::mf12) { first = true }
        vm.update({ it.copy(eveQuestion = !it.eveQuestion) }) { second = true }
        idle()
        assertEquals(2, link.sent.size)
        // La Data Layer ne transmet que le dernier état : il porte les résultats des deux demandes.
        link.states.tryEmit(WatchState(mf12(start).copy(eveQuestion = !start.eveQuestion), 100021, "${link.id(0)};${link.id(1)}"))
        idle()
        assertTrue(first && second)
        assertFalse(vm.sending)
    }

    @Test
    fun `refus de la montre - l'etat reel revient avec un message`() {
        val vm = vm()
        var confirmed = false
        vm.update(::mf12) { confirmed = true }
        idle()
        link.states.tryEmit(WatchState(start, 100021, link.lastId() + SyncMessage.REFUSED))
        idle()
        assertFalse(confirmed)
        assertEquals(start.calc.method, vm.watch!!.settings.calc.method)
        assertEquals(R.string.error_refused, vm.error)
    }

    @Test
    fun `rien a changer - confirme tout de suite, rien n'est envoye`() {
        val vm = vm()
        var confirmed = false
        vm.update({ it }) { confirmed = true }
        assertTrue(confirmed)
        assertTrue(link.sent.isEmpty())
    }

    @Test
    fun `refus suivi d'un autre envoi - le refus n'est pas masque par l'echo suivant`() {
        val vm = vm()
        var first = false
        var second = false
        vm.update(::mf12) { first = true }
        vm.update({ it.copy(eveQuestion = !it.eveQuestion) }) { second = true }
        idle()
        // La Data Layer ne transmet que le dernier état : il porte les deux résultats (3e tour).
        link.states.tryEmit(WatchState(start.copy(eveQuestion = !start.eveQuestion), 100021, "${link.id(0)}${SyncMessage.REFUSED};${link.id(1)}"))
        idle()
        assertFalse(first)
        assertTrue(second)
        assertEquals(R.string.error_refused, vm.error)
        assertFalse(vm.sending)
        assertEquals(start.calc.method, vm.watch!!.settings.calc.method)
    }

    @Test
    fun `montre qui n'a pas pu enregistrer - message a part, pas « mettez Seli a jour »`() {
        val vm = vm()
        var confirmed = false
        vm.update(::mf12) { confirmed = true }
        idle()
        link.states.tryEmit(WatchState(start, 100021, link.lastId() + SyncMessage.NOT_SAVED))
        idle()
        assertFalse(confirmed)
        assertEquals(R.string.error_not_saved, vm.error)
    }

    @Test
    fun `echo publie mais pas lu - relu avant de conclure, la demande est confirmee`() {
        val vm = vm()
        var confirmed = false
        vm.update(::mf12) { confirmed = true }
        idle()
        link.unread = WatchState(mf12(start), 100021, link.lastId())
        idle(16_000)
        assertTrue(link.reloads >= 1)
        assertTrue(confirmed)
        assertNull(vm.error)
        assertEquals(Method.MF12, vm.watch!!.settings.calc.method)
    }

    @Test
    fun `demande perdue en route - pas crue faite quand la suivante est confirmee`() {
        val vm = vm()
        var first = false
        var second = false
        vm.sendTimetable(null) { first = true }
        vm.update(::mf12) { second = true }
        idle()
        // La montre n'a reçu que la seconde (message perdu, ou montre redémarrée entre les deux).
        link.states.tryEmit(WatchState(mf12(start), 100021, link.id(1)))
        idle()
        assertFalse(first)
        assertTrue(second)
        assertEquals(R.string.error_not_confirmed, vm.error)
    }

    @Test
    fun `refus avec une autre demande en attente - la valeur refusee disparait tout de suite`() {
        val vm = vm()
        vm.update(::mf12)
        vm.update({ it.copy(eveQuestion = !it.eveQuestion) })
        idle()
        link.states.tryEmit(WatchState(start, 100021, link.id(0) + SyncMessage.REFUSED))
        idle()
        assertEquals("méthode refusée retirée", start.calc.method, vm.watch!!.settings.calc.method)
        assertEquals("demande en attente toujours affichée", !start.eveQuestion, vm.watch!!.settings.eveQuestion)
        assertTrue(vm.sending)
    }

    @Test
    fun `envoi rate de la seconde demande - la premiere attend toujours son echo`() {
        val vm = vm()
        var first = false
        vm.update(::mf12) { first = true }
        idle()
        link.reachable = false
        vm.update({ it.copy(eveQuestion = !it.eveQuestion) })
        idle()
        assertEquals(R.string.error_not_sent, vm.error)
        link.states.tryEmit(WatchState(mf12(start), 100021, link.id(0)))
        idle()
        assertTrue(first)
        assertEquals(start.eveQuestion, vm.watch!!.settings.eveQuestion)
    }

    private val blank = SeliSettings()

    /** Montre encore à son accueil, en version [version]. */
    private fun setupVm(version: Long): PhoneViewModel {
        link.states.tryEmit(WatchState(blank, version))
        return PhoneViewModel(RuntimeEnvironment.getApplication(), link).also { idle() }
    }

    @Test
    fun `configuration - ouverte d'elle-meme si la montre attend, pas avec une montre plus ancienne`() {
        assertEquals(PhoneViewModel.Setup.RUNNING, setupVm(100_041).setup)
        assertEquals(PhoneViewModel.Setup.OFF, setupVm(100_031).setup)
    }

    @Test
    fun `configuration - quittee, elle ne revient que sur demande de la montre`() {
        val vm = setupVm(100_041)
        vm.leaveSetup()
        link.states.tryEmit(WatchState(blank.copy(place = start.place), 100_041, "x"))
        idle()
        assertEquals(PhoneViewModel.Setup.OFF, vm.setup)
        vm.openSetup()
        assertEquals(PhoneViewModel.Setup.RUNNING, vm.setup)
    }

    @Test
    fun `configuration terminee - C'est pret seulement une fois la montre prevenue`() {
        val vm = setupVm(100_041)
        vm.finishSetup()
        idle()
        assertEquals(SyncPaths.SETUP_DONE, link.sent.last().first)
        assertEquals(PhoneViewModel.Setup.RUNNING, vm.setup)
        link.states.tryEmit(WatchState(blank, 100_041, link.lastId()))
        idle()
        assertEquals(PhoneViewModel.Setup.DONE, vm.setup)
        // L'accueil se finit ensuite sur la montre : « C'est prêt » reste affiché.
        link.states.tryEmit(WatchState(start, 100_041, "y"))
        idle()
        assertEquals(PhoneViewModel.Setup.DONE, vm.setup)
    }

    @Test
    fun `configuration - montre injoignable au moment de terminer - la page reste, avec l'erreur`() {
        val vm = setupVm(100_041)
        link.reachable = false
        vm.finishSetup()
        idle()
        assertEquals(PhoneViewModel.Setup.RUNNING, vm.setup)
        assertEquals(R.string.error_not_sent, vm.error)
    }

    @Test
    fun `configuration - accueil fini sur la montre entre-temps - la page se ferme`() {
        val vm = setupVm(100_041)
        link.states.tryEmit(WatchState(start, 100_041, "z"))
        idle()
        assertEquals(PhoneViewModel.Setup.OFF, vm.setup)
    }
}
