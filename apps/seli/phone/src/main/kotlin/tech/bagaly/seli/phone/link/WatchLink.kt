package tech.bagaly.seli.phone.link

import android.content.Context
import android.net.Uri
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable

/**
 * Délai maximal d'un échange avec les services pour montres : sans montre associée (pas d'appli Wear OS sur le
 * téléphone), certaines demandes ne reçoivent jamais de réponse (essai du 12/12 sur émulateur).
 */
private const val TIMEOUT_MS = 8_000L

private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitLimited(): T = withTimeout(TIMEOUT_MS) { await() }

/** Ce que le téléphone sait de la montre. */
enum class LinkStatus {
    /** Recherche en cours. */
    LOOKING,

    /** Pas de services Google pour les montres sur ce téléphone (appli Wear OS absente) : aucune montre associée. */
    NO_SERVICE,

    /** Aucune montre reliée en ce moment (hors de portée, Bluetooth coupé, ou pas de montre). */
    NO_WATCH,

    /** Une montre est reliée, mais Seli n'y est pas installée (ou dans une version sans l'appli compagnon). */
    NOT_INSTALLED,

    /** Seli est sur la montre reliée : les changements partent tout de suite. */
    CONNECTED,
}

/** Réglages publiés par la montre, et version de son appli. */
data class WatchState(val settings: SeliSettings, val version: Long)

/**
 * Liaison avec Seli sur la montre (décision du 12/12) : Wearable Data Layer, par le Bluetooth des deux appareils,
 * sans Internet. La montre publie son état ([SyncPaths.STATE]) ; le téléphone envoie des messages.
 */
class WatchLink(context: Context) {
    private val data = Wearable.getDataClient(context)
    private val messages = Wearable.getMessageClient(context)
    private val capabilities = Wearable.getCapabilityClient(context)
    private val nodes = Wearable.getNodeClient(context)

    private val stateUri: Uri = Uri.Builder().scheme("wear").path(SyncPaths.STATE).build()

    /** État publié par la montre, dès l'ouverture (dernier connu, gardé par le téléphone) puis à chaque changement. */
    fun states(): Flow<WatchState?> = callbackFlow {
        suspend fun load() {
            val state = try {
                val items = data.getDataItems(stateUri, DataClient.FILTER_LITERAL).awaitLimited()
                try {
                    items.firstNotNullOfOrNull { item -> parse(DataMapItem.fromDataItem(item).dataMap) }
                } finally {
                    items.release()
                }
            } catch (e: Exception) {
                null
            }
            trySend(state)
        }
        val listener = DataClient.OnDataChangedListener { events ->
            events.release()
            launch { load() }
        }
        try {
            data.addListener(listener, stateUri, DataClient.FILTER_LITERAL).awaitLimited()
        } catch (_: Exception) {
            // Pas de services pour les montres : on ne recevra rien.
        }
        load()
        awaitClose { data.removeListener(listener) }
    }

    private fun parse(map: com.google.android.gms.wearable.DataMap): WatchState? {
        val settings = map.getString(SyncPaths.KEY_SETTINGS)?.let(SettingsCodec::decode) ?: return null
        val timetable = map.getString(SyncPaths.KEY_TIMETABLE)?.takeIf { it.isNotBlank() }?.let(MosqueTimetable::decode)
        return WatchState(settings.copy(timetable = timetable), map.getLong(SyncPaths.KEY_VERSION))
    }

    /** Montres reliées où Seli est installée (capacité [SyncPaths.CAPABILITY_WATCH]). */
    suspend fun status(): LinkStatus = try {
        val withSeli = capabilities.getCapability(SyncPaths.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE).awaitLimited().nodes
        when {
            withSeli.isNotEmpty() -> LinkStatus.CONNECTED
            nodes.connectedNodes.awaitLimited().isNotEmpty() -> LinkStatus.NOT_INSTALLED
            else -> LinkStatus.NO_WATCH
        }
    } catch (e: TimeoutCancellationException) {
        LinkStatus.NO_SERVICE
    } catch (e: ApiException) {
        if (e.statusCode == CommonStatusCodes.API_NOT_CONNECTED) LinkStatus.NO_SERVICE else LinkStatus.NO_WATCH
    } catch (e: Exception) {
        LinkStatus.NO_WATCH
    }

    /** Identifiants des montres reliées sans Seli (pour leur ouvrir la fiche Play). */
    suspend fun watchesWithoutSeli(): List<String> = try {
        val withSeli = capabilities.getCapability(SyncPaths.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE).awaitLimited().nodes.map { it.id }.toSet()
        nodes.connectedNodes.awaitLimited().map { it.id }.filter { it !in withSeli }
    } catch (e: Exception) {
        emptyList()
    }

    /** Envoie un message à Seli sur chaque montre reliée ; vrai si au moins une l'a reçu. */
    suspend fun send(path: String, payload: ByteArray): Boolean {
        val targets = try {
            capabilities.getCapability(SyncPaths.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE).awaitLimited().nodes
        } catch (e: Exception) {
            return false
        }
        var sent = false
        for (node in targets) {
            try {
                messages.sendMessage(node.id, path, payload).awaitLimited()
                sent = true
            } catch (_: Exception) {
                // Montre partie entre-temps : on essaie les autres.
            }
        }
        return sent
    }
}
