package tech.bagaly.seli.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.jumuah.JumuahTime
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.SettingsCodec
import tech.bagaly.seli.core.timetable.MosqueTimetable
import java.time.DateTimeException
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * Correspondance [SeliSettings] ↔ DataStore. Les noms de clés sont définitifs une fois l'appli publiée
 * (changer une clé = perdre le réglage des utilisateurs). Une valeur illisible reprend sa valeur par défaut.
 *
 * Schéma versionné ([SCHEMA]) : chaque écriture enregistre le numéro du schéma. Règle pour les versions
 * suivantes (docs/decisions.md, 01/12/2026) : ne jamais renommer ni réutiliser une clé ; si une clé doit changer
 * de forme, augmenter [SCHEMA] et ajouter l'étape de conversion dans [read] (lue depuis [schemaOf]), avec un test
 * dans SettingsUpgradeTest qui part des réglages bruts de l'ancienne version.
 */
object SettingsMapping {
    /** Schéma de la V1 (1.0.0). Les installations d'essai antérieures n'ont pas de numéro : même schéma. */
    const val SCHEMA = 1
    private val SCHEMA_VERSION = intPreferencesKey("schema_version")
    private val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    private val LOCATION_MODE = stringPreferencesKey("location_mode")
    private val PLACE_LAT = doublePreferencesKey("place_lat")
    private val PLACE_LON = doublePreferencesKey("place_lon")
    private val PLACE_ZONE = stringPreferencesKey("place_zone")
    private val PLACE_NAME = stringPreferencesKey("place_name")
    private val PLACE_COUNTRY = stringPreferencesKey("place_country")
    private val LOCATION_CHECKED_AT = longPreferencesKey("location_checked_at")
    private val ZONE_ACKNOWLEDGED = stringPreferencesKey("zone_acknowledged")
    private val METHOD_CONFIRMED = booleanPreferencesKey("method_confirmed")
    private val METHOD = stringPreferencesKey("method")
    private val ASR = stringPreferencesKey("asr")
    private val HIGH_LATITUDE = stringPreferencesKey("high_latitude")
    private val CUSTOM_FAJR = doublePreferencesKey("custom_fajr_angle")
    private val CUSTOM_ISHA = doublePreferencesKey("custom_isha_angle")
    private val HIJRI_OFFSET = intPreferencesKey("hijri_offset")
    private val ARAFAT_MECCA = booleanPreferencesKey("arafat_follows_mecca")
    private val RAMADAN_MODE = stringPreferencesKey("ramadan_mode")
    private val IMSAK_MINUTES = intPreferencesKey("imsak_minutes")
    private val SPECIAL_DAYS = stringPreferencesKey("special_days")
    private val MONDAY_THURSDAY_FAST = booleanPreferencesKey("monday_thursday_fast")
    private val REMINDERS = booleanPreferencesKey("reminders_enabled")
    private val REMINDER_KINDS = stringSetPreferencesKey("reminder_kinds")
    private val IMSAK_REMINDER = booleanPreferencesKey("imsak_reminder")
    private val STRONG_VIBRATION = booleanPreferencesKey("strong_vibration")
    private val EVE_QUESTION = booleanPreferencesKey("eve_question")
    private val EVE_ANSWERED = stringPreferencesKey("eve_answered_key")
    private val EVE_SNOOZE = longPreferencesKey("eve_snooze_until")
    private val OBSERVED_STARTS = stringSetPreferencesKey("observed_month_starts")
    // Joumou'a (11/12) : écrites seulement si elles servent.
    private val JUMUAH_TIME = stringPreferencesKey("jumuah_time")
    private val JUMUAH_LAT = doublePreferencesKey("jumuah_lat")
    private val JUMUAH_LON = doublePreferencesKey("jumuah_lon")
    private val JUMUAH_ADVANCE = intPreferencesKey("jumuah_advance")
    // Intervalles fixes du Fajr et de l'Icha (« Caler sur ma mosquée », 12/12) : écrits seulement s'ils servent.
    private val FAJR_BEFORE_SUNRISE = intPreferencesKey("fajr_before_sunrise")
    private val ISHA_AFTER_MAGHRIB = intPreferencesKey("isha_after_maghrib")
    // Calendrier de la mosquée (appli compagnon, 12/12) : écrit seulement s'il existe.
    private val TIMETABLE = stringPreferencesKey("mosque_timetable")
    // Calage sur une date (16/12) : journée à compléter et rappel, écrits seulement s'ils existent.
    private val MOSQUE_KEPT = stringPreferencesKey("mosque_kept")
    private val MOSQUE_REMIND_ON = stringPreferencesKey("mosque_remind_on")
    // Rappel avant la prière, adhan court et iqama (17/12) : écrits seulement s'ils servent.
    private val REMINDER_ADVANCE = intPreferencesKey("reminder_advance")
    private val ADHAN_SOUND = booleanPreferencesKey("adhan_sound")
    private fun iqamaKey(kind: PrayerKind) = intPreferencesKey("iqama_${kind.name.lowercase(Locale.ROOT)}")
    private fun adjustmentKey(kind: PrayerKind) = intPreferencesKey("adjust_${kind.name.lowercase(Locale.ROOT)}")

    /** Schéma des réglages enregistrés : 0 = installation d'essai d'avant la 1.0.0 (mêmes clés que le schéma 1). */
    fun schemaOf(p: Preferences): Int = p[SCHEMA_VERSION] ?: 0

    fun read(p: Preferences): SeliSettings {
        val d = SeliSettings()
        val mode = enumOr(p[LOCATION_MODE], d.locationMode)
        val place = run {
            val lat = p[PLACE_LAT] ?: return@run null
            val lon = p[PLACE_LON] ?: return@run null
            val zone = p[PLACE_ZONE]?.let {
                try {
                    ZoneId.of(it)
                } catch (_: DateTimeException) {
                    null
                }
            }
            // Fuseau illisible (inconnu de la montre après une mise à jour du système) : en position automatique,
            // le fuseau de la montre est le bon ; pour une ville choisie, aucun fuseau sûr → lieu à choisir de
            // nouveau (écran « Régler ») plutôt que des horaires décalés sans le dire.
            val placeZone = zone ?: if (mode == LocationMode.AUTOMATIC) ZoneId.systemDefault() else return@run null
            // Coordonnées hors limites (Place les refuse) : lieu à choisir de nouveau.
            runCatching { Place(lat, lon, placeZone, p[PLACE_NAME], p[PLACE_COUNTRY]) }.getOrNull()
        }
        return SeliSettings(
            onboardingDone = p[ONBOARDING_DONE] ?: d.onboardingDone,
            locationMode = mode,
            place = place,
            locationCheckedAt = p[LOCATION_CHECKED_AT] ?: d.locationCheckedAt,
            zoneAcknowledged = p[ZONE_ACKNOWLEDGED],
            methodConfirmed = p[METHOD_CONFIRMED] ?: d.methodConfirmed,
            calc = CalcSettings(
                method = Method.fromId(p[METHOD]) ?: d.calc.method,
                asr = enumOr(p[ASR], d.calc.asr),
                highLatitude = enumOr(p[HIGH_LATITUDE], d.calc.highLatitude),
                adjustments = PrayerKind.entries.mapNotNull { k -> p[adjustmentKey(k)]?.let { k to it } }.toMap(),
                customFajrAngle = p[CUSTOM_FAJR] ?: d.calc.customFajrAngle,
                customIshaAngle = p[CUSTOM_ISHA] ?: d.calc.customIshaAngle,
                fajrBeforeSunrise = p[FAJR_BEFORE_SUNRISE],
                ishaAfterMaghrib = p[ISHA_AFTER_MAGHRIB],
            ),
            hijriOffset = p[HIJRI_OFFSET] ?: d.hijriOffset,
            arafatFollowsMecca = p[ARAFAT_MECCA] ?: d.arafatFollowsMecca,
            ramadanMode = enumOr(p[RAMADAN_MODE], d.ramadanMode),
            imsakMinutes = p[IMSAK_MINUTES] ?: d.imsakMinutes,
            specialDays = enumOr(p[SPECIAL_DAYS], d.specialDays),
            mondayThursdayFast = p[MONDAY_THURSDAY_FAST] ?: d.mondayThursdayFast,
            remindersEnabled = p[REMINDERS] ?: d.remindersEnabled,
            reminderKinds = p[REMINDER_KINDS]
                ?.mapNotNull { n -> PrayerKind.entries.firstOrNull { it.name == n } }?.toSet()
                ?: d.reminderKinds,
            imsakReminder = p[IMSAK_REMINDER] ?: d.imsakReminder,
            strongVibration = p[STRONG_VIBRATION] ?: d.strongVibration,
            reminderAdvance = p[REMINDER_ADVANCE] ?: d.reminderAdvance,
            adhanSound = p[ADHAN_SOUND] ?: d.adhanSound,
            iqama = Iqama.KINDS.mapNotNull { k -> p[iqamaKey(k)]?.let { k to it } }.toMap(),
            eveQuestion = p[EVE_QUESTION] ?: d.eveQuestion,
            eveAnsweredKey = p[EVE_ANSWERED],
            eveSnoozeUntil = p[EVE_SNOOZE] ?: d.eveSnoozeUntil,
            // « 1448-9=2027-02-07 » : début du Ramadan 1448 observé le 7 février 2027. Une entrée illisible est
            // ignorée : ce mois-là suit le calendrier calculé (et le décalage), et la question peut revenir.
            observedMonthStarts = p[OBSERVED_STARTS].orEmpty().mapNotNull { entry ->
                val (key, date) = entry.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
                runCatching { key to java.time.LocalDate.parse(date) }.getOrNull()
            }.toMap(),
            // Heure illisible : comme si elle n'était pas réglée (heure du Dhohr).
            jumuah = run {
                val time = p[JUMUAH_TIME]?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return@run null
                JumuahTime(time, p[JUMUAH_LAT] ?: return@run null, p[JUMUAH_LON] ?: return@run null)
            },
            jumuahAdvance = p[JUMUAH_ADVANCE] ?: d.jumuahAdvance,
            // Calendrier illisible : horaires calculés.
            timetable = p[TIMETABLE]?.let { MosqueTimetable.decode(it) },
            mosqueKept = p[MOSQUE_KEPT]?.let(SettingsCodec::decodeKept),
            mosqueRemindOn = p[MOSQUE_REMIND_ON]?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() },
        )
    }

    fun write(p: MutablePreferences, s: SeliSettings) {
        p[SCHEMA_VERSION] = SCHEMA
        p[ONBOARDING_DONE] = s.onboardingDone
        p[LOCATION_MODE] = s.locationMode.name
        val place = s.place
        if (place == null) {
            listOf(PLACE_LAT, PLACE_LON).forEach { p.remove(it) }
            listOf(PLACE_ZONE, PLACE_NAME, PLACE_COUNTRY).forEach { p.remove(it) }
        } else {
            p[PLACE_LAT] = place.latitude
            p[PLACE_LON] = place.longitude
            p[PLACE_ZONE] = place.zoneId.id
            place.name?.let { p[PLACE_NAME] = it } ?: p.remove(PLACE_NAME)
            place.countryCode?.let { p[PLACE_COUNTRY] = it } ?: p.remove(PLACE_COUNTRY)
        }
        p[LOCATION_CHECKED_AT] = s.locationCheckedAt
        s.zoneAcknowledged?.let { p[ZONE_ACKNOWLEDGED] = it } ?: p.remove(ZONE_ACKNOWLEDGED)
        p[METHOD_CONFIRMED] = s.methodConfirmed
        p[METHOD] = s.calc.method.id
        p[ASR] = s.calc.asr.name
        p[HIGH_LATITUDE] = s.calc.highLatitude.name
        for (k in PrayerKind.entries) {
            val v = s.calc.adjustments[k]
            if (v == null || v == 0) p.remove(adjustmentKey(k)) else p[adjustmentKey(k)] = v
        }
        p[CUSTOM_FAJR] = s.calc.customFajrAngle
        p[CUSTOM_ISHA] = s.calc.customIshaAngle
        s.calc.fajrBeforeSunrise?.let { p[FAJR_BEFORE_SUNRISE] = it } ?: p.remove(FAJR_BEFORE_SUNRISE)
        s.calc.ishaAfterMaghrib?.let { p[ISHA_AFTER_MAGHRIB] = it } ?: p.remove(ISHA_AFTER_MAGHRIB)
        p[HIJRI_OFFSET] = s.hijriOffset
        p[ARAFAT_MECCA] = s.arafatFollowsMecca
        p[RAMADAN_MODE] = s.ramadanMode.name
        p[IMSAK_MINUTES] = s.imsakMinutes
        p[SPECIAL_DAYS] = s.specialDays.name
        p[MONDAY_THURSDAY_FAST] = s.mondayThursdayFast
        p[REMINDERS] = s.remindersEnabled
        p[REMINDER_KINDS] = s.reminderKinds.map { it.name }.toSet()
        p[IMSAK_REMINDER] = s.imsakReminder
        p[STRONG_VIBRATION] = s.strongVibration
        if (s.reminderAdvance == 0) p.remove(REMINDER_ADVANCE) else p[REMINDER_ADVANCE] = s.reminderAdvance
        if (s.adhanSound) p[ADHAN_SOUND] = true else p.remove(ADHAN_SOUND)
        for (k in Iqama.KINDS) {
            val v = s.iqama[k] ?: 0
            if (v == 0) p.remove(iqamaKey(k)) else p[iqamaKey(k)] = v
        }
        p[EVE_QUESTION] = s.eveQuestion
        s.eveAnsweredKey?.let { p[EVE_ANSWERED] = it } ?: p.remove(EVE_ANSWERED)
        p[EVE_SNOOZE] = s.eveSnoozeUntil
        p[OBSERVED_STARTS] = s.observedMonthStarts.map { (k, d) -> "$k=$d" }.toSet()
        val jumuah = s.jumuah
        if (jumuah == null) {
            p.remove(JUMUAH_TIME)
            listOf(JUMUAH_LAT, JUMUAH_LON).forEach { p.remove(it) }
        } else {
            p[JUMUAH_TIME] = jumuah.time.toString()
            p[JUMUAH_LAT] = jumuah.latitude
            p[JUMUAH_LON] = jumuah.longitude
        }
        if (s.jumuahAdvance == 0) p.remove(JUMUAH_ADVANCE) else p[JUMUAH_ADVANCE] = s.jumuahAdvance
        s.timetable?.let { p[TIMETABLE] = it.encode() } ?: p.remove(TIMETABLE)
        s.mosqueKept?.let { p[MOSQUE_KEPT] = SettingsCodec.encodeKept(it) } ?: p.remove(MOSQUE_KEPT)
        s.mosqueRemindOn?.let { p[MOSQUE_REMIND_ON] = it.toString() } ?: p.remove(MOSQUE_REMIND_ON)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
