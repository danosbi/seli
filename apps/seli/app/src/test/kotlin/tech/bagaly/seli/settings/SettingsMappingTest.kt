package tech.bagaly.seli.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import java.time.ZoneId
import kotlin.test.assertEquals

class SettingsMappingTest {

    @Test
    fun `reglages vides - valeurs par defaut`() {
        assertEquals(SeliSettings(), SettingsMapping.read(mutablePreferencesOf()))
    }

    @Test
    fun `aller-retour complet`() {
        val s = SeliSettings(
            onboardingDone = true,
            locationMode = LocationMode.AUTOMATIC,
            place = Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako"), "Bamako", "ML"),
            locationCheckedAt = 1_796_000_000_000L,
            methodConfirmed = true,
            calc = CalcSettings(
                method = Method.EGYPT,
                asr = AsrSchool.HANAFI,
                highLatitude = HighLatitudeMode.SEVENTH_OF_NIGHT,
                adjustments = mapOf(PrayerKind.DHUHR to 5, PrayerKind.ISHA to -3),
                customFajrAngle = 16.5,
                customIshaAngle = 15.0,
            ),
            hijriOffset = -1,
            arafatFollowsMecca = true,
            ramadanMode = RamadanMode.OFF,
            imsakMinutes = 5,
            specialDays = SpecialDaysSetting.ALL,
            mondayThursdayFast = true,
            remindersEnabled = false,
            reminderKinds = setOf(PrayerKind.FAJR, PrayerKind.MAGHRIB),
            imsakReminder = false,
            strongVibration = true,
            reminderAdvance = 10,
            adhanSound = true,
            iqama = mapOf(PrayerKind.FAJR to 20, PrayerKind.MAGHRIB to 5),
            eveQuestion = false,
            eveAnsweredKey = "1448-9",
            eveSnoozeUntil = 1_796_100_000_000L,
            observedMonthStarts = mapOf("1448-9" to java.time.LocalDate.of(2027, 2, 7), "1448-10" to java.time.LocalDate.of(2027, 3, 9)),
        )
        val prefs = mutablePreferencesOf()
        SettingsMapping.write(prefs, s)
        assertEquals(s, SettingsMapping.read(prefs))
    }

    @Test
    fun `valeurs illisibles - valeur par defaut, sans plantage`() {
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("method") to "inconnue",
            stringPreferencesKey("asr") to "???",
            stringPreferencesKey("place_zone") to "Nowhere/Nothing",
        )
        val s = SettingsMapping.read(prefs)
        assertEquals(Method.MWL, s.calc.method)
        assertEquals(AsrSchool.STANDARD, s.calc.asr)
    }

    @Test
    fun `effacer le lieu`() {
        val prefs = mutablePreferencesOf()
        SettingsMapping.write(prefs, SeliSettings(place = Place(48.85, 2.35, ZoneId.of("Europe/Paris"), "Paris", "FR")))
        SettingsMapping.write(prefs, SeliSettings(place = null))
        assertEquals(null, SettingsMapping.read(prefs).place)
    }

    /** BC32 : le fuseau enregistré fait foi, aussi en position automatique (il suit la montre après relecture). */
    @Test
    fun `fuseau enregistre relu tel quel, en position automatique aussi`() {
        val bamako = Place(12.6392, -8.0029, ZoneId.of("Africa/Bamako"), "Bamako", "ML")
        for (mode in LocationMode.entries) {
            val prefs = mutablePreferencesOf()
            SettingsMapping.write(prefs, SeliSettings(locationMode = mode, place = bamako))
            assertEquals(ZoneId.of("Africa/Bamako"), SettingsMapping.read(prefs).place!!.zoneId)
        }
    }

    @Test
    fun `Joumou'a - heure, lieu et rappel gardes, puis retires`() {
        val prefs = mutablePreferencesOf()
        val s = SeliSettings(
            jumuah = tech.bagaly.seli.core.jumuah.JumuahTime(java.time.LocalTime.of(13, 0), 46.3221, -0.4758),
            jumuahAdvance = 30,
        )
        SettingsMapping.write(prefs, s)
        assertEquals(s, SettingsMapping.read(prefs))
        SettingsMapping.write(prefs, SeliSettings())
        assertEquals(SeliSettings(), SettingsMapping.read(prefs))
        assertEquals(emptyList(), prefs.asMap().keys.map { it.name }.filter { "jumuah" in it })
    }

    @Test
    fun `rappel avant, adhan et iqama - gardes, puis retires`() {
        val prefs = mutablePreferencesOf()
        SettingsMapping.write(prefs, SeliSettings(reminderAdvance = 10, adhanSound = true, iqama = mapOf(PrayerKind.ASR to 10)))
        SettingsMapping.write(prefs, SeliSettings())
        assertEquals(SeliSettings(), SettingsMapping.read(prefs))
        assertEquals(emptyList(), prefs.asMap().keys.map { it.name }.filter { "iqama" in it || "advance" in it || "adhan" in it })
    }

    @Test
    fun `calage sur une date - journee et rappel gardes, puis retires`() {
        val prefs = mutablePreferencesOf()
        val times = tech.bagaly.seli.core.PrayerKind.entries.associateWith { java.time.LocalTime.of(7, 0).plusHours(2L * it.ordinal) }
        val s = SeliSettings(
            mosqueKept = tech.bagaly.seli.core.mosque.MosqueEntry(tech.bagaly.seli.core.mosque.MosqueDay(java.time.LocalDate.of(2026, 12, 16), times), 46.3221, -0.4758),
            mosqueRemindOn = java.time.LocalDate.of(2027, 6, 21),
        )
        SettingsMapping.write(prefs, s)
        assertEquals(s, SettingsMapping.read(prefs))
        prefs[stringPreferencesKey("mosque_remind_on")] = "le 21 juin"
        assertEquals(null, SettingsMapping.read(prefs).mosqueRemindOn)
        SettingsMapping.write(prefs, SeliSettings())
        assertEquals(emptyList(), prefs.asMap().keys.map { it.name }.filter { "mosque" in it })
    }

    @Test
    fun `Joumou'a illisible - heure du Dhohr`() {
        val prefs = mutablePreferencesOf()
        SettingsMapping.write(prefs, SeliSettings(jumuah = tech.bagaly.seli.core.jumuah.JumuahTime(java.time.LocalTime.of(13, 0), 46.3, -0.4)))
        prefs[stringPreferencesKey("jumuah_time")] = "treize heures"
        assertEquals(null, SettingsMapping.read(prefs).jumuah)
    }

    @Test
    fun `intervalles du Fajr et de l'Icha - gardes, puis retires`() {
        val prefs = mutablePreferencesOf()
        val s = SeliSettings(calc = CalcSettings(fajrBeforeSunrise = 92, ishaAfterMaghrib = 90))
        SettingsMapping.write(prefs, s)
        assertEquals(s, SettingsMapping.read(prefs))
        SettingsMapping.write(prefs, SeliSettings())
        assertEquals(SeliSettings(), SettingsMapping.read(prefs))
        assertEquals(emptyList(), prefs.asMap().keys.map { it.name }.filter { "sunrise" in it || "after_maghrib" in it })
    }

    @Test
    fun `calendrier de la mosquee - garde, puis retire, illisible ignore`() {
        val prefs = mutablePreferencesOf()
        val table = tech.bagaly.seli.core.timetable.MosqueTimetable(
            "Mosquée", 46.3, -0.46,
            mapOf(java.time.LocalDate.of(2027, 1, 1) to mapOf(PrayerKind.FAJR to java.time.LocalTime.of(6, 58), PrayerKind.ISHA to java.time.LocalTime.of(18, 54))),
        )
        val s = SeliSettings(timetable = table)
        SettingsMapping.write(prefs, s)
        assertEquals(s, SettingsMapping.read(prefs))
        prefs[stringPreferencesKey("mosque_timetable")] = "abîmé"
        assertEquals(null, SettingsMapping.read(prefs).timetable)
        SettingsMapping.write(prefs, SeliSettings())
        assertEquals(emptyList(), prefs.asMap().keys.map { it.name }.filter { "timetable" in it })
    }
}
