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

    @Suppress("MissingPermission") // vérifiée par hasPermission() ; SecurityException rattrapée.
    suspend fun current(context: Context): Location? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        return try {
            val recent = providers.mapNotNull { manager.getLastKnownLocation(it) }
                .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < RECENT_ENOUGH_MS * 1_000_000 }
                .maxByOrNull { it.elapsedRealtimeNanos }
            if (recent != null) return recent
            for (provider in providers) {
                val fix = withTimeoutOrNull(TIMEOUT_MS) { currentFrom(context, manager, provider) }
                if (fix != null) return fix
            }
            // Dernier recours : la plus récente des positions connues, si elle a moins de 6 h (une position de
            // plusieurs jours pourrait être celle d'avant un voyage, revue du 01/12, BC12).
            providers.mapNotNull { manager.getLastKnownLocation(it) }
                .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < LAST_RESORT_MAX_AGE_MS * 1_000_000 }
                .maxByOrNull { it.elapsedRealtimeNanos }
        } catch (_: SecurityException) {
            null
        }
    }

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
