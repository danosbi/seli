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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.geo.LocationReader
import tech.bagaly.seli.seli
import java.time.ZoneId

/** Réglages de l'appli et leurs modifications, partagés par tous les écrans. */
class SeliViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = app.seli.settings
    private val cities = app.seli.cities
    private val labels = Labels(app)

    /** Fuseau de la montre, relu à chaque retour au premier plan. */
    private val deviceZone = MutableStateFlow(ZoneId.systemDefault())

    /**
     * Réglages enregistrés. En position automatique, le fuseau du lieu ne suit celui de la montre qu'une fois la
     * position relue après un changement de fuseau (décision du 01/12, BC32) : jusque-là, les horaires restent ceux
     * du lieu d'avant, à son heure, avec la note « Horaires à l'heure de … » et le bouton « Actualiser la position ».
     */
    val settings: StateFlow<SeliSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Position automatique pas encore relue depuis le changement de fuseau de la montre (BC32). */
    val travelPending: StateFlow<Boolean> = repo.settings
        .combine(deviceZone) { s, zone -> travelPending(s, zone) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Lecture de la position en cours (bouton « Actualiser la position »). */
    val locating = MutableStateFlow(false)

    /** Lecture de la position (interne : remplacée dans les tests). */
    internal var readLocation: suspend (afterTravel: Boolean) -> android.location.Location? =
        { LocationReader.current(getApplication(), it) }
    internal var canLocate: () -> Boolean = { LocationReader.hasPermission(getApplication()) }

    /**
     * Fuseau changé pendant que l'appli est ouverte (arrivée d'un voyage) : même chose qu'un retour au premier plan,
     * sinon le bouton « Actualiser la position » n'apparaissait qu'à la réouverture (revue du 02/12).
     */
    private val zoneReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) = onForeground()
    }

    init {
        androidx.core.content.ContextCompat.registerReceiver(
            app, zoneReceiver, android.content.IntentFilter(android.content.Intent.ACTION_TIMEZONE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(zoneReceiver)
    }

    /** Retour au premier plan : fuseau de la montre relu, position relue si elle a plus de 6 h ou après un voyage. */
    fun onForeground() {
        deviceZone.value = ZoneId.systemDefault()
        refreshLocationIfStale()
    }

    /** Bouton « Actualiser la position » : lecture tout de suite, quel que soit l'âge de la dernière. */
    fun refreshLocationNow() {
        deviceZone.value = ZoneId.systemDefault()
        refreshLocation(force = true)
    }

    fun update(transform: (SeliSettings) -> SeliSettings) {
        viewModelScope.launch {
            // Stockage plein : l'écriture échoue sans faire planter l'appli (revue du 02/12).
            try {
                repo.update(transform)
            } catch (e: java.io.IOException) {
                android.util.Log.w("Seli", "réglages non enregistrés", e)
            }
        }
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
    fun refreshLocationIfStale() = refreshLocation(force = false)

    private fun refreshLocation(force: Boolean) {
        // Une seule lecture à la fois : le drapeau est posé avant toute suspension (revue du 02/12).
        if (locating.value) return
        locating.value = true
        viewModelScope.launch {
            try {
                readAndStore(force)
            } finally {
                locating.value = false
            }
        }
    }

    private suspend fun readAndStore(force: Boolean) {
        run {
            val now = System.currentTimeMillis()
            val current = repo.settings.first()
            val place = current.place ?: return@run
            if (current.locationMode != LocationMode.AUTOMATIC) return@run
            // Fuseau de la montre différent de celui du lieu : on a voyagé, la position est relue tout de suite, sans
            // attendre les 6 h (essai de voyage du 01/12, point 9 de la revue).
            val device = ZoneId.systemDefault()
            val travelled = place.zoneId != device
            if ((!force && !current.locationIsStale(now) && !travelled) || !canLocate()) return@run
            run {
                val fix = readLocation(travelled)
                // Après un voyage, sans position fraîche : rien n'est noté ; le lieu d'avant garde son fuseau (BC32),
                // et la lecture sera refaite au prochain retour ou par le bouton « Actualiser la position ».
                if (fix == null && travelled) return@run
                val moved = fix != null &&
                    CityIndex.distanceKm(place.latitude, place.longitude, fix.latitude, fix.longitude) > SeliSettings.LOCATION_MOVE_KM
                // Pendant la lecture (jusqu'à une minute), l'utilisateur a pu choisir une ville ou changer de mode :
                // rien n'est écrit sur un lieu qui n'est plus celui lu au départ (revue du 02/12).
                fun unchanged(s: SeliSettings) = s.locationMode == LocationMode.AUTOMATIC && s.place == place
                if (fix == null) {
                    // Aucune position (localisation coupée, à l'intérieur) : nouvel essai dans 30 min, pas dans 6 h.
                    val retry = now - SeliSettings.LOCATION_REFRESH_MS + RETRY_WITHOUT_FIX_MS
                    repo.update { if (unchanged(it)) it.copy(locationCheckedAt = retry) else it }
                    return@run
                }
                if (!moved) {
                    // Pas bougé : le fuseau du lieu suit celui de la montre (cahier 5).
                    repo.update { if (unchanged(it)) it.copy(locationCheckedAt = now, place = it.place?.copy(zoneId = device)) else it }
                    return@run
                }
                val nearest = withContext(Dispatchers.Default) { cities.index().nearest(fix.latitude, fix.longitude) }
                repo.update { s ->
                    if (!unchanged(s)) return@update s
                    s.copy(
                        locationCheckedAt = now,
                        place = place.copy(
                            latitude = fix.latitude,
                            longitude = fix.longitude,
                            zoneId = device,
                            name = nearest?.displayName(labels.isFrench) ?: place.name,
                            countryCode = nearest?.countryCode ?: place.countryCode,
                        ),
                    )
                }
            }
        }
    }

    companion object {
        /** Sans position obtenue, nouvel essai au bout de 30 min (revue du 02/12). */
        const val RETRY_WITHOUT_FIX_MS = 30 * 60 * 1000L

        /** Position automatique dont le fuseau n'est plus celui de la montre : position à relire (BC32). */
        fun travelPending(s: SeliSettings?, device: ZoneId = ZoneId.systemDefault()): Boolean =
            s?.locationMode == LocationMode.AUTOMATIC && s.place != null && s.place!!.zoneId != device
    }
}
