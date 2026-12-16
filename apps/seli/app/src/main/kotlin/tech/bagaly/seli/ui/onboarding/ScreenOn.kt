package tech.bagaly.seli.ui.onboarding

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay

/*
 * Écran allumé pendant l'accueil (test interne 1.0.3 sur la Pixel Watch 3, demande du 16/12) : la montre s'éteignait entre
 * deux étapes et revenait au cadran.
 *
 * Fichier autonome, à recopier tel quel dans Stade et Temps visible. Dans l'activité :
 *   override fun onUserInteraction() { super.onUserInteraction(); UserTouches.count.intValue++ }
 */

/** Touchers de l'utilisateur (écran, boutons), comptés par l'activité. */
internal object UserTouches {
    val count: MutableIntState = mutableIntStateOf(0)
}

/**
 * Sans aucun toucher pendant ce temps, la montre se rendort normalement : oubliée sur une table au milieu de l'accueil,
 * elle viderait sinon sa batterie. L'étape est gardée ([OnboardingProgress]), rien n'est perdu.
 */
internal const val IDLE_LIMIT_MS = 10 * 60 * 1000L

/** Garde l'écran de [activity] allumé tant que [active] est vrai et que l'appli est au premier plan. */
@Composable
internal fun KeepScreenOn(activity: Activity, active: Boolean) {
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val touches = UserTouches.count.intValue
    LaunchedEffect(active && resumed, touches) {
        if (active && resumed) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            delay(IDLE_LIMIT_MS)
        }
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
