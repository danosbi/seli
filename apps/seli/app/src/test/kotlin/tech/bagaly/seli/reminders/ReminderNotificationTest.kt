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
        // Réglages et mémoire des rappels gardés d'un test à l'autre : repartir de zéro.
        runBlocking { app.seli.settings.update { tech.bagaly.seli.core.settings.SeliSettings() } }
        app.getSharedPreferences("seli_reminders", android.content.Context.MODE_PRIVATE).edit().clear().commit()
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

    private fun ring(kind: PrayerKind, offset: Long, edit: (tech.bagaly.seli.core.settings.SeliSettings) -> tech.bagaly.seli.core.settings.SeliSettings): android.app.Notification {
        runBlocking { app.seli.settings.update { edit(it.copy(onboardingDone = true, place = niort, remindersEnabled = true, eveQuestion = false)) } }
        val settings = runBlocking { app.seli.settings.readOrNull()!! }
        val at = PrayerCalculator.compute(day, niort, settings.calc)!![kind].instant.plusSeconds(offset)
        // Programmé avant l'heure de la prière, même si le réveil est livré en retard.
        Reminders.clock = Clock.fixed(at.minusSeconds(60 + maxOf(offset, 0)), ZoneOffset.UTC)
        runBlocking { Reminders.schedule(app) }
        Reminders.clock = Clock.fixed(at, ZoneOffset.UTC)
        runBlocking { Reminders.onRemind(app) }
        return shadowOf(manager).allNotifications.single()
    }

    private fun text(n: android.app.Notification) = n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()

    /** Décision du 17/12 : 10 minutes avant, l'heure de la prière est dite (« À 16:32 ») ; l'adhan attend l'heure. */
    @Test
    fun `rappel avant la priere - l'heure est annoncee, sans l'adhan`() {
        val n = ring(PrayerKind.ASR, -600) { it.copy(reminderAdvance = 10, adhanSound = true) }
        assertEquals("Asr", n.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("À ", text(n).take(2))
        assertEquals(Reminders.CHANNEL_REMINDERS, n.channelId)
    }

    /** Le rappel remis à [AdhanService] (null : pas d'adhan, rappel ordinaire). */
    private fun adhanStarted(): android.content.Intent? =
        shadowOf(app).nextStartedService?.takeIf { it.action == AdhanService.ACTION_PLAY }

    private fun ringAdhan(kind: PrayerKind, offset: Long = 0, strong: Boolean = false): android.content.Intent? {
        manager.cancelAll()
        while (shadowOf(app).nextStartedService != null) Unit
        val edit = { s: tech.bagaly.seli.core.settings.SeliSettings ->
            s.copy(adhanSound = true, strongVibration = strong, reminderKinds = PrayerKind.entries.toSet())
        }
        runCatching { ring(kind, offset, edit) } // sans notification quand le service la porte
        return adhanStarted()
    }

    @Test
    fun `adhan - a l'heure de la priere, pas en retard, ni au Fajr ni au Chourouq`() {
        val playing = ringAdhan(PrayerKind.ASR)!!.getParcelableExtra(AdhanService.EXTRA_PLAYING, android.app.Notification::class.java)!!
        assertEquals(Reminders.CHANNEL_ADHAN, playing.channelId)
        assertEquals("Arrêter", playing.actions.single().title)
        // Le canal ne joue rien lui-même (Wear OS couperait le son) : l'adhan vient du service.
        assertEquals(null, manager.getNotificationChannel(playing.channelId).sound)
        assertEquals(0, shadowOf(manager).allNotifications.size)
        for ((kind, late) in listOf(PrayerKind.FAJR to 0L, PrayerKind.SUNRISE to 0L, PrayerKind.MAGHRIB to 600L)) {
            assertEquals(null, ringAdhan(kind, late))
            assertEquals(Reminders.CHANNEL_REMINDERS, shadowOf(manager).allNotifications.single().channelId)
        }
        val strong = ringAdhan(PrayerKind.ISHA, strong = true)!!.getParcelableExtra(AdhanService.EXTRA_PLAYING, android.app.Notification::class.java)!!
        assertEquals(Reminders.CHANNEL_ADHAN_STRONG, strong.channelId)
    }

    @Test
    fun `adhan - montre en silencieux ou Ne pas deranger, rappel ordinaire`() {
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE
        assertEquals(null, ringAdhan(PrayerKind.ASR))
        assertEquals(Reminders.CHANNEL_REMINDERS, shadowOf(manager).allNotifications.single().channelId)
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertEquals(null, ringAdhan(PrayerKind.ASR))
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    @Test
    fun `iqama reglee - ajoutee a l'heure de la priere`() {
        val n = ring(PrayerKind.ASR, 0) { it.copy(iqama = mapOf(PrayerKind.ASR to 10)) }
        val asr = PrayerCalculator.compute(day, niort, tech.bagaly.seli.core.calc.CalcSettings())!![PrayerKind.ASR]
        val labels = tech.bagaly.seli.ui.Labels(app)
        val iqama = tech.bagaly.seli.core.calc.PrayerTime(asr.instant.plusSeconds(600), asr.approximate)
        assertEquals("${labels.time(asr, niort.zoneId)} · Iqama ${labels.time(iqama, niort.zoneId)}", text(n))
    }

    /** Calage sur une date (16/12) : le 21 juin à 10 h, une fois, et la notification ouvre « Caler sur ma mosquée ». */
    @Test
    fun `deuxieme date du calage - rappelee le jour venu, une seule fois`() {
        val june = LocalDate.of(2027, 6, 21)
        val december = LocalDate.of(2026, 12, 16)
        val c = PrayerCalculator.compute(december, niort, tech.bagaly.seli.core.calc.CalcSettings())!!
        val kept = tech.bagaly.seli.core.mosque.MosqueDay(december, PrayerKind.entries.associateWith { c[it].instant.atZone(niort.zoneId).toLocalTime() })
        runBlocking {
            app.seli.settings.update {
                it.copy(
                    onboardingDone = true, place = niort, remindersEnabled = true, eveQuestion = false,
                    mosqueKept = tech.bagaly.seli.core.mosque.MosqueEntry(kept, niort), mosqueRemindOn = june,
                )
            }
        }
        // Réveil arrivé en avance : rien.
        Reminders.clock = Clock.fixed(june.minusDays(1).atTime(10, 0).atZone(niort.zoneId).toInstant(), ZoneOffset.UTC)
        runBlocking { Reminders.onMosque(app) }
        assertEquals(0, shadowOf(manager).allNotifications.size)
        Reminders.clock = Clock.fixed(june.atTime(10, 5).atZone(niort.zoneId).toInstant(), ZoneOffset.UTC)
        runBlocking { Reminders.onMosque(app) }
        val n = shadowOf(manager).allNotifications.single()
        assertEquals("Caler sur ma mosquée", n.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("Ajoutez les horaires du 21 juin pour affiner.", n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
        assertEquals(tech.bagaly.seli.MainActivity.ACTION_MOSQUE, shadowOf(n.contentIntent).savedIntent.action)
        val after = runBlocking { app.seli.settings.readOrNull()!! }
        assertEquals(null, after.mosqueRemindOn)
        assertEquals(kept.date, after.mosqueKept?.day?.date)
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
