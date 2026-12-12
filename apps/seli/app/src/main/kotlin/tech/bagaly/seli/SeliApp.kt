package tech.bagaly.seli

import android.app.Application
import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import tech.bagaly.seli.geo.CityRepository
import tech.bagaly.seli.settings.SettingsRepository
import tech.bagaly.seli.surfaces.SurfaceUpdater
import tech.bagaly.seli.sync.WatchSync

// Fichier de réglages corrompu : on repart des valeurs par défaut au lieu de planter à chaque écriture.
private val Context.settingsStore by preferencesDataStore(
    name = "seli_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SeliApp : Application() {
    val settings: SettingsRepository by lazy {
        SettingsRepository(settingsStore) {
            SurfaceUpdater.requestAll(this)
            // Appli compagnon : le téléphone voit les réglages de la montre (sans effet s'il n'y en a pas).
            WatchSync.publishSoon(this, settings)
        }
    }
    val cities: CityRepository by lazy { CityRepository(this) }

    override fun onCreate() {
        super.onCreate()
        tech.bagaly.seli.reminders.Reminders.createChannels(this)
    }
}

val Context.seli: SeliApp get() = applicationContext as SeliApp
