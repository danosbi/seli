package tech.bagaly.seli.geo

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tech.bagaly.seli.core.geo.CityIndex
import java.io.FileNotFoundException
import java.util.zip.GZIPInputStream

/**
 * Liste de villes GeoNames (assets-shared/cities.tsv.gz, partagée avec l'appli du téléphone), chargée à la première recherche seulement.
 * À la construction, AGP décompresse les assets « .gz » et les renomme (« cities.tsv ») ; le fichier
 * reste compressé dans l'APK. On lit l'une ou l'autre forme.
 */
class CityRepository(private val context: Context) {
    private val mutex = Mutex()
    private var index: CityIndex? = null

    suspend fun index(): CityIndex = mutex.withLock {
        index ?: withContext(Dispatchers.IO) {
            val stream = try {
                context.assets.open(PLAIN)
            } catch (_: FileNotFoundException) {
                GZIPInputStream(context.assets.open(GZIPPED))
            }
            stream.bufferedReader().use { CityIndex.read(it) }
        }.also { index = it }
    }

    private companion object {
        const val PLAIN = "cities.tsv"
        const val GZIPPED = "cities.tsv.gz"
    }
}
