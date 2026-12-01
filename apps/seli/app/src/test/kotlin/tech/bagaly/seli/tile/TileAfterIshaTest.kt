package tech.bagaly.seli.tile

import android.content.Context
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.materialScope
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

    private fun tileText(at: java.time.Instant): String {
        val context: Context = RuntimeEnvironment.getApplication()
        val tile = Robolectric.buildService(SeliTileService::class.java).create().get()
        val snapshot = SeliDay.snapshot(at, settings)!!
        val root = materialScope(context, device, false, ColorScheme()) { with(tile) { day(snapshot, Labels(context)) } }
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
}
