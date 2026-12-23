package tech.bagaly.seli.phone.essai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncMessage
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.phone.PhoneActivity
import tech.bagaly.seli.phone.PhoneViewModel
import tech.bagaly.seli.phone.link.Link
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchState
import java.time.ZoneId

/**
 * L'appli du téléphone avec une montre simulée, réglée sur Paris, qui accepte tout (version d'essai seulement).
 * `adb shell am start -n tech.bagaly.seli/tech.bagaly.seli.phone.essai.EssaiActivity [--es montre neuve|loin|aucune|sans-seli]`
 */
class EssaiActivity : PhoneActivity() {
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() {
            val usual = super.defaultViewModelProviderFactory
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
                    if (modelClass == PhoneViewModel::class.java) PhoneViewModel(application, MontreSimulee(intent.getStringExtra("montre"))) as T
                    else usual.create(modelClass, extras)
            }
        }
}

private class MontreSimulee(private val mode: String?) : Link {
    private val state = MutableStateFlow<WatchState?>(
        when (mode) {
            "aucune", "sans-seli" -> null
            "neuve" -> WatchState(SeliSettings(), VERSION)
            else -> WatchState(
                SeliSettings(place = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR"), onboardingDone = true, methodConfirmed = true)
                    .let { it.copy(calc = it.calc.copy(method = Method.MF12)) },
                VERSION,
            )
        },
    )

    override fun states(): Flow<WatchState?> = state
    override fun reachabilityChanges(): Flow<Unit> = emptyFlow()
    override suspend fun status() = when (mode) {
        "aucune" -> LinkStatus.NO_WATCH
        "loin" -> LinkStatus.NO_WATCH
        "sans-seli" -> LinkStatus.NOT_INSTALLED
        else -> LinkStatus.CONNECTED
    }

    override suspend fun watchesWithoutSeli() = emptyList<String>()

    override suspend fun send(path: String, payload: ByteArray): Boolean {
        val now = state.value ?: return false
        val (id, body) = SyncMessage.unwrap(payload.toString(Charsets.UTF_8))
        val settings = when (path) {
            SyncPaths.SETTINGS -> SettingsCodec.applyPatch(now.settings, body)
            SyncPaths.TIMETABLE -> now.settings.copy(timetable = body.takeIf { it.isNotBlank() }?.let(MosqueTimetable::decode))
            else -> now.settings
        }
        state.value = now.copy(settings = settings, updated = SyncMessage.record(now.updated, id, ""))
        return true
    }

    private companion object {
        const val VERSION = 101_021L
    }
}
