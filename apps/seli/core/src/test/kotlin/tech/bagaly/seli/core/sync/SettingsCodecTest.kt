package tech.bagaly.seli.core.sync

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.jumuah.JumuahTime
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
        jumuah = JumuahTime(LocalTime.of(13, 30), niort), jumuahAdvance = 30,
    )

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
        // Lieu illisible : on garde l'ancien.
        assertEquals(niort, SettingsCodec.applyPatch(full, """{"place": {"lat": 1000}}""").place)
    }
}
