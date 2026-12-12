package tech.bagaly.seli.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.seli
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * BC97 (décision du 08/12/2026) : sans l'heure exacte, le rappel passe par des réveils relais livrés même en veille
 * profonde (`setAndAllowWhileIdle`). Un relais arrivé avant l'heure ne vibre pas et pose le suivant ; à l'heure, le
 * rappel vibre une fois. Avec l'heure exacte : un seul réveil exact, comme avant.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class RelayTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val day = LocalDate.of(2026, 12, 9)

    @Before
    fun setUp(): Unit = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.seli.settings.update { it.copy(onboardingDone = true, place = niort, remindersEnabled = true, eveQuestion = false) }
    }

    @After
    fun tearDown() {
        Reminders.clock = Clock.systemUTC()
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    private fun at(t: Instant) {
        Reminders.clock = Clock.fixed(t, ZoneOffset.UTC)
    }

    private fun remind() = alarms.scheduledAlarms.single { a -> a.operation?.let { shadowOf(it).savedIntent.action } == Reminders.ACTION_REMIND }

    private fun posts() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        .filter { it.channelId == Reminders.CHANNEL_REMINDERS }

    private fun fajr(): Instant {
        val settings = runBlocking { app.seli.settings.readOrNull()!! }
        return PrayerCalculator.compute(day, niort, settings.calc)!![PrayerKind.FAJR].instant
    }

    @Test
    fun `sans heure exacte - relais livres en veille, aucune vibration avant le Fajr, une a l'heure`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val fajr = fajr()
        at(fajr.minusSeconds(6 * 3600)) // minuit passé, la montre dort jusqu'au Fajr
        runBlocking { Reminders.schedule(app) }
        var relays = 0
        while (true) {
            val alarm = remind()
            assertTrue("réveil livré même en veille profonde", alarm.isAllowWhileIdle)
            val ring = Instant.ofEpochMilli(alarm.triggerAtTime)
            at(ring) // chaque réveil arrive à l'heure demandée
            runBlocking { Reminders.onRemind(app) }
            if (ring >= fajr) break
            relays++
            assertTrue("pas de vibration au relais $relays", posts().isEmpty())
            assertTrue("chaîne trop longue", relays < 15)
        }
        assertEquals("le rappel du Fajr vibre à l'heure", 1, posts().size)
        assertTrue("au moins un relais", relays > 0)
        assertTrue("prochain rappel : le Dhohr", Instant.ofEpochMilli(remind().triggerAtTime) > fajr)
    }

    @Test
    fun `relais en retard - le rappel arrive quand meme, sans attendre`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val fajr = fajr()
        at(fajr.minusSeconds(90))
        runBlocking { Reminders.schedule(app) }
        assertEquals("à moins de 2 min, on vise le Fajr lui-même", fajr, Instant.ofEpochMilli(remind().triggerAtTime))
        at(fajr.plusSeconds(80)) // Android l'a livré 80 s après l'heure
        runBlocking { Reminders.onRemind(app) }
        assertEquals(1, posts().size)
    }

    @Test
    fun `avec heure exacte - un seul reveil, a l'heure du Fajr`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val fajr = fajr()
        at(fajr.minusSeconds(6 * 3600))
        runBlocking { Reminders.schedule(app) }
        assertEquals(fajr, Instant.ofEpochMilli(remind().triggerAtTime))
    }
}
