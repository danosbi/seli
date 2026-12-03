package tech.bagaly.seli.tile

import android.content.Context
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.materialScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import java.time.LocalDate
import java.time.ZoneId

/**
 * Décision du 01/12 (Q3) : après l'Icha, la tuile montre les horaires du lendemain, avec le titre « Demain » à la
 * place de la ville.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class TileAfterIshaTest {

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)
    private val device = DeviceParametersBuilders.DeviceParameters.Builder()
        .setScreenWidthDp(227).setScreenHeightDp(227).setScreenDensity(2f)
        .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
        .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
        .build()

    private fun tileText(at: java.time.Instant, fontScale: Float = 1f, travelPending: Boolean = false, screenDp: Int = 227): String {
        val context: Context = RuntimeEnvironment.getApplication()
        val tile = Robolectric.buildService(SeliTileService::class.java).create().get()
        val snapshot = SeliDay.snapshot(at, settings)!!
        val params = DeviceParametersBuilders.DeviceParameters.Builder()
            .setScreenWidthDp(screenDp).setScreenHeightDp(screenDp).setScreenDensity(2f).setFontScale(fontScale)
            .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
            .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
            .build()
        val root = materialScope(context, if (fontScale == 1f && screenDp == 227) device else params, false, ColorScheme()) { with(tile) { day(snapshot, Labels(context), travelPending) } }
        val bytes = androidx.wear.protolayout.LayoutElementBuilders.Layout.Builder().setRoot(root).build().toByteArray()
        return String(bytes, Charsets.UTF_8)
    }

    private fun hhmm(t: java.time.Instant) = t.atZone(paris.zoneId).toLocalTime().toString()

    @Test
    fun `apres l'Icha - titre Demain et horaires du lendemain`() {
        val today = SeliDay.snapshot(LocalDate.of(2026, 12, 1).atTime(12, 0).atZone(paris.zoneId).toInstant(), settings)!!
        val isha = today.today[PrayerKind.ISHA].instant
        val fajrToday = hhmm(today.today[PrayerKind.FAJR].instant)
        val fajrTomorrow = hhmm(today.tomorrow[PrayerKind.FAJR].instant)
        val dhuhrToday = hhmm(today.today[PrayerKind.DHUHR].instant)
        val dhuhrTomorrow = hhmm(today.tomorrow[PrayerKind.DHUHR].instant)

        val evening = tileText(isha.minusSeconds(60))
        assertTrue("avant l'Icha : la ville", evening.contains("Paris"))
        assertFalse("avant l'Icha : pas de « Demain »", evening.contains("Demain"))

        val night = tileText(isha.plusSeconds(60))
        assertTrue("après l'Icha : titre « Demain »", night.contains("Demain"))
        assertFalse("après l'Icha : plus la ville en titre", night.contains("Paris"))
        if (fajrToday != fajrTomorrow) assertFalse(night.contains(fajrToday))
        assertTrue("Fajr de demain : $fajrTomorrow", night.contains(fajrTomorrow))
        if (dhuhrToday != dhuhrTomorrow) assertTrue(night.contains(dhuhrTomorrow))
    }

    /**
     * Texte agrandi (1,3, essai du 01/12 : la 3e rangée était coupée) : quatre lignes à partir du prochain moment,
     * sans l'en-tête ; en taille normale, les six horaires.
     */
    @Test
    fun `texte agrandi - quatre lignes a partir du prochain moment`() {
        val noon = LocalDate.of(2026, 12, 1).atTime(13, 0).atZone(paris.zoneId).toInstant()
        val day = SeliDay.snapshot(noon, settings)!!
        val times = PrayerKind.entries.map { hhmm(day.today[it].instant) }
        val normal = tileText(noon)
        times.forEach { assertTrue("taille normale : $it", normal.contains(it)) }
        val large = tileText(noon, fontScale = 1.3f)
        // À 13:00 à Paris, le prochain moment est l'Asr : Dhohr (passé), Asr, Maghrib, Icha.
        assertFalse("pas le Fajr", large.contains(times[0]))
        assertFalse("pas le Chourouq", large.contains(times[1]))
        times.drop(2).forEach { assertTrue("texte agrandi : $it", large.contains(it)) }

        val tile = Robolectric.buildService(SeliTileService::class.java).create().get()
        val list = (1..6).toList()
        assertEquals(listOf(1, 2, 3, 4), tile.largeLines(list, ramadan = false) { it >= 1 })
        assertEquals(listOf(2, 3, 4, 5), tile.largeLines(list, ramadan = false) { it >= 2 })
        assertEquals(listOf(3, 4, 5, 6), tile.largeLines(list, ramadan = false) { it >= 6 })
        assertEquals(listOf(3, 4, 5, 6), tile.largeLines(list, ramadan = false) { false })
        // Ramadan : Imsak et Iftar toujours, puis les deux prochaines prières.
        assertEquals(listOf(1, 2, 3, 4), tile.largeLines(list, ramadan = true) { it >= 3 })
        assertEquals(listOf(1, 2, 5, 6), tile.largeLines(list, ramadan = true) { it >= 6 })
    }

    /** Revue du 02/12 : en Ramadan, un seul repère « › » sur la tuile (avant : « › Iftar » et « › Dhohr »). */
    @Test
    fun `Ramadan - un seul repere prochain`() {
        val noon = LocalDate.of(2027, 2, 20).atTime(12, 0).atZone(paris.zoneId).toInstant()
        val text = tileText(noon)
        assertEquals("un seul « › »", 1, text.count { it == '›' })
    }

    /** Décision du 02/12 (Q10) : position pas encore relue après un voyage → « Horaires de Paris (UTC+1) ». */
    @Test
    fun `voyage - titre Horaires de la ville`() {
        val noon = LocalDate.of(2026, 12, 1).atTime(12, 0).atZone(paris.zoneId).toInstant()
        assertTrue(tileText(noon, travelPending = true).contains("Horaires de Paris (UTC+1)"))
        assertFalse(tileText(noon).contains("Horaires de"))
    }

    /** Essai du 03/12 sur un petit écran rond (192 dp) : la 3e rangée était coupée ; quatre lignes comme en texte agrandi. */
    @Test
    fun `petit ecran - quatre lignes`() {
        val noon = LocalDate.of(2026, 12, 1).atTime(13, 0).atZone(paris.zoneId).toInstant()
        val day = SeliDay.snapshot(noon, settings)!!
        val times = PrayerKind.entries.map { hhmm(day.today[it].instant) }
        val small = tileText(noon, screenDp = 192)
        assertFalse("pas le Fajr", small.contains(times[0]))
        times.drop(2).forEach { assertTrue("petit écran : $it", small.contains(it)) }
    }
}
