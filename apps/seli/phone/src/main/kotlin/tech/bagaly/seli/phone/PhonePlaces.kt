package tech.bagaly.seli.phone

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.geo.Place
import java.io.FileNotFoundException
import java.time.ZoneId
import java.util.zip.GZIPInputStream
import kotlin.coroutines.resume

/** Villes (liste GeoNames de la montre, hors ligne) et position approximative du téléphone. */
class PhonePlaces(private val context: Context) {

    /** Liste lue une fois par processus : chaque ouverture du choix de ville la relisait (3 s, essai du 13/12). */
    private companion object {
        val mutex = Mutex()
        var index: CityIndex? = null
    }

    suspend fun index(): CityIndex = mutex.withLock {
        index ?: withContext(Dispatchers.IO) {
            val stream = try {
                context.assets.open("cities.tsv")
            } catch (_: FileNotFoundException) {
                GZIPInputStream(context.assets.open("cities.tsv.gz"))
            }
            stream.bufferedReader().use { CityIndex.read(it) }
        }.also { index = it }
    }

    /** Localisation allumée dans les paramètres du téléphone. */
    fun locationOn(): Boolean =
        context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) ?: false

    /**
     * Lieu à la position approximative du téléphone, nommé d'après la ville la plus proche ; null sans position.
     * Il faut la permission de position approximative (demandée par l'écran).
     */
    @SuppressLint("MissingPermission")
    suspend fun fromPhone(french: Boolean): Place? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        // Le GPS exige la position précise avant Android 12 (SecurityException avec la seule position approximative,
        // revue du 12/12) : seulement le fournisseur fusionné ou le réseau.
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && manager.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            Build.VERSION.SDK_INT >= 31 && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> return null
        }
        val location = try {
            withTimeoutOrNull(20_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    // ContextCompat : Context.getMainExecutor n'existe qu'à partir d'Android 9 (minSdk 26).
                    LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context)) { cont.resume(it) }
                }
            }
        } catch (_: SecurityException) {
            null
        } ?: runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: return null
        val cities = index()
        val city = cities.nearest(location.latitude, location.longitude)
        val zone = cities.zoneAt(location.latitude, location.longitude) ?: ZoneId.systemDefault()
        return Place(location.latitude, location.longitude, zone, city?.displayName(french), city?.countryCode)
    }
}
