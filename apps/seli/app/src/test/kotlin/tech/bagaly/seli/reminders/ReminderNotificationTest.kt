package tech.bagaly.seli.reminders

import android.Manifest
import android.app.NotificationManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.seli
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Décisions du 09/12 (après le Fajr manqué pendant le sommeil) : la notification d'un rappel reste jusqu'à la prière
 * suivante (avant : 30 minutes), et le réglage « Vibration forte » passe par un second canal, à la vibration plus longue.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class ReminderNotificationTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(NotificationManager::class.java)
    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val day = LocalDate.of(2026, 12, 9)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Reminders.createChannels(app)
    }

    @After
    fun tearDown() {
        Reminders.clock = Clock.systemUTC()
    }

    private fun fajrNotification(strong: Boolean): android.app.Notification {
        runBlocking {
            app.seli.settings.update { it.copy(onboardingDone = true, place = niort, remindersEnabled = true, eveQuestion = false, strongVibration = strong) }
        }
        val settings = runBlocking { app.seli.settings.readOrNull()!! }
        val fajr = PrayerCalculator.compute(day, niort, settings.calc)!![PrayerKind.FAJR].instant
        Reminders.clock = Clock.fixed(fajr.minusSeconds(60), ZoneOffset.UTC)
        runBlocking { Reminders.schedule(app) }
        Reminders.clock = Clock.fixed(fajr.plusSeconds(45), ZoneOffset.UTC) // 45 s de retard, comme sur la montre le 09/12
        runBlocking { Reminders.onRemind(app) }
        return shadowOf(manager).allNotifications.single()
    }

    @Test
    fun `Fajr - affiche jusqu'au Dhohr, pas 30 minutes`() {
        val n = fajrNotification(strong = false)
        val settings = runBlocking { app.seli.settings.readOrNull()!! }
        val times = PrayerCalculator.compute(day, niort, settings.calc)!!
        val expected = Duration.between(times[PrayerKind.FAJR].instant.plusSeconds(45), times[PrayerKind.DHUHR].instant)
        assertEquals(expected.toMillis(), n.timeoutAfter)
    }

    @Test
    fun `vibration normale - canal Rappels, deux impulsions`() {
        val n = fajrNotification(strong = false)
        assertEquals(Reminders.CHANNEL_REMINDERS, n.channelId)
        assertArrayEquals(Reminders.PATTERN_NORMAL, manager.getNotificationChannel(n.channelId).vibrationPattern)
    }

    @Test
    fun `vibration forte - second canal, trois impulsions plus longues`() {
        val n = fajrNotification(strong = true)
        assertEquals(Reminders.CHANNEL_REMINDERS_STRONG, n.channelId)
        assertArrayEquals(Reminders.PATTERN_STRONG, manager.getNotificationChannel(n.channelId).vibrationPattern)
    }
}
