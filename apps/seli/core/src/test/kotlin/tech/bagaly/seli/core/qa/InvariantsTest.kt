package tech.bagaly.seli.core.qa

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.reminders.ReminderPlan
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.assertTrue

/**
 * Revue du 02/12/2026 : règles qui doivent tenir **partout et toujours**, vérifiées sur une quarantaine de lieux
 * choisis pour leurs pièges (heure d'été des deux hémisphères, UTC+13/+14, fuseaux à 30 et 45 min, équateur,
 * Sahel, Maghreb, hautes latitudes), toute l'année 2027, plusieurs méthodes et les deux écoles de l'Asr.
 * Chaque échec est listé (lieu, date, réglage) au lieu de s'arrêter au premier.
 */
class InvariantsTest {

    private fun p(name: String, lat: Double, lon: Double, zone: String) = Place(lat, lon, ZoneId.of(zone), name)

    private val places = listOf(
        p("Paris", 48.8566, 2.3522, "Europe/Paris"), p("Niort", 46.3232, -0.4588, "Europe/Paris"),
        p("London", 51.5072, -0.1276, "Europe/London"), p("Oslo", 59.9139, 10.7522, "Europe/Oslo"),
        p("Helsinki", 60.1699, 24.9384, "Europe/Helsinki"), p("Reykjavik", 64.1466, -21.9426, "Atlantic/Reykjavik"),
        p("Tromsø", 69.6492, 18.9553, "Europe/Oslo"), p("Moscow", 55.7558, 37.6173, "Europe/Moscow"),
        p("Istanbul", 41.0082, 28.9784, "Europe/Istanbul"), p("Cairo", 30.0444, 31.2357, "Africa/Cairo"),
        p("Casablanca", 33.5731, -7.5898, "Africa/Casablanca"), p("Algiers", 36.7538, 3.0588, "Africa/Algiers"),
        p("Tunis", 36.8065, 10.1815, "Africa/Tunis"), p("Bamako", 12.6392, -8.0029, "Africa/Bamako"),
        p("Dakar", 14.7167, -17.4677, "Africa/Dakar"), p("Nouakchott", 18.0735, -15.9582, "Africa/Nouakchott"),
        p("Conakry", 9.6412, -13.5784, "Africa/Conakry"), p("Abidjan", 5.3600, -4.0083, "Africa/Abidjan"),
        p("Niamey", 13.5116, 2.1254, "Africa/Niamey"), p("Lagos", 6.5244, 3.3792, "Africa/Lagos"),
        p("Johannesburg", -26.2041, 28.0473, "Africa/Johannesburg"), p("Makkah", 21.3891, 39.8579, "Asia/Riyadh"),
        p("Medina", 24.5247, 39.5692, "Asia/Riyadh"), p("Tehran", 35.6892, 51.3890, "Asia/Tehran"),
        p("Dubai", 25.2048, 55.2708, "Asia/Dubai"), p("Karachi", 24.8607, 67.0011, "Asia/Karachi"),
        p("Kolkata", 22.5726, 88.3639, "Asia/Kolkata"), p("Kathmandu", 27.7172, 85.3240, "Asia/Kathmandu"),
        p("Dhaka", 23.8103, 90.4125, "Asia/Dhaka"), p("Jakarta", -6.2088, 106.8456, "Asia/Jakarta"),
        p("Singapore", 1.3521, 103.8198, "Asia/Singapore"), p("Tokyo", 35.6762, 139.6503, "Asia/Tokyo"),
        p("Sydney", -33.8688, 151.2093, "Australia/Sydney"), p("Lord Howe", -31.5553, 159.0821, "Australia/Lord_Howe"),
        p("Auckland", -36.8485, 174.7633, "Pacific/Auckland"), p("Chatham", -43.9535, -176.5597, "Pacific/Chatham"),
        p("Apia", -13.8333, -171.7667, "Pacific/Apia"), p("Kiritimati", 1.8721, -157.4278, "Pacific/Kiritimati"),
        p("Honolulu", 21.3069, -157.8583, "Pacific/Honolulu"), p("Anchorage", 61.2181, -149.9003, "America/Anchorage"),
        p("New York", 40.7128, -74.0060, "America/New_York"), p("Quito", -0.1807, -78.4678, "America/Guayaquil"),
        p("Santiago", -33.4489, -70.6693, "America/Santiago"), p("Ushuaia", -54.8019, -68.3030, "America/Argentina/Ushuaia"),
    )

    private val methods = listOf(Method.MF12, Method.MWL, Method.UMM_AL_QURA, Method.ISNA, Method.MOONSIGHTING, Method.EGYPT, Method.KARACHI, Method.TURKEY, Method.SINGAPORE, Method.MAROC)
    private val order = listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB, PrayerKind.ISHA)

    private fun report(failures: List<String>, what: String) {
        java.io.File("build/invariants-$what.txt").writeText(failures.joinToString("\n"))
        assertTrue(failures.isEmpty(), "$what : ${failures.size} échec(s)\n" + failures.take(40).joinToString("\n"))
    }

    @Test
    fun `horaires - ordre, minutes pleines, bonne date locale, toute l'annee`() {
        val failures = mutableListOf<String>()
        for (place in places) for (method in methods) for (asr in AsrSchool.entries) {
            val settings = CalcSettings(method = method, asr = asr)
            var d = LocalDate.of(2027, 1, 1)
            var nullDays = 0
            while (d.year == 2027) {
                val day = try {
                    PrayerCalculator.compute(d, place, settings)
                } catch (e: Exception) {
                    failures += "${place.name} $d $method $asr : exception $e"; null
                }
                if (day == null) {
                    nullDays++
                } else {
                    val t = order.map { day[it].instant }
                    if (t != t.sorted() || t.toSet().size != t.size) failures += "${place.name} $d $method $asr : ordre ${order.zip(t.map { it.atZone(place.zoneId).toLocalTime() })}"
                    if (t.any { it.epochSecond % 60 != 0L }) failures += "${place.name} $d $method $asr : minute pas pleine"
                    for (k in listOf(PrayerKind.FAJR, PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB)) {
                        val local = day[k].instant.atZone(place.zoneId)
                        // Au-delà de 60° en été (Reykjavik, Tromsø), le soleil se couche réellement après minuit.
                        val lateSunset = k == PrayerKind.MAGHRIB && abs(place.latitude) > 60 &&
                            local.toLocalDate() == d.plusDays(1) && local.hour < 1
                        if (local.toLocalDate() != d && !lateSunset) failures += "${place.name} $d $method $asr : $k le $local"
                    }
                    PrayerCalculator.compute(d.plusDays(1), place, settings)?.let { next ->
                        if (!day[PrayerKind.ISHA].instant.isBefore(next[PrayerKind.FAJR].instant)) failures += "${place.name} $d $method $asr : Icha ${day[PrayerKind.ISHA].instant} après le Fajr suivant"
                    }
                    // Le Dhohr reste près du midi solaire (ajustements de méthode : quelques minutes).
                    val noon = day[PrayerKind.DHUHR].instant.atZone(place.zoneId).toLocalTime().toSecondOfDay() / 60
                    val solarNoonUtcMin = 720 - 4 * place.longitude
                    val offsetMin = place.zoneId.rules.getOffset(day[PrayerKind.DHUHR].instant).totalSeconds / 60
                    val expected = ((solarNoonUtcMin + offsetMin) % 1440 + 1440) % 1440
                    if (abs(noon - expected) in 25.0..1415.0) failures += "${place.name} $d $method : Dhohr à $noon min, midi solaire ≈ ${expected.toInt()}"
                }
                d = d.plusDays(1)
            }
            if (abs(place.latitude) < 60 && nullDays > 0) failures += "${place.name} $method $asr : $nullDays jours sans horaires hors cercle polaire"
        }
        report(failures, "horaires")
    }

    @Test
    fun `journee - instantane valable toutes les 20 min, creneaux contigus, autour des changements d'heure`() {
        val failures = mutableListOf<String>()
        for (place in places) {
            val settings = SeliSettings(onboardingDone = true, place = place, specialDays = SpecialDaysSetting.ALL, mondayThursdayFast = true)
            // Quelques semaines qui contiennent les changements d'heure des deux hémisphères (2027).
            val starts = listOf(LocalDate.of(2027, 3, 25), LocalDate.of(2027, 4, 1), LocalDate.of(2027, 9, 23), LocalDate.of(2027, 10, 28), LocalDate.of(2027, 2, 5), LocalDate.of(2027, 6, 14), LocalDate.of(2027, 11, 18))
            for (start in starts) {
                var t = start.atStartOfDay(place.zoneId).toInstant()
                val end = t.plus(Duration.ofDays(6))
                while (t < end) {
                    try {
                        val s = SeliDay.snapshot(t, settings)
                        if (s == null) {
                            if (abs(place.latitude) < 60) failures += "${place.name} ${t.atZone(place.zoneId)} : pas d'instantané"
                        } else {
                            if (!s.next.instant.isAfter(t)) failures += "${place.name} ${t.atZone(place.zoneId)} : prochaine ${s.next.kind} pas dans le futur"
                            if (s.previous.instant.isAfter(t)) failures += "${place.name} ${t.atZone(place.zoneId)} : précédente dans le futur"
                            if (!s.following.instant.isAfter(s.next.instant)) failures += "${place.name} ${t.atZone(place.zoneId)} : suivante pas après la prochaine"
                            if (s.date != t.atZone(place.zoneId).toLocalDate()) failures += "${place.name} ${t.atZone(place.zoneId)} : date ${s.date}"
                            val f = Surface.of(s)
                            if (!f.primary.instant.isAfter(t)) failures += "${place.name} ${t.atZone(place.zoneId)} : moment principal passé"
                            val expectedList = when {
                                s.next.date == s.date.minusDays(1) -> s.date.minusDays(1) // Icha d'après minuit
                                s.showsTomorrow -> s.date.plusDays(1)
                                else -> s.date
                            }
                            if (s.listed.date != expectedList) failures += "${place.name} ${t.atZone(place.zoneId)} : liste du ${s.listed.date}"
                            if (s.next.date != s.listed.date && s.next.date != s.listed.date.plusDays(1)) failures += "${place.name} ${t.atZone(place.zoneId)} : prochaine ${s.next.kind} du ${s.next.date} hors de la liste du ${s.listed.date}"
                            ReminderPlan.next(t, settings)?.let { r -> if (r.at.isBefore(t.minus(Duration.ofMinutes(21)))) failures += "${place.name} ${t.atZone(place.zoneId)} : rappel ${r.at} trop ancien" }
                            EveQuestion.pending(t, settings)
                            EveQuestion.nextAsk(t, settings)
                        }
                    } catch (e: Exception) {
                        failures += "${place.name} ${t.atZone(place.zoneId)} : exception $e"
                    }
                    t = t.plus(Duration.ofMinutes(20))
                }
                val now = start.atTime(12, 0).atZone(place.zoneId).toInstant()
                val segments = SeliTimeline.segments(now, settings)
                segments.zipWithNext().forEach { (a, b) -> if (a.end != b.start) failures += "${place.name} $start : trou entre ${a.end} et ${b.start}" }
                segments.forEach { seg ->
                    if (!seg.end.isAfter(seg.start)) failures += "${place.name} $start : créneau vide ${seg.start}"
                    val mid = seg.start.plus(Duration.between(seg.start, seg.end).dividedBy(2))
                    val again = SeliDay.snapshot(mid, settings)
                    if (again != null && Surface.of(again).primary != Surface.of(seg.snapshot).primary) {
                        failures += "${place.name} ${seg.start.atZone(place.zoneId)} : le créneau ne reste pas identique (${Surface.of(seg.snapshot).primary} / ${Surface.of(again).primary})"
                    }
                }
            }
        }
        report(failures, "journée")
    }
}
