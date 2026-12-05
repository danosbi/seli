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

    /**
     * Durée maximale d'une lecture, tous fournisseurs compris : « Recherche de la position… » aboutit ou échoue avec un
     * message en moins de 30 s (recette du 04/12, point 2 ; c'était jusqu'à 20 s par fournisseur, une minute en tout).
     */
    internal const val TOTAL_TIMEOUT_MS = 25_000L

    /** Une position de moins de 30 min suffit (quelques km = quelques secondes d'écart sur les horaires). */
    private const val RECENT_ENOUGH_MS = 30 * 60 * 1000L

    /** Au-delà, une position connue n'est plus utilisée, même en dernier recours. */
    private const val LAST_RESORT_MAX_AGE_MS = 6 * 3600 * 1000L

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Issue d'une lecture de la position. */
    sealed interface Result {
        data class Found(val location: Location) : Result
        /** Autorisation refusée. */
        data object NoPermission : Result
        /** Localisation coupée dans les réglages de la montre (« Localisation désactivée »). */
        data object Disabled : Result
        /** Rien en [TOTAL_TIMEOUT_MS] (à l'intérieur, sans téléphone). */
        data object NotFound : Result
    }

    /**
     * @param afterTravel le fuseau de la montre a changé depuis la dernière lecture : une position fraîche est
     *   demandée d'abord, et une position connue n'est reprise que si elle a moins de 30 min (essai de voyage du
     *   01/12 : avec 6 h, la position de la ville de départ revenait après un vol).
     */
    suspend fun current(context: Context, afterTravel: Boolean = false): Location? =
        (read(context, afterTravel) as? Result.Found)?.location

    @Suppress("MissingPermission") // vérifiée par hasPermission() ; SecurityException rattrapée.
    suspend fun read(context: Context, afterTravel: Boolean = false): Result {
        if (!hasPermission(context)) return Result.NoPermission
        val manager = context.getSystemService(LocationManager::class.java) ?: return Result.NotFound
        if (!manager.isLocationEnabled) return Result.Disabled
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        if (providers.isEmpty()) return Result.Disabled
        return try {
            fun known() = providers.mapNotNull { manager.getLastKnownLocation(it) }
            val now = SystemClock.elapsedRealtimeNanos()
            if (!afterTravel) freshest(known(), now, RECENT_ENOUGH_MS)?.let { return Result.Found(it) }
            // Les fournisseurs l'un après l'autre, chacun avec sa part du temps total (un fournisseur muet ne prend pas
            // tout le temps des suivants).
            val share = TOTAL_TIMEOUT_MS / providers.size
            var fix: Location? = null
            for (provider in providers) {
                fix = withTimeoutOrNull(share) { currentFrom(context, manager, provider) }
                if (fix != null) break
            }
            // Dernier recours : la plus récente des positions connues, si elle a moins de 6 h (une position de
            // plusieurs jours pourrait être celle d'avant un voyage, revue du 01/12, BC12) ; 30 min après un voyage.
            val result = fix ?: freshest(known(), SystemClock.elapsedRealtimeNanos(), if (afterTravel) RECENT_ENOUGH_MS else LAST_RESORT_MAX_AGE_MS)
            result?.let { Result.Found(it) } ?: Result.NotFound
        } catch (_: SecurityException) {
            Result.NoPermission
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
