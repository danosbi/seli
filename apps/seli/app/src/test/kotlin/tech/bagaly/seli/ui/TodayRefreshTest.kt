package tech.bagaly.seli.ui

import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.R
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.day.Surface
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.ui.today.TodayScreen
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

/**
 * BC33 (essai du 01/12 sur emulator-5554) : l'écran Aujourd'hui, ouvert, se met à jour **tout de suite** quand l'heure
 * (`ACTION_TIME_CHANGED`) ou le fuseau (`ACTION_TIMEZONE_CHANGED`) change : prochaine prière, compte à rebours et date
 * hégirienne correspondent à la nouvelle heure sans attendre la minute suivante.
 *
 * L'horloge de Compose n'avance pas d'elle-même (`autoAdvance = false`) : le rafraîchissement de chaque minute ne peut
 * pas se déclencher pendant le test ; seule la réception de la diffusion peut mettre l'écran à jour. Sans le
 * correctif, ce test échoue (vérifié le 01/12 en retirant l'écoute des diffusions).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class TodayRefreshTest {

    @get:Rule
    val compose = createComposeRule()

    private val original = TimeZone.getDefault()
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, locationMode = LocationMode.CITY, place = paris)
    private val app get() = RuntimeEnvironment.getApplication()

    @After
    fun restore() = TimeZone.setDefault(original)

    private fun at(iso: String): Instant = LocalDateTime.parse(iso).atZone(paris.zoneId).toInstant()

    /** Ce que l'écran doit afficher à [now] : prochaine prière, son heure, le compte à rebours, la date hégirienne. */
    private fun expected(now: Instant): List<String> {
        val labels = Labels(app)
        val s = SeliDay.snapshot(now, settings)!!
        val primary = Surface.of(s).primary
        val tomorrow = primary.instant.atZone(paris.zoneId).toLocalDate() != s.date
        val countdown = app.getString(
            if (tomorrow) R.string.in_time_tomorrow else R.string.in_time,
            labels.duration(Duration.between(now, primary.instant)),
        )
        return listOf(labels.moment(primary), labels.time(primary, paris.zoneId), countdown, labels.hijri(s.hijri!!))
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun checkShows(now: Instant, what: String) {
        expected(now).forEach { assertTrue("$what : « $it » attendu à l'écran", shown(it)) }
    }

    private fun broadcastAndRender(action: String) {
        app.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun runScenario(action: String, before: Instant, after: Instant) {
        var clock = before
        compose.mainClock.autoAdvance = false
        compose.setContent { SeliTheme { TodayScreen(settings, onWeek = {}, onQibla = {}, onSettings = {}, clock = { clock }) } }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        checkShows(before, "avant")
        // La montre change d'heure (ou de fuseau) pendant que l'écran est ouvert.
        clock = after
        // Prochaine prière, heure, compte à rebours et date hégirienne changent tous entre les deux moments.
        expected(after).zip(expected(before)).forEach { (a, b) -> assertTrue("« $a » doit différer de « $b »", a != b) }
        broadcastAndRender(action)
        checkShows(after, "après $action")
    }

    @Test
    fun `heure changee ecran ouvert - mise a jour immediate`() {
        // 1er décembre 2026 à 15:30 (Maghrib à venir, 21 Joumada II) → 2 décembre à 10:00 (Dhohr à venir, 22 Joumada II).
        runScenario(Intent.ACTION_TIME_CHANGED, at("2026-12-01T15:30"), at("2026-12-02T10:00"))
    }

    @Test
    fun `fuseau change ecran ouvert - mise a jour immediate`() {
        // Arrivée d'un voyage : la montre passe au fuseau de Bamako pendant que l'écran est ouvert (et l'heure a avancé
        // pendant le vol) ; les horaires restent ceux de Paris (ville choisie), recalculés à la nouvelle heure.
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Bamako"))
        runScenario(Intent.ACTION_TIMEZONE_CHANGED, at("2026-12-01T11:00"), at("2026-12-01T19:30"))
    }
}
