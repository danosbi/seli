package tech.bagaly.seli.ui.onboarding

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.geo.City
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.suggest.MethodSuggestion
import tech.bagaly.seli.core.suggest.MethodSuggestions
import tech.bagaly.seli.geo.LocationReader
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.withAppLocale
import java.time.LocalDate
import java.time.ZoneId

/** État et actions de l'onboarding (cahier 10, écran 1). Tout est enregistré au fil des écrans. */
class OnboardingViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = app.seli.settings
    private val cities = app.seli.cities
    /** Langue et chiffres choisis dans l'appli, relus à chaque usage : ce modèle survit à leur changement (23/12). */
    private val labels get() = Labels(getApplication<Application>().withAppLocale())

    val settings: StateFlow<SeliSettings?> =
        repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** FAILED : aucune position en 20 s ; DISABLED : localisation coupée sur la montre (recette du 04/12, point 2). */
    enum class LocateState { IDLE, RUNNING, FAILED, DISABLED, DENIED }

    var locateState by mutableStateOf(LocateState.IDLE)
        private set
    var query by mutableStateOf<String?>(null)
        private set
    var results by mutableStateOf<List<City>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set

    private var locating: kotlinx.coroutines.Job? = null

    /** Écran quitté pendant la recherche : ne pas enregistrer ni naviguer ensuite. */
    fun cancelLocate() {
        locating?.cancel()
        locating = null
        if (locateState == LocateState.RUNNING) locateState = LocateState.IDLE
    }

    /**
     * Charge la liste des villes en avance (quelques secondes sur une montre la première fois) : à l'accueil, au choix
     * d'une ville et pendant la recherche de la position, pour que la ville la plus proche et la recherche soient
     * immédiates (14/12).
     */
    fun preloadCities() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) { cities.index() }
    }

    fun locate(onFound: () -> Unit) {
        locateState = LocateState.RUNNING
        locating?.cancel()
        preloadCities()
        locating = viewModelScope.launch {
            // Après un changement de fuseau (« Utiliser ma position » de la carte), une position fraîche d'abord : celle
            // de la ville de départ pourrait encore être en mémoire (essai de voyage du 01/12).
            val travelled = repo.settings.first().zoneChanged(ZoneId.systemDefault(), java.time.Instant.now())
            val fix = when (val result = LocationReader.read(getApplication(), afterTravel = travelled)) {
                is LocationReader.Result.Found -> result.location
                LocationReader.Result.Disabled -> {
                    locateState = LocateState.DISABLED
                    return@launch
                }
                LocationReader.Result.NoPermission -> {
                    locateState = LocateState.DENIED
                    return@launch
                }
                LocationReader.Result.NotFound -> {
                    locateState = LocateState.FAILED
                    return@launch
                }
            }
            // La ville la plus proche donne un nom lisible, le pays (pour suggérer la méthode) et le fuseau du lieu : ses
            // horaires sont à son heure, même si la montre est réglée sur un autre fuseau (décision du 05/12).
            val (nearest, zone) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val index = cities.index()
                index.nearest(fix.latitude, fix.longitude) to index.zoneAt(fix.latitude, fix.longitude)
            }
            val place = Place(
                latitude = fix.latitude,
                longitude = fix.longitude,
                zoneId = zone ?: ZoneId.systemDefault(),
                name = nearest?.displayName(labels.isFrench),
                countryCode = nearest?.countryCode,
            )
            // Lieu choisi : la carte « Vous avez changé de fuseau horaire » n'a plus lieu d'être (décision du 05/12).
            repo.update {
                it.copy(
                    locationMode = LocationMode.AUTOMATIC, place = place, locationCheckedAt = System.currentTimeMillis(),
                    zoneAcknowledged = ZoneId.systemDefault().id,
                )
            }
            locateState = LocateState.IDLE
            onFound()
        }
    }

    fun permissionDenied() {
        locateState = LocateState.DENIED
    }

    fun search(text: String) {
        query = text
        searching = true
        viewModelScope.launch {
            // Recherche dans 31 000 villes : hors du fil principal (revue du 02/12).
            results = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { cities.index().search(text) }
            searching = false
        }
    }

    fun chooseCity(city: City, onDone: () -> Unit) {
        viewModelScope.launch {
            // Fuseau inconnu : impossible, la liste écarte ces villes (CityIndex.read) ; on ne choisit rien.
            val place = city.toPlace(labels.isFrench) ?: return@launch
            repo.update { it.copy(locationMode = LocationMode.CITY, place = place, zoneAcknowledged = ZoneId.systemDefault().id) }
            onDone()
        }
    }

    fun suggestion(settings: SeliSettings): MethodSuggestion =
        MethodSuggestions.bundled.forCountry(settings.place?.countryCode)

    /** Horaires du jour avec une méthode donnée, pour comparer 12°, 15° et 18° côte à côte. */
    fun todayWith(settings: SeliSettings, method: Method): PrayerDay? {
        val place = settings.place ?: return null
        return PrayerCalculator.compute(LocalDate.now(place.zoneId), place, settings.calc.copy(method = method))
    }

    fun fajrIsha(settings: SeliSettings, method: Method): Pair<String, String>? {
        val day = todayWith(settings, method) ?: return null
        return labels.time(day[PrayerKind.FAJR], day.zoneId) to labels.time(day[PrayerKind.ISHA], day.zoneId)
    }

    fun chooseMethod(method: Method, onDone: () -> Unit) = save(onDone) {
        it.copy(calc = it.calc.copy(method = method), methodConfirmed = true)
    }

    fun chooseAsr(asr: AsrSchool, onDone: () -> Unit) = save(onDone) { it.copy(calc = it.calc.copy(asr = asr)) }

    fun setReminders(enabled: Boolean) = save({}) { it.copy(remindersEnabled = enabled) }

    fun setStrongVibration(on: Boolean) = save({}) { it.copy(strongVibration = on) }

    /** Vrai quand on vient de toucher « Configurer sur le téléphone » (faux à la reprise de l'accueil). */
    var openPhone = false

    fun finish(onDone: () -> Unit) = save({
        OnboardingProgress.clear(getApplication())
        onDone()
    }) { it.copy(onboardingDone = true) }

    private fun save(onDone: () -> Unit, transform: (SeliSettings) -> SeliSettings) {
        viewModelScope.launch {
            repo.update(transform)
            onDone()
        }
    }
}
