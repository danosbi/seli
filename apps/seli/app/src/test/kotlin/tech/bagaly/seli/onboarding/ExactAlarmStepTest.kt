package tech.bagaly.seli.onboarding

import android.app.AlarmManager
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import tech.bagaly.seli.ui.onboarding.DoneScreen
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.theme.SeliTheme

/** Décision du 02/12 (Q12) : en fin d'accueil, proposer l'heure exacte si les rappels sont actifs et qu'elle manque. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class DoneExactAlarmTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()

    private fun shown(reminders: Boolean, exact: Boolean): Boolean {
        ShadowAlarmManager.setCanScheduleExactAlarms(exact)
        val vm = OnboardingViewModel(app)
        compose.setContent { SeliTheme { DoneScreen(vm, onFinished = {}, remindersEnabled = reminders) } }
        compose.waitForIdle()
        return compose.onAllNodesWithText("Autoriser l'heure exacte", substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `rappels actifs sans heure exacte - proposee`() = assertTrue(shown(reminders = true, exact = false))

    @Test
    fun `heure exacte deja autorisee - rien`() = assertTrue(!shown(reminders = true, exact = true))

    @Test
    fun `rappels coupes - rien`() = assertTrue(!shown(reminders = false, exact = false))
}
