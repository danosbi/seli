package tech.bagaly.seli.ui

import android.app.Activity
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
 * Écran gardé allumé là où l'on lit, choisit, attend ou fait un geste (demandes du 16/12, après l'essai sur la Pixel Watch 3 :
 * la montre s'éteignait pendant l'accueil et la calibration, et revenait au cadran). Jamais sur les écrans qu'on regarde
 * d'un coup d'œil, pour la batterie. La liste des écrans est dans la navigation (MainActivity, Routes.awake).
 *
 * Fichier autonome, à recopier tel quel dans Stade, Temps visible et Léon Compagnon. Dans l'activité :
 *   override fun onUserInteraction() { super.onUserInteraction(); UserTouches.count.intValue++ }
 */

/** Touchers de l'utilisateur (écran, boutons), comptés par l'activité. */
internal object UserTouches {
    val count: MutableIntState = mutableIntStateOf(0)
}

/**
 * Durée sans aucun toucher après laquelle la montre se rendort normalement : oubliée sur une table, elle viderait sinon sa
 * batterie. Chaque toucher la repousse.
 */
internal enum class Awake(val idleMs: Long) {
    /** On attend ou on fait un geste, sans toucher l'écran : accueil, recherche de position, téléphone, Qibla. */
    LONG(10 * 60 * 1000L),

    /** On lit ou on choisit : réglages, questions, À propos. */
    SHORT(2 * 60 * 1000L),
}

/**
 * Garde l'écran de [activity] allumé selon [awake] (null : veille normale), tant que l'appli est au premier plan.
 *
 * Sur la vue, pas par FLAG_KEEP_SCREEN_ON : les messages de Wear Compose (« Enregistré », « Ouvert sur le téléphone »)
 * posent ce drapeau sur la fenêtre de l'activité et l'effacent en se fermant ; la montre se rendormait juste après
 * (Pixel Watch 3, 16/12).
 */
@Composable
internal fun KeepScreenOn(activity: Activity, awake: Awake?) {
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val touches = UserTouches.count.intValue
    val view = activity.window.decorView
    LaunchedEffect(awake, resumed, touches) {
        if (awake != null && resumed) {
            view.keepScreenOn = true
            delay(awake.idleMs)
        }
        view.keepScreenOn = false
    }
}
