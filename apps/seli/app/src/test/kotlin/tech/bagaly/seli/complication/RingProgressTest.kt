package tech.bagaly.seli.complication

import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Recette du 03/12 (point 4) : l'anneau du cadran montrait environ 3/4 à 22:00. L'anneau est la part écoulée
 * entre le moment précédent et le prochain (Icha → Fajr le soir hors Ramadan : environ 27 % à 22:00 à Niort).
 * Chaque réglage de l'appli est rejoué un par un ; la valeur envoyée au cadran (valeur de repli, min, max) est
 * comparée à un calcul indépendant fait avec les horaires du jour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class RingProgressTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val base = SeliSettings(onboardingDone = true, place = niort, methodConfirmed = true)

    /** Réglages rejoués un par un (nom lisible → réglages). */
    private val variants: List<Pair<String, SeliSettings>> = buildList {
        add("défaut" to base)
        Method.entries.forEach { add("méthode $it" to base.copy(calc = base.calc.copy(method = it))) }
        AsrSchool.entries.forEach { add("Asr $it" to base.copy(calc = base.calc.copy(asr = it))) }
        HighLatitudeMode.entries.forEach { add("hautes latitudes $it" to base.copy(calc = base.calc.copy(highLatitude = it))) }
        add(
            "ajustements de la mosquée" to base.copy(
                calc = base.calc.copy(
                    adjustments = mapOf(PrayerKind.FAJR to -4, PrayerKind.DHUHR to 5, PrayerKind.MAGHRIB to 3, PrayerKind.ISHA to 5),
                ),
            ),
        )
        add("ajustements extrêmes" to base.copy(calc = base.calc.copy(adjustments = PrayerKind.entries.associateWith { 30 })))
        (-2..2).forEach { add("décalage hégirien $it" to base.copy(hijriOffset = it)) }
        add("Arafat suit La Mecque" to base.copy(arafatFollowsMecca = true))
        RamadanMode.entries.forEach { add("mode Ramadan $it" to base.copy(ramadanMode = it)) }
        listOf(0, 20).forEach { add("imsak $it min" to base.copy(imsakMinutes = it)) }
        SpecialDaysSetting.entries.forEach { add("jours spéciaux $it" to base.copy(specialDays = it)) }
        add("jeûne lundi et jeudi" to base.copy(mondayThursdayFast = true))
        add("rappels coupés" to base.copy(remindersEnabled = false))
        add("question de la veille coupée" to base.copy(eveQuestion = false))
    }

    private fun at(date: String, time: String): Instant = LocalDateTime.parse("${date}T$time").atZone(niort.zoneId).toInstant()

    private fun ring(now: Instant, settings: SeliSettings): RangedValueComplicationData {
        val service = Robolectric.buildService(NextPrayerService::class.java).create().get()
        return service.timeline(ComplicationType.RANGED_VALUE, now, settings).defaultComplicationData as RangedValueComplicationData
    }

    private fun instant(date: LocalDate, kind: PrayerKind, settings: SeliSettings): Instant =
        PrayerCalculator.compute(date, niort, settings.calc)!![kind].instant

    /** Part attendue, calculée sans passer par [tech.bagaly.seli.core.day.Surface] : de [from] à [to]. */
    private fun expected(now: Instant, from: Instant, to: Instant): Float =
        ((now.epochSecond - from.epochSecond).toFloat() / (to.epochSecond - from.epochSecond)).coerceIn(0f, 1f)

    private fun check(label: String, now: Instant, settings: SeliSettings, from: Instant, to: Instant) {
        val data = ring(now, settings)
        val shown = (data.value - data.min) / (data.max - data.min)
        assertTrue("$label : part hors de [0, 1] ($shown)", shown in 0f..1f)
        assertEquals("$label : part de l'anneau", expected(now, from, to), shown, 0.01f)
    }

    @Test
    fun `hors Ramadan a 22 h - de l'Icha au Fajr de demain, pour chaque reglage`() {
        val day = LocalDate.of(2026, 12, 3)
        val now = at("2026-12-03", "22:00")
        for ((label, s) in variants) {
            val isha = instant(day, PrayerKind.ISHA, s)
            val fajr = instant(day.plusDays(1), PrayerKind.FAJR, s)
            check("$label à 22:00", now, s, isha, fajr)
        }
    }

    @Test
    fun `hors Ramadan dans la journee - du moment precedent au suivant, pour chaque reglage`() {
        val day = LocalDate.of(2026, 12, 3)
        val slots = listOf(
            "05:00" to (PrayerKind.ISHA to PrayerKind.FAJR),
            "09:00" to (PrayerKind.SUNRISE to PrayerKind.DHUHR),
            "14:00" to (PrayerKind.DHUHR to PrayerKind.ASR),
            "16:30" to (PrayerKind.ASR to PrayerKind.MAGHRIB),
            "18:00" to (PrayerKind.MAGHRIB to PrayerKind.ISHA),
        )
        for ((label, s) in variants) {
            for ((time, pair) in slots) {
                val (fromKind, toKind) = pair
                val from = instant(if (time == "05:00") day.minusDays(1) else day, fromKind, s)
                check("$label à $time", at("2026-12-03", time), s, from, instant(day, toKind, s))
            }
        }
    }

    @Test
    fun `en Ramadan - de l'iftar a l'imsak le soir, de l'imsak a l'iftar le jour`() {
        val day = LocalDate.of(2027, 2, 20) // 13 Ramadan 1448
        for ((label, s) in variants) {
            val maghrib = instant(day, PrayerKind.MAGHRIB, s)
            val fajrTomorrow = instant(day.plusDays(1), PrayerKind.FAJR, s)
            val fajr = instant(day, PrayerKind.FAJR, s)
            if (s.ramadanMode == RamadanMode.OFF) {
                check("$label à 22:00 (Ramadan coupé)", at("2027-02-20", "22:00"), s, instant(day, PrayerKind.ISHA, s), fajrTomorrow)
                continue
            }
            val imsakTomorrow = fajrTomorrow.minusSeconds(s.safeImsakMinutes * 60L)
            check("$label à 22:00 (Ramadan)", at("2027-02-20", "22:00"), s, maghrib, imsakTomorrow)
            check("$label à 12:00 (Ramadan)", at("2027-02-20", "12:00"), s, fajr.minusSeconds(s.safeImsakMinutes * 60L), maghrib)
        }
    }
}
