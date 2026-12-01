package tech.bagaly.seli.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.ZoneId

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
        .map { withDeviceZone(SettingsMapping.read(it)) }

    /** Réglages tels qu'enregistrés, sans le fuseau de la montre (pour savoir si le fuseau a changé depuis). */
    val stored: Flow<SeliSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { SettingsMapping.read(it) }

    suspend fun update(transform: (SeliSettings) -> SeliSettings) {
        var changed = false
        store.edit { prefs ->
            val before = SettingsMapping.read(prefs)
            val after = transform(before)
            if (after != before) {
                SettingsMapping.write(prefs, after)
                changed = true
            }
        }
        if (changed) onChanged()
    }

    companion object {
        /** Mode automatique : fuseau = celui de la montre, même après un voyage (cahier 5). */
        fun withDeviceZone(s: SeliSettings, zone: ZoneId = ZoneId.systemDefault()): SeliSettings {
            val place = s.place ?: return s
            return if (s.locationMode == LocationMode.AUTOMATIC && place.zoneId != zone) s.copy(place = place.copy(zoneId = zone)) else s
        }
    }
}
