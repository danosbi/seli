package tech.bagaly.seli.phone

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncMessage
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.phone.link.Link
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchLink
import tech.bagaly.seli.phone.link.WatchState

/**
 * État de l'appli compagnon : la montre reste maîtresse de ses réglages. Le téléphone affiche ce qu'elle publie et lui
 * envoie les changements. Un changement est affiché tout de suite, puis confirmé quand la montre republie son état
 * avec le numéro de la demande ([SyncMessage]) ; sans écho dans le délai, l'état réel de la montre revient et un
 * message le dit (revue du 12/12).
 */
class PhoneViewModel(app: Application, private val link: Link) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, WatchLink(app))

    var status by mutableStateOf(LinkStatus.LOOKING)
        private set

    /** État affiché : celui publié par la montre, ou le changement en attente de confirmation. */
    var watch by mutableStateOf<WatchState?>(null)
        private set

    /** Dernier état publié par la montre (gardé par le téléphone, même montre hors de portée). */
    private var confirmed: WatchState? = null

    /**
     * Demande envoyée, pas encore confirmée par la montre : ce qu'elle change ([apply], pour l'afficher par-dessus
     * l'état publié) et ce qu'il faut faire une fois confirmée.
     */
    private class Request(val id: String, val apply: (WatchState) -> WatchState, val onSent: () -> Unit)

    /** Demandes en attente de confirmation, dans l'ordre d'envoi. */
    private val waiting = mutableListOf<Request>()
    private var waitingCount by mutableStateOf(0)
    private var pendingTimeout: Job? = null

    /** Message d'erreur à montrer (ressource), null sinon. */
    var error by mutableStateOf<Int?>(null)
        private set

    /** Envoi en cours (ou en attente de confirmation) : les boutons d'envoi attendent. */
    val sending: Boolean get() = waitingCount > 0 || inFlight > 0
    private var inFlight by mutableStateOf(0)

    private var refreshing: Job? = null

    /** « Configurer Seli pour votre montre » (accueil de la montre, 16/12) : fermée, en cours, ou terminée. */
    enum class Setup { OFF, RUNNING, DONE }

    var setup by mutableStateOf(Setup.OFF)
        private set

    /** Page quittée par l'utilisateur : elle ne se rouvre pas toute seule, seulement depuis la montre. */
    private var setupLeft = false

    /** Demandée par la montre (« Configurer sur le téléphone »). */
    fun openSetup() {
        setup = Setup.RUNNING
    }

    fun leaveSetup() {
        setup = Setup.OFF
        setupLeft = true
    }

    /** Terminé : la montre, prévenue, passe à la suite ; « C'est prêt » seulement une fois qu'elle l'a confirmé. */
    fun finishSetup() = send(SyncPaths.SETUP_DONE, "", { it }) { setup = Setup.DONE }

    /**
     * Appli ouverte depuis la fiche Play pendant l'accueil de la montre : la configuration s'affiche d'elle-même. Accueil
     * fini sur la montre entre-temps : plus rien à configurer ici.
     */
    private fun followSetup(state: WatchState) {
        val waiting = !state.settings.onboardingDone && state.version >= SETUP_MIN_VERSION
        if (waiting && setup == Setup.OFF && !setupLeft) setup = Setup.RUNNING
        if (state.settings.onboardingDone && setup == Setup.RUNNING) setup = Setup.OFF
    }

    init {
        viewModelScope.launch { link.states().collect(::received) }
        viewModelScope.launch { link.reachabilityChanges().collect { refresh() } }
    }

    /**
     * État publié par la montre, avec le résultat de ses dernières demandes ([SyncMessage.outcomes]). Chaque demande
     * est réglée par son propre numéro : faite (son rappel est appelé) ou refusée (message). Une demande plus ancienne
     * que la dernière réglée mais absente de la liste n'a pas été traitée (message perdu, montre redémarrée) : elle
     * n'est pas crue faite (4e tour : pages effacées et « Envoyé » sans calendrier sur la montre).
     */
    private fun received(state: WatchState?) {
        confirmed = state
        state?.let(::followSetup)
        val outcomes = SyncMessage.outcomes(state?.updated.orEmpty())
        val at = waiting.indexOfLast { it.id in outcomes }
        if (at >= 0) {
            val done = waiting.subList(0, at + 1).toList()
            waiting.subList(0, at + 1).clear()
            waitingCount = waiting.size
            for (r in done) when (outcomes[r.id]) {
                "" -> r.onSent()
                SyncMessage.REFUSED -> error = R.string.error_refused
                SyncMessage.NOT_SAVED -> if (error != R.string.error_refused) error = R.string.error_not_saved
                else -> if (error == null) error = R.string.error_not_confirmed
            }
        }
        if (waiting.isEmpty()) pendingTimeout?.cancel()
        // Ce que la montre a publié, avec par-dessus les demandes encore en attente (une demande refusée n'y est plus).
        showLatest()
    }

    private fun showLatest() {
        watch = confirmed?.let { c -> waiting.fold(c) { s, r -> r.apply(s) } }
    }

    /**
     * À l'ouverture, au retour dans l'appli et quand une montre arrive ou s'en va : qui est relié, et « republie ton
     * état » (renvoyé quelques fois tant que la montre n'a rien publié : un premier message peut se perdre).
     */
    fun refresh() {
        refreshing?.cancel()
        refreshing = viewModelScope.launch {
            status = link.status()
            if (status != LinkStatus.CONNECTED) return@launch
            // Une lecture ratée plus tôt n'est pas rattrapée par la Data Layer (état identique non renvoyé).
            link.reload()
            repeat(3) {
                link.send(SyncPaths.HELLO, SyncMessage.wrap("", "").toByteArray())
                delay(3_000)
                if (confirmed != null) return@launch
            }
        }
    }

    fun dismissError() {
        error = null
    }

    /**
     * Réglages modifiés depuis le téléphone : seuls les champs changés partent ([SettingsCodec.patch]). [onSent] est
     * appelé une fois la montre a confirmé, ou tout de suite s'il n'y a rien à changer.
     */
    fun update(transform: (SeliSettings) -> SeliSettings, onSent: () -> Unit = {}) {
        val current = watch ?: return
        // Une montre d'avant la 1.0.4 refuserait tout l'envoi à cause de deux champs qu'elle ne connaît pas : le calcul part
        // sans la journée gardée ni le rappel.
        val after = transform(current.settings).let { if (current.version < MOSQUE_PLAN_MIN_VERSION) it.copy(mosqueKept = null, mosqueRemindOn = null) else it }
        val patch = SettingsCodec.patch(current.settings, after)
        if (patch == "{}") {
            onSent()
            return
        }
        send(SyncPaths.SETTINGS, patch, { s -> s.copy(settings = SettingsCodec.applyPatch(s.settings, patch)) }, onSent)
    }

    /** Calendrier de la mosquée envoyé à la montre ; null le retire. [onSent] : la montre l'a pris. */
    fun sendTimetable(timetable: MosqueTimetable?, onSent: () -> Unit = {}) {
        if (watch == null) return
        send(SyncPaths.TIMETABLE, timetable?.encode() ?: "", { s -> s.copy(settings = s.settings.copy(timetable = timetable)) }, onSent)
    }

    private fun send(path: String, body: String, apply: (WatchState) -> WatchState, onSent: () -> Unit) {
        val id = (++counter).toString() + "-" + System.currentTimeMillis().toString(36)
        waiting += Request(id, apply, onSent)
        waitingCount = waiting.size
        watch = watch?.let(apply)
        // Les envois partent un par un, dans l'ordre ([Link.send]).
        viewModelScope.launch {
            inFlight++
            // Tâche des services Google annulée (CancellationException qui n'est pas un délai) : un échec d'envoi, pas
            // une demande en route pour toujours (6e tour).
            val ok = try {
                link.send(path, SyncMessage.wrap(id, body).toByteArray())
            } catch (e: kotlinx.coroutines.CancellationException) {
                ensureActive()
                false
            } finally {
                inFlight--
            }
            if (waiting.none { it.id == id }) return@launch
            if (!ok) {
                // Seule cette demande est abandonnée : celles déjà parties attendent leur écho (4e tour).
                waiting.removeAll { it.id == id }
                waitingCount = waiting.size
                if (waiting.isEmpty()) pendingTimeout?.cancel() else if (pendingTimeout?.isActive != true) armTimeout()
                showLatest()
                error = R.string.error_not_sent
                status = link.status()
            } else {
                // Le délai court depuis le dernier envoi parti.
                armTimeout()
            }
        }
    }

    private fun armTimeout() {
        pendingTimeout?.cancel()
        pendingTimeout = viewModelScope.launch {
            delay(CONFIRM_MS)
            // L'écho a pu être publié sans être lu : on relit avant de conclure (3e tour).
            if (waiting.isNotEmpty()) link.reload()
            delay(RELOAD_MS)
            // Une demande encore en route : son envoi relancera le délai (ou l'abandonnera) ; l'abandonner ici la
            // laisserait partir sans suivi (5e tour).
            if (waiting.isNotEmpty() && inFlight == 0) fail(R.string.error_not_confirmed)
        }
    }

    /**
     * Échec : toutes les demandes en attente sont abandonnées et l'état réel de la montre revient (pas un instantané
     * d'avant l'envoi, qui peut être dépassé).
     */
    private fun fail(message: Int) {
        waiting.clear()
        waitingCount = 0
        pendingTimeout?.cancel()
        showLatest()
        error = message
    }

    /** Montres reliées sans Seli : pour leur ouvrir la fiche Play. */
    suspend fun watchesWithoutSeli(): List<String> = link.watchesWithoutSeli()

    private companion object {
        /** Délai d'attente de l'écho de la montre (Bluetooth lent compris). */
        const val CONFIRM_MS = 12_000L

        /** Attente de la relecture de l'état, après le délai : une lecture peut prendre 8 s (4e tour). */
        const val RELOAD_MS = 9_000L
        var counter = 0L

        /** Première version de la montre qui attend le téléphone dans son accueil (1.0.4). */
        const val SETUP_MIN_VERSION = 100_041L

        /** Première version de la montre qui garde la journée recopiée et rappelle la deuxième date (1.0.4). */
        const val MOSQUE_PLAN_MIN_VERSION = 100_041L
    }
}
