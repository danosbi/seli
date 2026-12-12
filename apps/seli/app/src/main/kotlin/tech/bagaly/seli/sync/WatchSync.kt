package tech.bagaly.seli.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.settings.SettingsRepository

/**
 * Échange avec l'appli compagnon du téléphone (décision du 12/12), par la Wearable Data Layer : Bluetooth entre les
 * deux appareils, sans Internet. La montre reste maîtresse de ses réglages et marche seule : sans téléphone relié,
 * ou sans les services Google, la publication échoue en silence.
 *
 * - La montre publie son état ([SyncPaths.STATE]) après chaque changement de réglages et quand le téléphone le demande.
 * - Le téléphone envoie des messages : réglages modifiés, calendrier de la mosquée, demande d'état.
 */
object WatchSync {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val publishing = Mutex()

    /** Publie l'état actuel, en tâche de fond. */
    fun publishSoon(context: Context, settings: SettingsRepository) {
        val app = context.applicationContext
        scope.launch { publish(app, settings) }
    }

    suspend fun publish(context: Context, settings: SettingsRepository) = publishing.withLock {
        val current = settings.readOrNull() ?: return@withLock
        try {
            val request = PutDataMapRequest.create(SyncPaths.STATE).apply {
                state(current, versionCode(context)).forEach { (k, v) ->
                    when (v) {
                        is String -> dataMap.putString(k, v)
                        is Long -> dataMap.putLong(k, v)
                    }
                }
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(request).await()
        } catch (e: Exception) {
            // Pas de téléphone, pas de services Google, Bluetooth coupé : la montre continue sans.
            Log.i("Seli", "état non publié : ${e.javaClass.simpleName}")
        }
    }

    /**
     * Contenu de la donnée [SyncPaths.STATE]. L'heure de mise à jour n'y figure pas : une donnée identique n'est pas
     * renvoyée au téléphone, ce qui évite des échanges inutiles.
     */
    internal fun state(s: SeliSettings, version: Long): Map<String, Any> = mapOf(
        SyncPaths.KEY_SETTINGS to SettingsCodec.encode(s),
        SyncPaths.KEY_VERSION to version,
        SyncPaths.KEY_TIMETABLE to (s.timetable?.encode() ?: ""),
    )

    /**
     * Traite un message du téléphone. Renvoie vrai si l'état doit être republié sans que les réglages aient changé
     * (un changement de réglages republie déjà l'état, par le rappel du dépôt).
     */
    internal suspend fun receive(settings: SettingsRepository, path: String, data: ByteArray): Boolean {
        val text = data.toString(Charsets.UTF_8)
        when (path) {
            SyncPaths.SETTINGS -> settings.update { SettingsCodec.applyPatch(it, text) }
            SyncPaths.TIMETABLE -> {
                if (text.isBlank()) {
                    settings.update { it.copy(timetable = null) }
                } else {
                    // Calendrier illisible : on garde celui de la montre.
                    val timetable = MosqueTimetable.decode(text) ?: return true
                    settings.update { it.copy(timetable = timetable) }
                }
            }
            SyncPaths.HELLO -> return true
            else -> return false
        }
        return false
    }

    private fun versionCode(context: Context): Long = try {
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
    } catch (e: Exception) {
        0L
    }
}
