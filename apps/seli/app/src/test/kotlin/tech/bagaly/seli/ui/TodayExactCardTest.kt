package tech.bagaly.seli.ui

import android.Manifest
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.seli
import java.time.ZoneId

/**
 * BC97 (décision du 08/12) : tant que l'heure exacte manque, l'écran Aujourd'hui propose de l'autoriser (rappels actifs,
 * notifications accordées). Rien quand elle est accordée, ni quand les rappels sont coupés.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class TodayExactCardTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")

    @After
    fun tearDown() = ShadowAlarmManager.setCanScheduleExactAlarms(false)

    private fun cardShown(reminders: Boolean, exact: Boolean): Boolean {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(exact)
        runBlocking {
            app.seli.settings.update {
                it.copy(onboardingDone = true, methodConfirmed = true, place = paris, zoneAcknowledged = "Europe/Paris", remindersEnabled = reminders)
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            return try {
                compose.onNode(hasScrollAction()).performScrollToNode(hasText("Pour des rappels à l'heure exacte"))
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    @Test
    fun `heure exacte absente - carte`() = assertTrue(cardShown(reminders = true, exact = false))

    @Test
    fun `heure exacte accordee - pas de carte`() = assertFalse(cardShown(reminders = true, exact = true))

    @Test
    fun `rappels coupes - pas de carte`() = assertFalse(cardShown(reminders = false, exact = false))
}
