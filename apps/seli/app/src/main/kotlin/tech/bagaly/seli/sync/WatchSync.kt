package tech.bagaly.seli.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncMessage
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.settings.SettingsRepository
import java.time.ZoneId

/**
 * Échange avec l'appli compagnon du téléphone (décision du 12/12), par la Wearable Data Layer : Bluetooth entre les
 * deux appareils, sans Internet. La montre reste maîtresse de ses réglages et marche seule : sans téléphone relié,
 * ou sans les services Google, la publication échoue en silence.
 *
 * - La montre publie son état ([SyncPaths.STATE]) après chaque changement de réglages et quand le téléphone le demande.
 * - Le téléphone envoie des messages : réglages modifiés, calendrier de la mosquée, demande d'état.
 */
object WatchSync {

    /** Délai maximal d'un échange avec les services Google : la montre ne doit jamais rester bloquée dessus. */
    internal const val TIMEOUT_MS = 10_000L

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Log.w("Seli", "synchro : ${e.javaClass.simpleName}") },
    )
    private val publishing = Mutex()

    /** Résultats des dernières demandes du téléphone ([SyncMessage.record]), renvoyés dans chaque état publié. */
    @Volatile
    internal var lastRequest = ""
        private set

    /** Publie l'état actuel, en tâche de fond. */
    fun publishSoon(context: Context, settings: SettingsRepository) {
        val app = context.applicationContext
        scope.launch { publish(app, settings) }
    }

    suspend fun publish(context: Context, settings: SettingsRepository) = publishing.withLock {
        // Numéro lu avant les réglages : un état qui porte le numéro d'une demande contient toujours son effet.
        val request = lastRequest
        try {
            val current = settings.readOrNull() ?: return@withLock
            val put = PutDataMapRequest.create(SyncPaths.STATE).apply {
                state(current, versionCode(context), request).forEach { (k, v) ->
                    when (v) {
                        is String -> dataMap.putString(k, v)
                        is Long -> dataMap.putLong(k, v)
                    }
                }
            }.asPutDataRequest().setUrgent()
            withTimeout(TIMEOUT_MS) { Wearable.getDataClient(context).putDataItem(put).await() }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) Log.i("Seli", "état non publié : délai dépassé") else throw e
        } catch (e: Exception) {
            // Pas de téléphone, pas de services Google, Bluetooth coupé : la montre continue sans.
            Log.i("Seli", "état non publié : ${e.javaClass.simpleName}")
        }
    }

    /**
     * Contenu de la donnée [SyncPaths.STATE]. L'heure de mise à jour n'y figure pas : une donnée identique n'est pas
     * renvoyée au téléphone, ce qui évite des échanges inutiles. Le numéro de demande ne change qu'à chaque demande.
     */
    internal fun state(s: SeliSettings, version: Long, request: String = ""): Map<String, Any> = mapOf(
        SyncPaths.KEY_SETTINGS to SettingsCodec.encode(s),
        SyncPaths.KEY_VERSION to version,
        SyncPaths.KEY_TIMETABLE to (s.timetable?.encode() ?: ""),
        SyncPaths.KEY_UPDATED to request,
    )

    /** Ce qu'un message du téléphone demande ensuite à la montre. */
    internal enum class Received {
        /** Chemin inconnu : rien. */
        NONE,

        /** Republier l'état (demande d'état, ou demande sans effet). */
        STATE,

        /** Réglages changés : redessiner les surfaces et republier l'état. */
        CHANGED,
    }

    /**
     * Traite un message du téléphone ([SyncMessage] : numéro, puis contenu). Le numéro n'est noté qu'une fois la
     * demande traitée : l'état qui le porte la contient. Une demande que la montre n'a pas pu appliquer est notée
     * refusée ([SyncMessage.REFUSED]) : calendrier illisible, champ inconnu, écriture impossible.
     */
    internal suspend fun receive(settings: SettingsRepository, path: String, data: ByteArray): Received {
        val (request, text) = SyncMessage.unwrap(data.toString(Charsets.UTF_8))
        var mark = ""
        val result = when (path) {
            SyncPaths.SETTINGS -> {
                val rejected = SettingsCodec.rejectedKeys(text)
                if (rejected == null || rejected.isNotEmpty()) {
                    // Champ inconnu ou valeur illisible (téléphone plus récent) : rien n'est appliqué à moitié.
                    mark = SyncMessage.REFUSED
                    Received.STATE
                } else {
                    val saved = settings.update { before ->
                        val after = SettingsCodec.applyPatch(before, text)
                        // Lieu choisi sur le téléphone : comme sur la montre, pas de carte « Vous avez changé de fuseau
                        // horaire » pour une ville d'un autre fuseau (16/12).
                        if (after.place == before.place) after else after.copy(zoneAcknowledged = ZoneId.systemDefault().id)
                    }
                    if (!saved) mark = SyncMessage.NOT_SAVED
                    Received.CHANGED
                }
            }
            SyncPaths.TIMETABLE -> {
                val timetable = if (text.isBlank()) null else MosqueTimetable.decode(text)
                if (text.isNotBlank() && timetable == null) {
                    // Calendrier illisible : on garde celui de la montre.
                    mark = SyncMessage.REFUSED
                    Received.STATE
                } else {
                    if (!settings.update { it.copy(timetable = timetable) }) mark = SyncMessage.NOT_SAVED
                    Received.CHANGED
                }
            }
            // SETUP_DONE : noté par SyncService pour l'accueil ; ici, seulement l'accusé de réception.
            SyncPaths.HELLO, SyncPaths.SETUP_DONE -> Received.STATE
            else -> return Received.NONE
        }
        if (request.isNotEmpty()) lastRequest = SyncMessage.record(lastRequest, request, mark)
        return result
    }

    /**
     * Message que la montre n'a pas pu traiter (erreur, délai dépassé) : son numéro est noté « non enregistré », pour
     * que le téléphone ne le croie pas fait (4e tour).
     */
    internal fun notSaved(data: ByteArray) {
        val (request, _) = SyncMessage.unwrap(data.toString(Charsets.UTF_8))
        if (request.isNotEmpty()) lastRequest = SyncMessage.record(lastRequest, request, SyncMessage.NOT_SAVED)
    }

    private fun versionCode(context: Context): Long = try {
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
    } catch (e: Exception) {
        0L
    }
}
