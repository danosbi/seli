package tech.bagaly.seli.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Mise à jour de l'appli : les réglages d'un utilisateur de la V1 doivent tous être retrouvés par la version
 * suivante. Les réglages sont écrits **en clair, avec les noms de clés de la V1** (et non par [SettingsMapping]),
 * dans un vrai fichier DataStore ; puis une nouvelle instance (= l'appli après mise à jour) relit le fichier.
 * Renommer une clé fait échouer ce test : c'est voulu (règle dans [SettingsMapping]).
 */
class SettingsUpgradeTest {

    /** Réglages bruts d'un utilisateur de la V1 (schéma 1) : ville choisie, méthode, ajustements, réponses de la veille. */
    private fun v1(p: androidx.datastore.preferences.core.MutablePreferences) {
        p[intPreferencesKey("schema_version")] = 1
        p[booleanPreferencesKey("onboarding_done")] = true
        p[stringPreferencesKey("location_mode")] = "CITY"
        p[doublePreferencesKey("place_lat")] = 46.32313
        p[doublePreferencesKey("place_lon")] = -0.45877
        p[stringPreferencesKey("place_zone")] = "Europe/Paris"
        p[stringPreferencesKey("place_name")] = "Niort"
        p[stringPreferencesKey("place_country")] = "FR"
        p[longPreferencesKey("location_checked_at")] = 1_796_000_000_000L
        p[booleanPreferencesKey("method_confirmed")] = true
        p[stringPreferencesKey("method")] = "fr15"
        p[stringPreferencesKey("asr")] = "HANAFI"
        p[stringPreferencesKey("high_latitude")] = "SEVENTH_OF_NIGHT"
        p[intPreferencesKey("adjust_fajr")] = -2
        p[intPreferencesKey("adjust_dhuhr")] = 5
        p[intPreferencesKey("adjust_isha")] = 3
        p[doublePreferencesKey("custom_fajr_angle")] = 16.0
        p[doublePreferencesKey("custom_isha_angle")] = 14.5
        p[intPreferencesKey("hijri_offset")] = -1
        p[booleanPreferencesKey("arafat_follows_mecca")] = true
        p[stringPreferencesKey("ramadan_mode")] = "AUTO"
        p[intPreferencesKey("imsak_minutes")] = 15
        p[stringPreferencesKey("special_days")] = "ALL"
        p[booleanPreferencesKey("monday_thursday_fast")] = true
        p[booleanPreferencesKey("reminders_enabled")] = true
        p[stringSetPreferencesKey("reminder_kinds")] = setOf("FAJR", "MAGHRIB", "ISHA")
        p[booleanPreferencesKey("imsak_reminder")] = false
        p[booleanPreferencesKey("strong_vibration")] = false // ajoutée le 09/12, avant la publication de la V1
        p[booleanPreferencesKey("eve_question")] = true
        p[stringPreferencesKey("eve_answered_key")] = "1448-10"
        p[longPreferencesKey("eve_snooze_until")] = 0L
        p[stringSetPreferencesKey("observed_month_starts")] = setOf("1448-9=2027-02-07", "1448-10=2027-03-09")
    }

    private val expected = SeliSettings(
        onboardingDone = true,
        locationMode = LocationMode.CITY,
        place = tech.bagaly.seli.core.geo.Place(46.32313, -0.45877, ZoneId.of("Europe/Paris"), "Niort", "FR"),
        locationCheckedAt = 1_796_000_000_000L,
        methodConfirmed = true,
        calc = tech.bagaly.seli.core.calc.CalcSettings(
            method = Method.FR15,
            asr = AsrSchool.HANAFI,
            highLatitude = HighLatitudeMode.SEVENTH_OF_NIGHT,
            adjustments = mapOf(PrayerKind.FAJR to -2, PrayerKind.DHUHR to 5, PrayerKind.ISHA to 3),
            customFajrAngle = 16.0,
            customIshaAngle = 14.5,
        ),
        hijriOffset = -1,
        arafatFollowsMecca = true,
        ramadanMode = RamadanMode.AUTO,
        imsakMinutes = 15,
        specialDays = SpecialDaysSetting.ALL,
        mondayThursdayFast = true,
        remindersEnabled = true,
        reminderKinds = setOf(PrayerKind.FAJR, PrayerKind.MAGHRIB, PrayerKind.ISHA),
        imsakReminder = false,
        eveQuestion = true,
        eveAnsweredKey = "1448-10",
        eveSnoozeUntil = 0L,
        observedMonthStarts = mapOf("1448-9" to LocalDate.of(2027, 2, 7), "1448-10" to LocalDate.of(2027, 3, 9)),
    )

    /** Ouvre le fichier comme le fait l'appli, lit ou écrit, puis ferme (une seule instance à la fois par fichier). */
    private fun <T> withStore(file: File, block: suspend (androidx.datastore.core.DataStore<Preferences>) -> T): T {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { file }
            return runBlocking { block(store) }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `installer la V1, regler, mettre a jour - tout est conserve`(@TempDir dir: File) {
        val file = File(dir, "seli_settings.preferences_pb")
        // V1 : l'utilisateur a tout réglé.
        withStore(file) { store -> store.edit { v1(it) } }
        // Mise à jour : nouvelle instance de l'appli, même fichier.
        val read = withStore(file) { store -> SettingsRepository(store).settings.first() }
        assertEquals(expected, read)
        // Puis un réglage changé après la mise à jour : les autres restent, le schéma est (ré)écrit.
        val after = withStore(file) { store ->
            val repo = SettingsRepository(store)
            repo.update { it.copy(imsakMinutes = 10) }
            Triple(repo.settings.first(), SettingsMapping.schemaOf(store.data.first()), store.data.first().asMap().size)
        }
        assertEquals(expected.copy(imsakMinutes = 10), after.first)
        assertEquals(SettingsMapping.SCHEMA, after.second)
    }

    @Test
    fun `installation d'essai sans numero de schema - lue comme le schema 1`() {
        val prefs = mutablePreferencesOf()
        v1(prefs)
        prefs.remove(intPreferencesKey("schema_version"))
        assertEquals(0, SettingsMapping.schemaOf(prefs))
        assertEquals(expected, SettingsMapping.read(prefs))
    }

    @Test
    fun `les cles ecrites sont exactement celles de la V1`() {
        val prefs = mutablePreferencesOf()
        SettingsMapping.write(prefs, expected)
        val v1 = mutablePreferencesOf().also { v1(it) }
        assertEquals(v1.asMap().keys.map { it.name }.sorted(), prefs.asMap().keys.map { it.name }.sorted())
    }

    @Test
    fun `fuseau illisible - ville choisie a reregler, position automatique au fuseau de la montre`() {
        val prefs = mutablePreferencesOf().also { v1(it) }
        prefs[stringPreferencesKey("place_zone")] = "Nowhere/Nothing"
        assertNull(SettingsMapping.read(prefs).place, "ville choisie sans fuseau sûr : écran « Régler », pas d'horaire décalé")
        prefs[stringPreferencesKey("location_mode")] = "AUTOMATIC"
        assertEquals(ZoneId.systemDefault(), SettingsMapping.read(prefs).place?.zoneId)
    }
}
