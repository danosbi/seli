package tech.bagaly.seli.core.sync

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.jumuah.JumuahTime
import tech.bagaly.seli.core.mosque.MosqueDay
import tech.bagaly.seli.core.mosque.MosqueEntry
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Échange des réglages montre ↔ téléphone (12/12) : aller-retour, envoi de ce qui change seulement, tolérance. */
class SettingsCodecTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")

    /** Tous les champs échangés, différents de leur valeur par défaut. */
    private val full = SeliSettings(
        onboardingDone = true,
        locationMode = LocationMode.AUTOMATIC,
        place = niort,
        methodConfirmed = true,
        calc = CalcSettings(
            method = Method.CUSTOM, asr = AsrSchool.HANAFI, highLatitude = HighLatitudeMode.MIDDLE_OF_NIGHT,
            adjustments = mapOf(PrayerKind.FAJR to -4, PrayerKind.MAGHRIB to 3), customFajrAngle = 12.5, customIshaAngle = 13.0,
            fajrBeforeSunrise = 92, ishaAfterMaghrib = 90,
        ),
        hijriOffset = -1, arafatFollowsMecca = true, ramadanMode = RamadanMode.OFF, imsakMinutes = 15,
        specialDays = SpecialDaysSetting.ALL, mondayThursdayFast = true, remindersEnabled = false,
        reminderKinds = setOf(PrayerKind.FAJR, PrayerKind.ISHA), imsakReminder = false, strongVibration = true, eveQuestion = false,
        reminderAdvance = 15, adhanSound = true, iqama = mapOf(PrayerKind.FAJR to 20, PrayerKind.ISHA to 10),
        jumuah = JumuahTime(LocalTime.of(13, 30), niort), jumuahAdvance = 30,
        mosqueKept = MosqueEntry(
            MosqueDay(LocalDate.of(2026, 12, 16), PrayerKind.entries.associateWith { LocalTime.of(7, 0).plusHours(2L * it.ordinal) }), niort,
        ),
        mosqueRemindOn = LocalDate.of(2027, 6, 21),
    )

    @Test
    fun `journee gardee illisible - ignoree sans plantage, signalee a l'envoi`() {
        val ok = SettingsCodec.encodeKept(full.mosqueKept!!)
        assertEquals(full.mosqueKept, SettingsCodec.decodeKept(ok))
        listOf("", "demain|1|2|FAJR=07:00", ok.replace("FAJR=07:00;", ""), ok.replace("46.3237", "NaN"), ok.replace("46.3237", "460"), "$ok|reste").forEach {
            assertNull(SettingsCodec.decodeKept(it), it)
        }
        assertEquals(setOf("mosque_kept", "mosque_remind_on"), SettingsCodec.rejectedKeys("""{"mosque_kept":"?","mosque_remind_on":"21 juin"}"""))
        assertEquals(emptySet(), SettingsCodec.rejectedKeys("""{"mosque_kept":null,"mosque_remind_on":null}"""))
    }

    @Test
    fun `rappel avant, iqama - valeurs inconnues refusees en entier`() {
        assertEquals(setOf("reminder_advance", "iqama"), SettingsCodec.rejectedKeys("""{"reminder_advance":7,"iqama":{"SUNRISE":10}}"""))
        assertEquals(full, SettingsCodec.applyPatch(full, """{"reminder_advance":7,"iqama":{"FAJR":5,"ISHA":"dix"}}"""))
        assertEquals(emptyMap(), SettingsCodec.applyPatch(full, """{"iqama":{}}""").iqama)
    }

    @Test
    fun `aller-retour de tous les champs echanges`() {
        assertEquals(full, SettingsCodec.decode(SettingsCodec.encode(full)))
        assertEquals(SeliSettings(), SettingsCodec.decode(SettingsCodec.encode(SeliSettings())))
    }

    @Test
    fun `ce qui reste propre a la montre n'est pas ecrase`() {
        val watch = full.copy(eveAnsweredKey = "1448-9", observedMonthStarts = mapOf("1448-9" to LocalDate.of(2027, 2, 8)), locationCheckedAt = 42L)
        val patch = SettingsCodec.patch(full, full.copy(calc = full.calc.copy(method = Method.MF12)))
        val after = SettingsCodec.applyPatch(watch, patch)
        assertEquals(Method.MF12, after.calc.method)
        assertEquals("1448-9", after.eveAnsweredKey)
        assertEquals(42L, after.locationCheckedAt)
        assertEquals(watch.observedMonthStarts, after.observedMonthStarts)
    }

    @Test
    fun `seuls les champs changes partent, et les retraits aussi`() {
        val patch = SettingsCodec.patch(full, full.copy(jumuah = null, calc = full.calc.copy(fajrBeforeSunrise = null)))
        assertEquals(setOf("jumuah", "fajr_before_sunrise"), kotlinx.serialization.json.Json.parseToJsonElement(patch).let { (it as kotlinx.serialization.json.JsonObject).keys })
        val after = SettingsCodec.applyPatch(full, patch)
        assertNull(after.jumuah)
        assertNull(after.calc.fajrBeforeSunrise)
        assertEquals(90, after.calc.ishaAfterMaghrib)
        assertEquals("{}", SettingsCodec.patch(full, full))
    }

    @Test
    fun `texte illisible, champ inconnu ou valeur hors bornes - sans plantage`() {
        assertNull(SettingsCodec.decode("pas du json"))
        assertEquals(full, SettingsCodec.applyPatch(full, "pas du json"))
        assertEquals(full, SettingsCodec.applyPatch(full, """{"champ_futur": 3, "method": "inconnue", "asr": 7}"""))
        val clamped = SettingsCodec.applyPatch(full, """{"fajr_before_sunrise": 999, "custom_fajr_angle": 40.0, "adjustments": {"DHUHR": 90, "XX": 2}}""")
        assertEquals(CalcSettings.INTERVAL_RANGE.last, clamped.calc.fajrBeforeSunrise)
        assertEquals(22.0, clamped.calc.customFajrAngle)
        assertEquals(mapOf(PrayerKind.DHUHR to CalcSettings.MAX_ADJUSTMENT), clamped.calc.adjustments)
        // Une valeur illisible ne remet pas l'ajustement à 0 : toute la table est ignorée (revue du 12/12).
        for (bad in listOf("1e12", "\"x\"", "null", "[1]"))
            assertEquals(full.calc.adjustments, SettingsCodec.applyPatch(full, """{"adjustments": {"FAJR": $bad, "DHUHR": 2}}""").calc.adjustments, bad)
        // Lieu illisible : on garde l'ancien.
        assertEquals(niort, SettingsCodec.applyPatch(full, """{"place": {"lat": 1000}}""").place)
    }

    @Test
    fun `valeurs hostiles - NaN, coordonnees hors bornes, intervalle illisible, nom trop long`() {
        val base = SeliSettings(place = niort, calc = CalcSettings(fajrBeforeSunrise = 90, ishaAfterMaghrib = 80))
        val s = SettingsCodec.applyPatch(
            base,
            """{"custom_fajr_angle":"NaN","fajr_before_sunrise":"abc","isha_after_maghrib":null,""" +
                """"jumuah":{"time":"13:30","lat":"NaN","lon":0},"hijri_offset":40,"jumuah_advance":7,""" +
                """"place":{"lat":46.3,"lon":-0.45,"zone":"Europe/Paris","name":"${"x".repeat(500)}"}}""",
        )
        assertEquals(base.calc.customFajrAngle, s.calc.customFajrAngle, "NaN écarté")
        assertEquals(90, s.calc.fajrBeforeSunrise, "valeur illisible : rien ne change")
        assertEquals(null, s.calc.ishaAfterMaghrib, "null efface")
        assertEquals(null, s.jumuah, "Joumou'a sans coordonnées valables")
        assertEquals(2, s.hijriOffset)
        assertEquals(base.jumuahAdvance, s.jumuahAdvance)
        assertEquals(100, s.place!!.name!!.length)
        // Coordonnées hors bornes : le lieu reste celui d'avant.
        assertEquals(niort, SettingsCodec.applyPatch(base, """{"place":{"lat":95,"lon":0,"zone":"UTC"}}""").place)
    }
}
