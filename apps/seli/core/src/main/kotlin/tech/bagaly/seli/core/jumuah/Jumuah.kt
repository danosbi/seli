package tech.bagaly.seli.core.jumuah

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.geo.CityIndex
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Heure de la Joumou'a à la mosquée, et le lieu où elle a été réglée (elle ne vaut que là). */
data class JumuahTime(val time: LocalTime, val latitude: Double, val longitude: Double) {
    constructor(time: LocalTime, place: Place) : this(time, place.latitude, place.longitude)
}

/** Ce que devient l'heure réglée un vendredi donné. */
enum class JumuahState {
    /** Aucune heure réglée : la Joumou'a est à l'heure du Dhohr (défaut). */
    LIKE_DHUHR,

    /** L'heure réglée remplace celle du Dhohr. */
    USED,

    /** Réglée pour une autre ville : heure du Dhohr. */
    ELSEWHERE,

    /** Avant le Chourouq ou après l'Asr ce jour-là : heure du Dhohr. */
    OUT_OF_RANGE,
}

/**
 * Heure de la Joumou'a (décision de Daouda du 11/12/2026) : des mosquées prient à heure fixe toute l'année.
 *
 * **Facultatif et jamais bloquant** : sans réglage, rien ne change (heure du Dhohr) ; une heure qui ne convient pas
 * (autre ville, hors de l'intervalle Chourouq – Asr) est ignorée ce jour-là, les six heures restent dans l'ordre.
 */
object Jumuah {

    /** Rappel de la Joumou'a : à l'heure, ou en avance (le temps d'aller à la mosquée), en minutes. */
    val ADVANCES = listOf(0, 15, 30, 45)

    /** Ce que devient l'heure réglée pour [day], les horaires calculés d'un vendredi. */
    fun state(day: PrayerDay, place: Place, settings: SeliSettings): JumuahState {
        val jumuah = settings.jumuah ?: return JumuahState.LIKE_DHUHR
        val km = CityIndex.distanceKm(jumuah.latitude, jumuah.longitude, place.latitude, place.longitude)
        if (km > SeliSettings.LOCATION_MOVE_KM) return JumuahState.ELSEWHERE
        val at = instantOf(day, jumuah)
        val inRange = at > day[PrayerKind.SUNRISE].instant && at < day[PrayerKind.ASR].instant
        return if (inRange) JumuahState.USED else JumuahState.OUT_OF_RANGE
    }

    /** Les horaires de [day] avec l'heure de la Joumou'a à la place de celle du Dhohr, le vendredi, si elle convient. */
    fun applyTo(day: PrayerDay, place: Place, settings: SeliSettings): PrayerDay {
        val jumuah = settings.jumuah ?: return day
        if (day.date.dayOfWeek != DayOfWeek.FRIDAY || state(day, place, settings) != JumuahState.USED) return day
        return day.copy(
            times = day.times + (PrayerKind.DHUHR to PrayerTime(instantOf(day, jumuah))),
            // Même heure que le Dhohr (souvent en hiver) : rien à montrer en plus.
            fridayDhuhr = day[PrayerKind.DHUHR].takeIf { it.instant != instantOf(day, jumuah) },
        )
    }

    /** Le vendredi en cours, ou le prochain. */
    fun fridayFrom(date: LocalDate): LocalDate =
        date.with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))

    private fun instantOf(day: PrayerDay, jumuah: JumuahTime) = day.date.atTime(jumuah.time).atZone(day.zoneId).toInstant()
}
