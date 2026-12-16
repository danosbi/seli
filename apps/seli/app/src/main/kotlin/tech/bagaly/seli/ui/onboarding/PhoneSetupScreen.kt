package tech.bagaly.seli.ui.onboarding

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import tech.bagaly.seli.R
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.OpenedOnPhone
import tech.bagaly.seli.ui.PhoneApp
import tech.bagaly.seli.ui.PhoneApp.Opened
import tech.bagaly.seli.ui.PhoneWaitContent

/**
 * Accueil sur le téléphone (demande du 16/12) : ouvre là-bas « Configurer Seli pour votre montre », puis attend. Sans
 * l'appli, sa fiche Play d'abord ; dès qu'elle est installée, la page de configuration s'ouvre toute seule. La montre
 * passe à la suite quand le téléphone a terminé ([OnboardingProgress.phoneDone], suivi par la navigation).
 *
 * @param openNow vrai quand on vient de toucher « Configurer sur le téléphone » ; faux à la reprise de l'accueil, pour ne
 *   pas rouvrir le téléphone sans qu'on l'ait demandé.
 */
@Composable
fun PhoneSetupScreen(
    settings: SeliSettings,
    openNow: Boolean,
    onWatch: () -> Unit,
    openSetup: suspend (Context) -> Opened = PhoneApp::openSetup,
    installedChanges: (Context) -> Flow<Boolean> = PhoneApp::installedChanges,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var sent by rememberSaveable { mutableStateOf<Opened?>(null) }
    var opening by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var started by rememberSaveable { mutableStateOf(false) }
    suspend fun open() {
        if (opening) return
        opening = true
        val result = openSetup(context)
        opening = false
        sent = result
        dialog = result != Opened.FAILED
    }
    LaunchedEffect(Unit) {
        if (openNow && !started) {
            started = true
            open()
        }
        var before: Boolean? = null
        installedChanges(context).collect { installed ->
            // Appli installée pendant l'attente : la configuration s'ouvre, sans revenir à la montre.
            if (installed && (before == false || sent == Opened.PLAY)) open()
            if (sent == null) sent = if (installed) Opened.SETUP else Opened.PLAY
            before = installed
        }
    }
    OpenedOnPhone(dialog) { dialog = false }
    val city = settings.place?.name
    PhoneWaitContent(
        notes = listOfNotNull(
            stringResource(if (sent == Opened.PLAY) R.string.phone_wait_play else R.string.phone_wait_setup),
            city?.let { stringResource(R.string.phone_wait_city, it) },
        ),
        failed = sent == Opened.FAILED,
        action = stringResource(R.string.phone_on_watch),
        onAction = onWatch,
        onResend = { scope.launch { open() } },
    )
}
