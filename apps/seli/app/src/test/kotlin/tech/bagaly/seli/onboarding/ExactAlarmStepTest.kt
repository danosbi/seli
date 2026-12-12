package tech.bagaly.seli.onboarding

import android.Manifest
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.After
import org.junit.Assert.assertEquals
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
import tech.bagaly.seli.ui.onboarding.DoneScreen
import tech.bagaly.seli.ui.onboarding.ExactAlarmScreen
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.onboarding.needsExactStep
import tech.bagaly.seli.ui.theme.SeliTheme

/**
 * BC97 (décision du 08/12) : l'heure exacte a son étape dans l'accueil, juste après la permission de notification,
 * quand les rappels sont actifs et qu'elle manque. Remplace la ligne de fin d'accueil (décision du 02/12, Q12).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class ExactAlarmStepTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()

    @After
    fun tearDown() = ShadowAlarmManager.setCanScheduleExactAlarms(false)

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `etape utile - rappels actifs, notifications accordees, heure exacte absente`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertFalse("notifications refusées : rien à proposer", needsExactStep(app, remindersEnabled = true))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(needsExactStep(app, remindersEnabled = true))
        assertFalse("rappels coupés", needsExactStep(app, remindersEnabled = false))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertFalse("déjà accordée", needsExactStep(app, remindersEnabled = true))
    }

    @Test
    fun `etape - Autoriser ouvre le reglage du systeme, Plus tard continue`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        var next = 0
        compose.setContent { SeliTheme { ExactAlarmScreen(onNext = { next++ }) } }
        compose.waitForIdle()
        assertTrue(shown("Rappels à l'heure"))
        compose.onNodeWithText("Autoriser").performClick()
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, opened.action)
        // Sans adresse : les Paramètres de la Pixel Watch 3 plantaient sur « package:… » (BC117, 12/12).
        assertEquals(null, opened.data)
        assertEquals(0, next)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Plus tard"))
        compose.onNodeWithText("Plus tard").performClick()
        assertEquals(1, next)
    }

    @Test
    fun `etape - heure exacte deja accordee au retour, elle se ferme seule`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        var next = 0
        compose.setContent { SeliTheme { ExactAlarmScreen(onNext = { next++ }) } }
        compose.waitForIdle()
        assertEquals(1, next)
    }

    @Test
    fun `fin d'accueil - plus de ligne heure exacte`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val vm = OnboardingViewModel(app)
        compose.setContent { SeliTheme { DoneScreen(vm, tech.bagaly.seli.core.settings.SeliSettings(), onJumuah = {}, onFinished = {}) } }
        compose.waitForIdle()
        assertFalse(shown("Autoriser l'heure exacte"))
    }
}
