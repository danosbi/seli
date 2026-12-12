package tech.bagaly.seli.phone

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchLink
import tech.bagaly.seli.phone.link.WatchState

/**
 * État de l'appli compagnon : la montre reste maîtresse de ses réglages. Le téléphone affiche ce qu'elle publie et lui
 * envoie les changements ; un changement n'est affiché qu'une fois la montre l'a pris en compte (republication), sauf
 * le temps de l'envoi.
 */
class PhoneViewModel(app: Application) : AndroidViewModel(app) {
    private val link = WatchLink(app)

    var status by mutableStateOf(LinkStatus.LOOKING)
        private set

    /** Dernier état publié par la montre (gardé par le téléphone, même montre hors de portée). */
    var watch by mutableStateOf<WatchState?>(null)
        private set

    /** Message d'erreur à montrer (ressource), null sinon. */
    var error by mutableStateOf<Int?>(null)
        private set

    /** Envoi en cours. */
    var sending by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch { link.states().collect { watch = it } }
    }

    /** À l'ouverture et au retour dans l'appli : qui est relié, et « republie ton état ». */
    fun refresh() {
        viewModelScope.launch {
            status = link.status()
            if (status == LinkStatus.CONNECTED) link.send(SyncPaths.HELLO, ByteArray(0))
        }
    }

    fun dismissError() {
        error = null
    }

    /** Réglages modifiés depuis le téléphone : seuls les champs changés partent ([SettingsCodec.patch]). */
    fun update(transform: (SeliSettings) -> SeliSettings) {
        val current = watch ?: return
        val after = transform(current.settings)
        val patch = SettingsCodec.patch(current.settings, after)
        if (patch == "{}") return
        // Affiché tout de suite ; la montre republie ensuite son état, qui fait foi.
        watch = current.copy(settings = after)
        send(SyncPaths.SETTINGS, patch.toByteArray(), rollback = current)
    }

    /** Calendrier de la mosquée envoyé à la montre ; null le retire. */
    fun sendTimetable(timetable: MosqueTimetable?, onSent: () -> Unit = {}) {
        val current = watch ?: return
        watch = current.copy(settings = current.settings.copy(timetable = timetable))
        send(SyncPaths.TIMETABLE, (timetable?.encode() ?: "").toByteArray(), rollback = current, onSent)
    }

    private fun send(path: String, payload: ByteArray, rollback: WatchState, onSent: () -> Unit = {}) {
        viewModelScope.launch {
            sending = true
            val ok = link.send(path, payload)
            sending = false
            if (ok) {
                onSent()
            } else {
                watch = rollback
                error = R.string.error_not_sent
                status = link.status()
            }
        }
    }

    /** Montres reliées sans Seli : pour leur ouvrir la fiche Play. */
    suspend fun watchesWithoutSeli(): List<String> = link.watchesWithoutSeli()
}
