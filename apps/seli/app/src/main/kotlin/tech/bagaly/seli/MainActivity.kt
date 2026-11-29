package tech.bagaly.seli

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import tech.bagaly.seli.ui.onboarding.AsrScreen
import tech.bagaly.seli.ui.onboarding.CityScreen
import tech.bagaly.seli.ui.onboarding.DoneScreen
import tech.bagaly.seli.ui.onboarding.LocatingScreen
import tech.bagaly.seli.ui.onboarding.MethodScreen
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.onboarding.RemindersScreen
import tech.bagaly.seli.ui.onboarding.WelcomeScreen
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.ui.today.TodayScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SeliTheme { SeliNavigation() } }
    }
}

private object Routes {
    const val WELCOME = "welcome"
    const val LOCATING = "locating"
    const val CITY = "city"
    const val METHOD = "method"
    const val ASR = "asr"
    const val REMINDERS = "reminders"
    const val DONE = "done"
    const val TODAY = "today"
}

@Composable
private fun SeliNavigation(vm: OnboardingViewModel = viewModel()) {
    val loaded by vm.settings.collectAsStateWithLifecycle()
    val settings = loaded ?: return
    val nav = rememberSwipeDismissableNavController()
    // Écran de départ fixé au premier chargement des réglages.
    val start = remember { if (settings.onboardingDone && settings.place != null) Routes.TODAY else Routes.WELCOME }

    AppScaffold {
        SwipeDismissableNavHost(navController = nav, startDestination = start) {
            composable(Routes.WELCOME) {
                WelcomeScreen(vm, onLocate = { nav.navigate(Routes.LOCATING) }, onCity = { nav.navigate(Routes.CITY) })
            }
            composable(Routes.LOCATING) {
                LocatingScreen(
                    vm,
                    onFound = { nav.navigate(Routes.METHOD) { popUpTo(Routes.WELCOME) } },
                    onFallback = { nav.navigate(Routes.CITY) { popUpTo(Routes.WELCOME) } },
                )
            }
            composable(Routes.CITY) { CityScreen(vm, onChosen = { nav.navigate(Routes.METHOD) }) }
            composable(Routes.METHOD) { MethodScreen(vm, settings, onChosen = { nav.navigate(Routes.ASR) }) }
            composable(Routes.ASR) { AsrScreen(vm, onChosen = { nav.navigate(Routes.REMINDERS) }) }
            composable(Routes.REMINDERS) { RemindersScreen(vm, settings, onNext = { nav.navigate(Routes.DONE) }) }
            composable(Routes.DONE) {
                DoneScreen(vm, onFinished = {
                    nav.navigate(Routes.TODAY) { popUpTo(nav.graph.id) { inclusive = true } }
                })
            }
            composable(Routes.TODAY) {
                TodayScreen(settings, onChangePlace = { nav.navigate(Routes.WELCOME) })
            }
        }
    }
}
