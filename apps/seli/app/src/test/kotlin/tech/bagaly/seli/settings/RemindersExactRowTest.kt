package tech.bagaly.seli.settings

import android.Manifest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.settings.RemindersSettingsScreen
import tech.bagaly.seli.ui.theme.SeliTheme

/**
 * Demande de Daouda (09/12) : « Autoriser l'heure exacte » juste sous l'interrupteur des rappels, avant la liste des
 * prières ; tout en bas, il a fallu descendre pour la trouver.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w227dp-h900dp")
class RemindersExactRowTest {

    @get:Rule
    val compose = createComposeRule()

    @After
    fun tearDown() = ShadowAlarmManager.setCanScheduleExactAlarms(false)

    private fun open(exact: Boolean) {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(exact)
        compose.setContent { SeliTheme { RemindersSettingsScreen(SeliSettings(remindersEnabled = true), update = {}) } }
        compose.waitForIdle()
    }

    private fun top(text: String) = compose.onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun `heure exacte absente - juste sous l'interrupteur, avant la liste des prieres`() {
        open(exact = false)
        val switch = top("Vibrer à l'heure")
        val exact = top("Autoriser l'heure exacte")
        val which = top("Pour quelles prières")
        assertTrue("sous l'interrupteur ($switch < $exact)", switch < exact)
        assertTrue("avant la liste des prières ($exact < $which)", exact < which)
        // Vibration forte aussi en haut (Daouda, 09/12), juste après l'heure exacte.
        val strong = top("Vibration forte")
        assertTrue("vibration forte après l'heure exacte ($exact < $strong)", exact < strong)
        assertTrue("vibration forte avant la liste ($strong < $which)", strong < which)
    }

    @Test
    fun `heure exacte accordee - rien`() {
        open(exact = true)
        assertTrue(compose.onAllNodesWithText("Autoriser l'heure exacte", substring = true).fetchSemanticsNodes().isEmpty())
    }
}
