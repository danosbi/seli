package tech.bagaly.seli.phone

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

    /** Demande envoyée, pas encore confirmée par la montre. */
    private var pending: String? = null
    private var pendingTimeout: Job? = null
    private var onConfirmed: (() -> Unit)? = null

    /** Message d'erreur à montrer (ressource), null sinon. */
    var error by mutableStateOf<Int?>(null)
        private set

    /** Envoi en cours (ou en attente de confirmation) : les boutons d'envoi attendent. */
    val sending: Boolean get() = pendingState || inFlight > 0
    private var inFlight by mutableStateOf(0)
    private var pendingState by mutableStateOf(false)

    private var refreshing: Job? = null

    init {
        viewModelScope.launch {
            link.states().collect { state ->
                confirmed = state
                val id = pending
                if (id == null || state?.updated == id) {
                    if (id != null) settle(ok = true)
                    watch = state
                }
            }
        }
        viewModelScope.launch { link.reachabilityChanges().collect { refresh() } }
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
     * appelé une fois la montre a confirmé.
     */
    fun update(transform: (SeliSettings) -> SeliSettings, onSent: () -> Unit = {}) {
        val current = watch ?: return
        val after = transform(current.settings)
        val patch = SettingsCodec.patch(current.settings, after)
        if (patch == "{}") return
        send(SyncPaths.SETTINGS, patch, current.copy(settings = after), onSent)
    }

    /** Calendrier de la mosquée envoyé à la montre ; null le retire. [onSent] : la montre l'a pris. */
    fun sendTimetable(timetable: MosqueTimetable?, onSent: () -> Unit = {}) {
        val current = watch ?: return
        send(SyncPaths.TIMETABLE, timetable?.encode() ?: "", current.copy(settings = current.settings.copy(timetable = timetable)), onSent)
    }

    private fun send(path: String, body: String, shown: WatchState, onSent: () -> Unit) {
        val id = (++counter).toString() + "-" + System.currentTimeMillis().toString(36)
        // Une demande plus récente remplace l'attente de la précédente : la montre les traite dans l'ordre.
        pending = id
        pendingState = true
        onConfirmed = onSent
        watch = shown
        pendingTimeout?.cancel()
        viewModelScope.launch {
            inFlight++
            val ok = link.send(path, SyncMessage.wrap(id, body).toByteArray())
            inFlight--
            if (pending != id) return@launch
            if (!ok) {
                fail(R.string.error_not_sent)
                status = link.status()
            } else {
                pendingTimeout = viewModelScope.launch {
                    delay(CONFIRM_MS)
                    if (pending == id) fail(R.string.error_not_confirmed)
                }
            }
        }
    }

    /** Échec : l'état réel de la montre revient (pas un instantané d'avant l'envoi, qui peut être dépassé). */
    private fun fail(message: Int) {
        settle(ok = false)
        watch = confirmed
        error = message
    }

    private fun settle(ok: Boolean) {
        val done = onConfirmed
        pending = null
        pendingState = false
        onConfirmed = null
        pendingTimeout?.cancel()
        if (ok) done?.invoke()
    }

    /** Montres reliées sans Seli : pour leur ouvrir la fiche Play. */
    suspend fun watchesWithoutSeli(): List<String> = link.watchesWithoutSeli()

    private companion object {
        /** Délai d'attente de l'écho de la montre (Bluetooth lent compris). */
        const val CONFIRM_MS = 12_000L
        var counter = 0L
    }
}
