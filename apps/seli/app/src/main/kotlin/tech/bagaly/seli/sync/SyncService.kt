package tech.bagaly.seli.sync

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import tech.bagaly.seli.seli

/**
 * Messages de l'appli compagnon ([WatchSync]). Google ne les remet qu'à une appli du même paquet, signée avec la
 * même clé : aucune autre appli ne peut changer les réglages de Seli par ce chemin. Les valeurs reçues sont quand
 * même ramenées dans leurs bornes ([tech.bagaly.seli.core.sync.SettingsCodec]).
 */
class SyncService : WearableListenerService() {

    override fun onMessageReceived(event: MessageEvent) {
        val settings = seli.settings
        // Appelé sur un fil de fond du service : l'écriture des réglages est courte.
        val republish = runBlocking { WatchSync.receive(settings, event.path, event.data ?: ByteArray(0)) }
        if (republish) runBlocking { WatchSync.publish(this@SyncService, settings) }
    }
}
