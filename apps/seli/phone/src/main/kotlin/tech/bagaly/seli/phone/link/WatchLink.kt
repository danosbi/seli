package tech.bagaly.seli.phone.link

import android.content.Context
import android.net.Uri
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

/** Réglages publiés par la montre, version de son appli et numéro de la dernière demande traitée. */
data class WatchState(val settings: SeliSettings, val version: Long, val updated: String = "")

/** Ce que l'appli attend de la liaison avec la montre (remplacée dans les tests). */
interface Link {
    fun states(): Flow<WatchState?>
    fun reachabilityChanges(): Flow<Unit>
    suspend fun status(): LinkStatus
    suspend fun watchesWithoutSeli(): List<String>
    suspend fun send(path: String, payload: ByteArray): Boolean

    /** Relit l'état publié par la montre (émis par [states]) : une lecture ratée n'est pas rattrapée sinon. */
    fun reload() {}
}

/**
 * Liaison avec Seli sur la montre (décision du 12/12) : Wearable Data Layer des services Google (Bluetooth, ou Wi-Fi
 * par les serveurs de Google quand les appareils sont loin), sans permission réseau pour Seli. La montre publie son état ([SyncPaths.STATE]) ; le téléphone envoie des messages.
 *
 * Avec plusieurs montres associées, une seule est suivie (revue du 12/12) : celle à portée directe, sinon la
 * première ; son état et ses messages seuls comptent.
 */
class WatchLink(context: Context) : Link {
    private val data = Wearable.getDataClient(context)
    private val messages = Wearable.getMessageClient(context)
    private val capabilities = Wearable.getCapabilityClient(context)
    private val nodes = Wearable.getNodeClient(context)

    /** Lecture : sans hôte, les données de toutes les montres. */
    private val stateUri: Uri = Uri.Builder().scheme("wear").path(SyncPaths.STATE).build()

    /** Écoute : l'hôte « * » désigne n'importe quel appareil. */
    private val anyStateUri: Uri = Uri.parse("wear://*" + SyncPaths.STATE)

    /** Montre suivie (identifiant de nœud), connue après [status] ; l'état est relu quand elle change. */
    private val targetFlow = MutableStateFlow<String?>(null)
    private var target: String?
        get() = targetFlow.value
        set(v) { targetFlow.value = v }

    /** Un envoi à la fois, dans l'ordre des demandes (Mutex équitable) : la montre les reçoit dans cet ordre. */
    private val sendLock = Mutex()

    private val reloads = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun reload() {
        reloads.tryEmit(Unit)
    }

    /**
     * État publié par la montre suivie, dès l'ouverture (dernier connu, gardé par le téléphone) puis à chaque
     * changement. Null : la montre n'a encore rien publié. Une lecture ratée n'émet rien (l'état affiché reste).
     */
    override fun states(): Flow<WatchState?> = callbackFlow {
        val loading = Mutex()
        suspend fun load() = loading.withLock {
            try {
                val items = data.getDataItems(stateUri, DataClient.FILTER_LITERAL).awaitLimited()
                val state = try {
                    val all = items.mapNotNull { item -> item.uri.host to (parse(DataMapItem.fromDataItem(item).dataMap) ?: return@mapNotNull null) }
                    // Montre suivie connue : son état seul (pas celui d'une ancienne montre gardé par le téléphone).
                    val wanted = target
                    (if (wanted != null) all.firstOrNull { it.first == wanted } else all.firstOrNull())?.second
                } finally {
                    items.release()
                }
                trySend(state)
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
            } catch (_: Exception) {
                // Services absents ou lents : on garde ce qui est affiché.
            }
        }
        val listener = DataClient.OnDataChangedListener { events ->
            events.release()
            launch { load() }
        }
        try {
            data.addListener(listener, anyStateUri, DataClient.FILTER_LITERAL).awaitLimited()
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
        } catch (_: Exception) {
            // Pas de services pour les montres : on ne recevra rien.
        }
        // Première lecture, puis à chaque changement de montre suivie (la valeur courante est émise à l'abonnement :
        // une montre choisie avant l'abonnement n'est pas sautée, 3e tour), et à chaque relecture demandée.
        launch { targetFlow.collect { load() } }
        launch { reloads.collect { load() } }
        awaitClose { data.removeListener(listener) }
    }

    /** Signal à chaque montre avec Seli qui arrive ou s'en va (à portée, installation, désinstallation). */
    override fun reachabilityChanges(): Flow<Unit> = callbackFlow {
        val listener = CapabilityClient.OnCapabilityChangedListener { trySend(Unit) }
        try {
            capabilities.addListener(listener, SyncPaths.CAPABILITY_WATCH).awaitLimited()
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
        } catch (_: Exception) {
            // Pas de services pour les montres.
        }
        awaitClose { capabilities.removeListener(listener) }
    }

    private fun parse(map: com.google.android.gms.wearable.DataMap): WatchState? {
        val settings = map.getString(SyncPaths.KEY_SETTINGS)?.let(SettingsCodec::decode) ?: return null
        val timetable = map.getString(SyncPaths.KEY_TIMETABLE)?.takeIf { it.isNotBlank() }?.let(MosqueTimetable::decode)
        return WatchState(settings.copy(timetable = timetable), map.getLong(SyncPaths.KEY_VERSION), map.getString(SyncPaths.KEY_UPDATED).orEmpty())
    }

    /** Montres reliées avec Seli, la plus proche d'abord. */
    private suspend fun withSeli(): List<Node> =
        capabilities.getCapability(SyncPaths.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE).awaitLimited().nodes
            .sortedWith(compareBy<Node>({ !it.isNearby }, { it.id }))

    /** Montres reliées où Seli est installée (capacité [SyncPaths.CAPABILITY_WATCH]) ; choisit la montre suivie. */
    override suspend fun status(): LinkStatus = try {
        val found = withSeli()
        target = (found.firstOrNull { it.id == target } ?: found.firstOrNull())?.id ?: target
        when {
            found.isNotEmpty() -> LinkStatus.CONNECTED
            nodes.connectedNodes.awaitLimited().isNotEmpty() -> LinkStatus.NOT_INSTALLED
            else -> LinkStatus.NO_WATCH
        }
    } catch (e: TimeoutCancellationException) {
        LinkStatus.NO_SERVICE
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        if (e.statusCode == CommonStatusCodes.API_NOT_CONNECTED) LinkStatus.NO_SERVICE else LinkStatus.NO_WATCH
    } catch (e: Exception) {
        LinkStatus.NO_WATCH
    }

    /** Identifiants des montres reliées sans Seli (pour leur ouvrir la fiche Play). */
    override suspend fun watchesWithoutSeli(): List<String> = try {
        val seli = withSeli().map { it.id }.toSet()
        nodes.connectedNodes.awaitLimited().map { it.id }.filter { it !in seli }
    } catch (e: CancellationException) {
        if (e !is TimeoutCancellationException) throw e
        emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * Envoie un message à Seli sur la montre suivie ; vrai si elle l'a reçu. Montre suivie hors de portée : échec,
     * pas d'envoi à une autre montre (le changement a été préparé sur l'état de celle-ci, 3e tour).
     */
    override suspend fun send(path: String, payload: ByteArray): Boolean = sendLock.withLock { sendNow(path, payload) }

    private suspend fun sendNow(path: String, payload: ByteArray): Boolean = try {
        val found = withSeli()
        val wanted = target
        val node = if (wanted != null) found.firstOrNull { it.id == wanted } else found.firstOrNull()
        if (node == null) {
            false
        } else {
            target = node.id
            messages.sendMessage(node.id, path, payload).awaitLimited()
            true
        }
    } catch (e: CancellationException) {
        if (e !is TimeoutCancellationException) throw e
        false
    } catch (e: Exception) {
        false
    }
}
