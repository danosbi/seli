package tech.bagaly.seli

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import tech.bagaly.seli.geo.CityRepository
import tech.bagaly.seli.settings.SettingsRepository

private val Context.settingsStore by preferencesDataStore(name = "seli_settings")

class SeliApp : Application() {
    val settings: SettingsRepository by lazy { SettingsRepository(settingsStore) }
    val cities: CityRepository by lazy { CityRepository(this) }
}

val Context.seli: SeliApp get() = applicationContext as SeliApp
