package tech.bagaly.seli.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.geo.LocationReader
import tech.bagaly.seli.seli
import tech.bagaly.seli.settings.SettingsRepository
import java.time.ZoneId

/** Réglages de l'appli et leurs modifications, partagés par tous les écrans. */
class SeliViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = app.seli.settings
    private val cities = app.seli.cities
    private val labels = Labels(app)

    /**
     * Fuseau de la montre, relu à chaque retour au premier plan : en position automatique, les horaires suivent
     * le fuseau de la montre même si l'appli est restée ouverte pendant un voyage (revue du 01/12, BC11).
     */
    private val deviceZone = MutableStateFlow(ZoneId.systemDefault())

    val settings: StateFlow<SeliSettings?> = repo.settings
        .combine(deviceZone) { s, zone -> SettingsRepository.withDeviceZone(s, zone) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Retour au premier plan : fuseau de la montre relu, position relue si elle a plus de 6 h. */
    fun onForeground() {
        deviceZone.value = ZoneId.systemDefault()
        refreshLocationIfStale()
    }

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
            // Fuseau de la montre différent de celui de la dernière lecture : on a voyagé, la position est relue
            // tout de suite, sans attendre les 6 h (essai de voyage du 01/12, point 9 de la revue).
            val device = ZoneId.systemDefault()
            val travelled = current.locationMode == tech.bagaly.seli.core.settings.LocationMode.AUTOMATIC &&
                repo.stored.first().place?.zoneId != device
            if ((!current.locationIsStale(now) && !travelled) || !LocationReader.hasPermission(getApplication())) return@launch
            val fix = LocationReader.current(getApplication(), afterTravel = travelled)
            // Après un voyage, sans position fraîche : rien n'est noté, la lecture sera refaite au prochain retour
            // (sinon le lieu d'avant le voyage passait pour vérifié dans le nouveau fuseau).
            if (fix == null && travelled) return@launch
            val moved = fix != null &&
                CityIndex.distanceKm(place.latitude, place.longitude, fix.latitude, fix.longitude) > SeliSettings.LOCATION_MOVE_KM
            if (fix == null || !moved) {
                // Le fuseau enregistré suit celui de la montre : la relecture n'est pas refaite à chaque ouverture.
                repo.update { it.copy(locationCheckedAt = now, place = it.place?.copy(zoneId = device)) }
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
