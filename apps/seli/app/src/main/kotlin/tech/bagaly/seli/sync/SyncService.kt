package tech.bagaly.seli.sync

import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import tech.bagaly.seli.seli
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.surfaces.SurfaceUpdater
import tech.bagaly.seli.ui.onboarding.OnboardingProgress

/**
 * Messages de l'appli compagnon ([WatchSync]). Google ne les remet qu'à une appli du même paquet, signée avec la
 * même clé : aucune autre appli ne peut changer les réglages de Seli par ce chemin. Les valeurs reçues sont quand
 * même ramenées dans leurs bornes ([tech.bagaly.seli.core.sync.SettingsCodec]).
 */
class SyncService : WearableListenerService() {

    override fun onMessageReceived(event: MessageEvent) {
        val settings = seli.settings
        // Appelé sur un fil de fond du service. Tout est fait ici, avant de rendre la main : le service peut être
        // arrêté juste après, avant le recalcul groupé du rappel des réglages (revue du 12/12).
        runBlocking {
            // Configuration terminée sur le téléphone (16/12) : l'accueil de la montre passe à la suite. Sans effet après.
            if (event.path == SyncPaths.SETUP_DONE && settings.readOrNull()?.onboardingDone == false) {
                OnboardingProgress.setPhoneDone(this@SyncService, true)
            }
            val received = try {
                withTimeout(WatchSync.TIMEOUT_MS) { WatchSync.receive(settings, event.path, event.data ?: ByteArray(0)) }
            } catch (e: Exception) {
                // Délai dépassé pendant l'écriture : elle a pu aboutir sans le rappel des réglages ; on redessine par
                // prudence (revue du 12/12).
                Log.w("Seli", "message du téléphone non traité : ${e.javaClass.simpleName}")
                WatchSync.notSaved(event.data ?: ByteArray(0))
                WatchSync.Received.CHANGED
            }
            if (received == WatchSync.Received.CHANGED) {
                try {
                    SurfaceUpdater.refreshNow(this@SyncService)
                } catch (e: Exception) {
                    Log.w("Seli", "surfaces non redessinées : ${e.javaClass.simpleName}")
                }
            }
            if (received != WatchSync.Received.NONE) WatchSync.publish(this@SyncService, settings)
        }
    }
}
