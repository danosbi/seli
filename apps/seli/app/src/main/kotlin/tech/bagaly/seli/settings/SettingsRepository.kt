package tech.bagaly.seli.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import tech.bagaly.seli.core.settings.SeliSettings

/**
 * Réglages de l'appli, enregistrés sur la montre (DataStore). Rien ne quitte l'appareil.
 * [onChanged] est appelé après chaque modification (recalcul des complications et de la tuile).
 */
class SettingsRepository(
    private val store: DataStore<Preferences>,
    private val onChanged: () -> Unit = {},
) {

    val settings: Flow<SeliSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { SettingsMapping.read(it) }

    /**
     * Lecture pour les tâches de fond (réveils) : null si le fichier ne se lit pas, au lieu des réglages par défaut
     * qui annuleraient tous les rappels (revue du 02/12).
     */
    suspend fun readOrNull(): SeliSettings? = try {
        SettingsMapping.read(store.data.first())
    } catch (e: IOException) {
        null
    }

    /** Vrai si les réglages sont enregistrés (ou déjà tels quels) ; faux si l'écriture a échoué. */
    suspend fun update(transform: (SeliSettings) -> SeliSettings): Boolean {
        var changed = false
        try {
            store.edit { prefs ->
                val before = SettingsMapping.read(prefs)
                val after = transform(before)
                if (after != before) {
                    SettingsMapping.write(prefs, after)
                    changed = true
                }
            }
        } catch (e: IOException) {
            // Stockage plein : l'écriture échoue sans faire planter l'appli, d'où qu'elle vienne (revues du 02/12 et
            // du 11/12 : lieu, ville et réponse de la veille n'étaient pas protégés).
            Log.w("Seli", "réglages non enregistrés", e)
            return false
        }
        if (changed) onChanged()
        return true
    }
}
