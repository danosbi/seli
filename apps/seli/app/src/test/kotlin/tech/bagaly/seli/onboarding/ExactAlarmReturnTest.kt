package tech.bagaly.seli.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.Lifecycle
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import tech.bagaly.seli.ui.onboarding.ExactAlarmScreen
import tech.bagaly.seli.ui.theme.SeliTheme

/**
 * BC97 (08/12) : au retour des réglages du système avec l'heure exacte accordée, l'étape passe à la suivante, avec la
 * vraie navigation. Sur 5566, naviguer pendant le rappel de reprise faisait planter Seli
 * (ConcurrentModificationException dans NavController) : retour au cadran au lieu de « C'est prêt ».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class ExactAlarmReturnTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() = ShadowAlarmManager.setCanScheduleExactAlarms(false)

    @Test
    fun `retour des reglages, heure exacte accordee - ecran suivant, sans plantage`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        compose.setContent {
            SeliTheme {
                val nav = rememberSwipeDismissableNavController()
                SwipeDismissableNavHost(navController = nav, startDestination = "rappels") {
                    composable("rappels") { LaunchedEffect(Unit) { nav.navigate("heure") } }
                    composable("heure") { ExactAlarmScreen(onNext = { nav.navigate("fin") }) }
                    composable("fin") { Text("C'est prêt") }
                }
            }
        }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Rappels à l'heure").fetchSemanticsNodes().isNotEmpty())
        // Départ vers les réglages du système, interrupteur activé, retour.
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("C'est prêt").fetchSemanticsNodes().isNotEmpty())
    }
}
