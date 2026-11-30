package tech.bagaly.seli.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.geo.LocationReader
import tech.bagaly.seli.seli

/** Réglages de l'appli et leurs modifications, partagés par tous les écrans. */
class SeliViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = app.seli.settings
    private val cities = app.seli.cities
    private val labels = Labels(app)

    val settings: StateFlow<SeliSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun update(transform: (SeliSettings) -> SeliSettings) {
        viewModelScope.launch { repo.update(transform) }
    }

    /** Réponse à la question de la veille depuis l'écran Aujourd'hui. */
    fun answerEve(eveDate: java.time.LocalDate, answer: tech.bagaly.seli.core.eve.EveAnswer) {
        viewModelScope.launch { tech.bagaly.seli.reminders.Reminders.answer(getApplication(), eveDate, answer) }
    }

    /**
     * Mode automatique, appli au premier plan : relit la position au plus toutes les 6 h ; ne la
     * remplace que si l'on s'est déplacé de plus de 25 km (cahier 5). Jamais depuis la tuile ni
     * les complications (cahier 18.4).
     */
    fun refreshLocationIfStale() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val current = repo.settings.first()
            val place = current.place ?: return@launch
            if (!current.locationIsStale(now) || !LocationReader.hasPermission(getApplication())) return@launch
            val fix = LocationReader.current(getApplication())
            val moved = fix != null &&
                CityIndex.distanceKm(place.latitude, place.longitude, fix.latitude, fix.longitude) > SeliSettings.LOCATION_MOVE_KM
            if (fix == null || !moved) {
                repo.update { it.copy(locationCheckedAt = now) }
                return@launch
            }
            val nearest = cities.index().nearest(fix.latitude, fix.longitude)
            repo.update { s ->
                s.copy(
                    locationCheckedAt = now,
                    place = place.copy(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        name = nearest?.displayName(labels.isFrench) ?: place.name,
                        countryCode = nearest?.countryCode ?: place.countryCode,
                    ),
                )
            }
        }
    }
}
