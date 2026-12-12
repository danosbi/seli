package tech.bagaly.seli.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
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
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.day.TimedEvent
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.reminders.Reminder
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.Labels
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Décision du 02/12 (pas de bug en V1) : le soir de la veille du Ramadan, la question et le rappel de l'Icha sonnent
 * au même instant. Avant, chaque réveil réarmait l'autre « tout de suite » (pas encore noté comme livré) : la question
 * (ou l'Icha) vibrait deux fois. Heure injectée par [Reminders.clock].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class EveEveningTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val eveDate = LocalDate.of(2027, 2, 6) // 29 Cha'bane 1448

    @Before
    fun setUp(): Unit = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Heure exacte autorisée : ce test porte sur les instants visés, pas sur les relais (voir RelayTest).
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.seli.settings.update { it.copy(onboardingDone = true, place = paris, remindersEnabled = true, eveQuestion = true) }
    }

    @After
    fun tearDown() {
        Reminders.clock = Clock.systemUTC()
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    private fun at(t: Instant) {
        Reminders.clock = Clock.fixed(t, ZoneOffset.UTC)
    }

    /** Heure programmée de chaque réveil de Seli : action → instant. */
    private fun scheduled(): Map<String, Instant> = alarms.scheduledAlarms.mapNotNull { a ->
        val action = a.operation?.let { shadowOf(it).savedIntent.action } ?: return@mapNotNull null
        action to Instant.ofEpochMilli(a.triggerAtTime)
    }.toMap()

    private fun questionPosts(): List<Notification> =
        shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.filter { it.channelId == Reminders.CHANNEL_QUESTIONS }

    private fun ishaOfEve(): Instant {
        val settings = runBlocking { app.seli.settings.readOrNull()!! }
        val isha = EveQuestion.ask(eveDate, settings)!!
        // Cas étudié : la question et le rappel de l'Icha au même instant.
        assertEquals(PrayerCalculator.compute(eveDate, paris, settings.calc)!![PrayerKind.ISHA].instant, isha)
        return isha
    }

    @Test
    fun `rappel puis question - chacun ne reprogramme que le sien, la question vibre une fois`() {
        val isha = ishaOfEve()
        at(isha.minusSeconds(600))
        runBlocking { Reminders.schedule(app) }
        assertEquals(isha, scheduled()[Reminders.ACTION_ASK])
        assertEquals(isha, scheduled()[Reminders.ACTION_REMIND])

        // Les deux réveils sonnent, le rappel est traité d'abord, avec 30 s de retard.
        at(isha.plusSeconds(30))
        runBlocking { Reminders.onRemind(app) }
        assertEquals("la question n'est pas réarmée par le rappel", isha, scheduled()[Reminders.ACTION_ASK])
        assertTrue("prochain rappel : le Fajr de demain", scheduled()[Reminders.ACTION_REMIND]!! > isha.plusSeconds(3600))

        runBlocking { Reminders.onAsk(app) }
        val ask = scheduled()[Reminders.ACTION_ASK]!!
        assertTrue("prochaine question au Chourouq, pas tout de suite ($ask)", ask > isha.plusSeconds(6 * 3600))
        val posts = questionPosts()
        assertEquals("une seule question affichée", 1, posts.size)
        assertTrue("reposée sans nouvelle vibration", posts.single().flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    @Test
    fun `question puis rappel - le rappel de l'Icha une seule fois`() {
        val isha = ishaOfEve()
        at(isha.minusSeconds(600))
        runBlocking { Reminders.schedule(app) }
        at(isha.plusSeconds(30))
        runBlocking { Reminders.onAsk(app) }
        assertEquals("le rappel n'est pas réarmé par la question", isha, scheduled()[Reminders.ACTION_REMIND])
        runBlocking { Reminders.onRemind(app) }
        assertTrue("après l'Icha, le rappel suivant est le Fajr", scheduled()[Reminders.ACTION_REMIND]!! > isha.plusSeconds(3600))
    }

    /** Décision du 02/12 (Q5) : le rappel du Maghrib s'appelle « Iftar » un jour de jeûne. */
    @Test
    fun `Maghrib en Ramadan - titre Iftar`() {
        val settings = runBlocking { app.seli.settings.readOrNull()!! }
        val ramadanDay = LocalDate.of(2027, 2, 20)
        val day = PrayerCalculator.compute(ramadanDay, paris, settings.calc)!!
        val labels = Labels(app)
        val maghrib = Reminder.Prayer(TimedEvent(PrayerKind.MAGHRIB, day[PrayerKind.MAGHRIB], ramadanDay))
        assertEquals("Iftar", Reminders.prayerTitle(app, labels, maghrib, settings))
        val ordinary = LocalDate.of(2027, 1, 10)
        val day2 = PrayerCalculator.compute(ordinary, paris, settings.calc)!!
        assertEquals("Maghrib", Reminders.prayerTitle(app, labels, Reminder.Prayer(TimedEvent(PrayerKind.MAGHRIB, day2[PrayerKind.MAGHRIB], ordinary)), settings))
    }
}
