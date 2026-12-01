package tech.bagaly.seli.geo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Lecture ponctuelle de la position approximative (cahier 5 et 18.4).
 *
 * Appelée uniquement depuis l'activité au premier plan, jamais depuis la tuile ni la complication.
 * `LocationManager` d'Android, sans Google Play Services : aucune dépendance réseau.
 */
object LocationReader {

    private const val TIMEOUT_MS = 20_000L

    /** Une position de moins de 30 min suffit (quelques km = quelques secondes d'écart sur les horaires). */
    private const val RECENT_ENOUGH_MS = 30 * 60 * 1000L

    /** Au-delà, une position connue n'est plus utilisée, même en dernier recours. */
    private const val LAST_RESORT_MAX_AGE_MS = 6 * 3600 * 1000L

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * @param afterTravel le fuseau de la montre a changé depuis la dernière lecture : une position fraîche est
     *   demandée d'abord, et une position connue n'est reprise que si elle a moins de 30 min (essai de voyage du
     *   01/12 : avec 6 h, la position de la ville de départ revenait après un vol).
     */
    @Suppress("MissingPermission") // vérifiée par hasPermission() ; SecurityException rattrapée.
    suspend fun current(context: Context, afterTravel: Boolean = false): Location? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        return try {
            fun known() = providers.mapNotNull { manager.getLastKnownLocation(it) }
            val now = SystemClock.elapsedRealtimeNanos()
            if (!afterTravel) freshest(known(), now, RECENT_ENOUGH_MS)?.let { return it }
            for (provider in providers) {
                val fix = withTimeoutOrNull(TIMEOUT_MS) { currentFrom(context, manager, provider) }
                if (fix != null) return fix
            }
            // Dernier recours : la plus récente des positions connues, si elle a moins de 6 h (une position de
            // plusieurs jours pourrait être celle d'avant un voyage, revue du 01/12, BC12) ; 30 min après un voyage.
            freshest(known(), SystemClock.elapsedRealtimeNanos(), if (afterTravel) RECENT_ENOUGH_MS else LAST_RESORT_MAX_AGE_MS)
        } catch (_: SecurityException) {
            null
        }
    }

    /** La plus récente des positions [known] de moins de [maxAgeMs] à l'instant [nowNanos] (horloge depuis le démarrage). */
    internal fun freshest(known: List<Location>, nowNanos: Long, maxAgeMs: Long): Location? =
        known.filter { nowNanos - it.elapsedRealtimeNanos < maxAgeMs * 1_000_000 }.maxByOrNull { it.elapsedRealtimeNanos }

    @Suppress("MissingPermission") // vérifiée par hasPermission() ; SecurityException rattrapée.
    private suspend fun currentFrom(context: Context, manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            manager.getCurrentLocation(provider, signal, context.mainExecutor) { location ->
                if (cont.isActive) cont.resume(location)
            }
        }
}
