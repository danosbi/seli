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

    /** Joumou'a à 13:00, rappelée 30 min avant (décision du 11/12) : l'heure est dite, et la notification reste jusqu'à l'Asr. */
    @Test
    fun `Joumou'a - rappel en avance, l'heure est annoncee`() {
        val friday = LocalDate.of(2027, 7, 9)
        runBlocking {
            app.seli.settings.update {
                it.copy(
                    onboardingDone = true, place = niort, remindersEnabled = true, eveQuestion = false,
                    jumuah = tech.bagaly.seli.core.jumuah.JumuahTime(java.time.LocalTime.of(13, 0), niort), jumuahAdvance = 30,
                )
            }
        }
        val at = friday.atTime(12, 30).atZone(niort.zoneId).toInstant()
        Reminders.clock = Clock.fixed(at.minusSeconds(60), ZoneOffset.UTC)
        runBlocking { Reminders.schedule(app) }
        Reminders.clock = Clock.fixed(at, ZoneOffset.UTC)
        runBlocking { Reminders.onRemind(app) }
        val n = shadowOf(manager).allNotifications.single()
        assertEquals("Joumou'a", n.extras.getString(android.app.Notification.EXTRA_TITLE))
        // 12 ou 24 h selon la montre simulée.
        assertEquals("À " + tech.bagaly.seli.ui.Labels(app).clock(java.time.LocalTime.of(13, 0)), n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
        val settings = runBlocking { app.seli.settings.readOrNull()!! }
        val asr = PrayerCalculator.compute(friday, niort, settings.calc)!![PrayerKind.ASR].instant
        assertEquals(Duration.between(at, asr).toMillis(), n.timeoutAfter)
    }

    /** Voyage le même jour : le Maghrib a sonné à Istanbul, il sonne encore le soir à Paris (revue du 11/12). */
    @Test
    fun `voyage - la priere sonne aussi a l'arrivee`() {
        val istanbul = Place(41.0082, 28.9784, ZoneId.of("Europe/Istanbul"), "Istanbul", "TR")
        fun ring(place: Place): Int {
            runBlocking {
                app.seli.settings.update { it.copy(onboardingDone = true, place = place, remindersEnabled = true, eveQuestion = false) }
            }
            val settings = runBlocking { app.seli.settings.readOrNull()!! }
            val at = PrayerCalculator.compute(day, place, settings.calc)!![PrayerKind.MAGHRIB].instant
            Reminders.clock = Clock.fixed(at.minusSeconds(60), ZoneOffset.UTC)
            runBlocking { Reminders.schedule(app) }
            manager.cancelAll()
            Reminders.clock = Clock.fixed(at, ZoneOffset.UTC)
            runBlocking { Reminders.onRemind(app) }
            return shadowOf(manager).allNotifications.size
        }
        assertEquals(1, ring(istanbul))
        assertEquals(1, ring(niort))
        // Et jamais deux fois au même endroit.
        assertEquals(0, ring(niort))
    }
}
