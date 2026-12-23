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
import tech.bagaly.seli.withAppLocale
import java.time.ZoneId

/** Réglages de l'appli et leurs modifications, partagés par tous les écrans. */
class SeliViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = app.seli.settings
    private val cities = app.seli.cities
    /** Langue et chiffres choisis dans l'appli, relus à chaque usage : ce modèle survit à leur changement (23/12). */
    private val labels get() = Labels(getApplication<Application>().withAppLocale())

    /** Fuseau de la montre, relu à chaque retour au premier plan et à chaque changement annoncé. */
    private val deviceZone = MutableStateFlow(ZoneId.systemDefault())

    /**
     * Réglages enregistrés. Les horaires d'un lieu sont toujours à l'heure de ce lieu (décision du 05/12, recette
     * point 1, = BC32) : Niort reste à l'heure de Paris quand la montre est réglée sur Bamako, avec la note « Horaires
     * à l'heure de Niort (UTC+1) ».
     */
    val settings: StateFlow<SeliSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Fuseau de la montre en direct (la note « Horaires à l'heure de … » en dépend). */
    val zone: StateFlow<ZoneId> = deviceZone

    /**
     * La montre a changé de fuseau depuis le dernier choix du lieu (décision du 05/12, recette point 2) : carte « Vous
     * avez changé de fuseau horaire (UTC±x). Mettre à jour votre ville ? » en haut d'Aujourd'hui.
     */
    val zoneChange: StateFlow<Boolean> = repo.settings
        .combine(deviceZone) { s, zone -> s.zoneChanged(zone, java.time.Instant.now()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Lecture automatique de la position en cours (retour au premier plan, position automatique). */
    val locating = MutableStateFlow(false)

    /** Lecture de la position (interne : remplacée dans les tests). */
    internal var readLocation: suspend (afterTravel: Boolean) -> LocationReader.Result =
        { LocationReader.read(getApplication(), it) }
    internal var canLocate: () -> Boolean = { LocationReader.hasPermission(getApplication()) }

    /** Un écran de Seli est visible : la position n'est jamais lue autrement (cahier 18.4, revue du 11/12). */
    private var foreground = false

    /** Fuseau changé (arrivée d'un voyage) : appli ouverte, même chose qu'un retour au premier plan. */
    private val zoneReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            tech.bagaly.seli.DeviceZone.apply(intent)
            if (foreground) onForeground() else deviceZone.value = ZoneId.systemDefault()
        }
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
        foreground = true
        deviceZone.value = ZoneId.systemDefault()
        refreshLocationIfStale()
    }

    fun onBackground() {
        foreground = false
    }

    /** « Garder Niort » : la carte disparaît jusqu'au prochain changement de fuseau de la montre (décision du 05/12). */
    fun keepCity() {
        val device = ZoneId.systemDefault()
        deviceZone.value = device
        update { it.copy(zoneAcknowledged = device.id) }
    }

    fun update(transform: (SeliSettings) -> SeliSettings) {
        viewModelScope.launch {
            repo.update(transform)
        }
    }

    /** Réponse à la question de la veille depuis l'écran Aujourd'hui. */
    fun answerEve(eveDate: java.time.LocalDate, answer: tech.bagaly.seli.core.eve.EveAnswer) {
        viewModelScope.launch { tech.bagaly.seli.reminders.Reminders.answer(getApplication(), eveDate, answer) }
    }

    /**
     * Mode automatique, appli au premier plan : relit la position au plus toutes les 6 h ; ne change de lieu que si
     * l'on s'est déplacé de plus de 25 km (cahier 5). Jamais depuis la tuile ni les complications (cahier 18.4).
     * Après un changement de fuseau de la montre, rien n'est relu tant que la carte « Mettre à jour votre ville ? »
     * attend une réponse : l'utilisateur décide (décision du 05/12, question 2).
     */
    fun refreshLocationIfStale() {
        // Une seule lecture à la fois : le drapeau est posé avant toute suspension (revue du 02/12).
        if (locating.value) return
        locating.value = true
        viewModelScope.launch {
            try {
                readAndStore()
            } finally {
                locating.value = false
            }
        }
    }

    private suspend fun readAndStore() {
        val now = System.currentTimeMillis()
        val current = repo.settings.first()
        val place = current.place ?: return
        if (current.locationMode != LocationMode.AUTOMATIC) return
        val device = ZoneId.systemDefault()
        // Fuseau de la montre changé : la carte « Mettre à jour votre ville ? » attend la réponse de l'utilisateur
        // (Utiliser ma position, Choisir une ville, Garder) ; aucune relecture d'ici là (décision du 05/12, question 2).
        val travelled = current.zoneChanged(device, java.time.Instant.ofEpochMilli(now))
        if (travelled || !current.locationIsStale(now) || !canLocate()) return
        val fix = (readLocation(false) as? LocationReader.Result.Found)?.location
        // Pendant la lecture (jusqu'à 20 s), l'utilisateur a pu choisir une ville ou changer de mode : rien n'est écrit
        // sur un lieu qui n'est plus celui lu au départ (revue du 02/12).
        fun unchanged(s: SeliSettings) = s.locationMode == LocationMode.AUTOMATIC && s.place == place
        if (fix == null) {
            // Localisation coupée, à l'intérieur : nouvel essai dans 30 min.
            val retry = now - SeliSettings.LOCATION_REFRESH_MS + RETRY_WITHOUT_FIX_MS
            repo.update { if (unchanged(it)) it.copy(locationCheckedAt = retry) else it }
            return
        }
        val index = withContext(Dispatchers.Default) { cities.index() }
        val moved = CityIndex.distanceKm(place.latitude, place.longitude, fix.latitude, fix.longitude) > SeliSettings.LOCATION_MOVE_KM
        val updated = if (moved) {
            val nearest = withContext(Dispatchers.Default) { index.nearest(fix.latitude, fix.longitude) }
            place.copy(
                latitude = fix.latitude,
                longitude = fix.longitude,
                zoneId = index.zoneAt(fix.latitude, fix.longitude) ?: device,
                name = nearest?.displayName(labels.isFrench) ?: place.name,
                countryCode = nearest?.countryCode ?: place.countryCode,
            )
        } else {
            // Pas bougé : même lieu, à son heure (un fuseau pris autrefois sur la montre est corrigé).
            place.copy(zoneId = withContext(Dispatchers.Default) { index.zoneAt(place.latitude, place.longitude) } ?: place.zoneId)
        }
        val at = java.time.Instant.ofEpochMilli(now)
        // Lieu trouvé dans le fuseau de la montre : la question est réglée. Sinon (même ville, fuseau de la montre
        // changé à la main ou à l'étranger) : la carte reste, à l'utilisateur de choisir.
        val settled = updated.zoneId.rules.getOffset(at) == device.rules.getOffset(at)
        repo.update { s ->
            if (!unchanged(s)) return@update s
            s.copy(locationCheckedAt = now, place = updated, zoneAcknowledged = if (settled) device.id else s.zoneAcknowledged)
        }
    }

    companion object {
        /** Sans position obtenue, nouvel essai au bout de 30 min (revue du 02/12). */
        const val RETRY_WITHOUT_FIX_MS = 30 * 60 * 1000L
    }
}
