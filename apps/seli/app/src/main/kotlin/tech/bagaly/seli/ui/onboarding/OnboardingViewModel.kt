package tech.bagaly.seli.ui.onboarding

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
import java.time.LocalDate
import java.time.ZoneId

/** État et actions de l'onboarding (cahier 10, écran 1). Tout est enregistré au fil des écrans. */
class OnboardingViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = app.seli.settings
    private val cities = app.seli.cities
    private val labels = Labels(app)

    val settings: StateFlow<SeliSettings?> =
        repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    enum class LocateState { IDLE, RUNNING, FAILED, DENIED }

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

    fun locate(onFound: () -> Unit) {
        locateState = LocateState.RUNNING
        locating?.cancel()
        locating = viewModelScope.launch {
            val fix = LocationReader.current(getApplication())
            if (fix == null) {
                locateState = LocateState.FAILED
                return@launch
            }
            // La ville la plus proche donne un nom lisible et le pays (pour suggérer la méthode).
            val nearest = cities.index().nearest(fix.latitude, fix.longitude)
            val place = Place(
                latitude = fix.latitude,
                longitude = fix.longitude,
                zoneId = ZoneId.systemDefault(),
                name = nearest?.displayName(labels.isFrench),
                countryCode = nearest?.countryCode,
            )
            repo.update { it.copy(locationMode = LocationMode.AUTOMATIC, place = place, locationCheckedAt = System.currentTimeMillis()) }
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
            repo.update { it.copy(locationMode = LocationMode.CITY, place = place) }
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

    fun finish(onDone: () -> Unit) = save(onDone) { it.copy(onboardingDone = true) }

    private fun save(onDone: () -> Unit, transform: (SeliSettings) -> SeliSettings) {
        viewModelScope.launch {
            // Stockage plein : l'écriture échoue sans faire planter l'appli (revue du 02/12).
            try {
                repo.update(transform)
            } catch (e: java.io.IOException) {
                android.util.Log.w("Seli", "réglages non enregistrés", e)
            }
            onDone()
        }
    }
}
