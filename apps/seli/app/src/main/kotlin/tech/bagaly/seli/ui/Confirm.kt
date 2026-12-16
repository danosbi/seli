package tech.bagaly.seli.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ConfirmationDialogDefaults
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.SuccessConfirmationDialog
import androidx.wear.compose.material3.confirmationDialogCurvedText
import tech.bagaly.seli.R

/*
 * Validation d'un réglage (test interne 1.0.3 sur la Pixel Watch 3, demande du 16/12) : un bouton rond « coche » en bas
 * des écrans où l'on change une valeur, puis « Enregistré » une seconde, avec une vibration légère, et retour.
 *
 * Fichier autonome, à recopier tel quel dans Stade et Temps visible (avec ic_check.xml et les chaînes « confirm » et
 * « saved ») : rien ici ne dépend des réglages de Seli.
 */

/** Durée de « Enregistré » ; Android l'allonge tout seul quand l'utilisateur a demandé plus de temps pour lire. */
internal const val SAVED_MS = 1_000L

/** Place prise en bas de l'écran par le bouton de validation d'une liste ([ListScreen]). */
internal val ConfirmRoom = 56.dp

/** Bouton rond « coche », lu « Valider » par TalkBack. */
@Composable
fun ConfirmButton(onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val label = stringResource(R.string.confirm)
    FilledIconButton(onClick = onClick, modifier = modifier.size(size).semantics { contentDescription = label }) {
        Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(size / 2))
    }
}

/** « Enregistré » en cours ou non ; [show] une seule fois par validation (un double toucher ne revient pas deux fois). */
@Stable
class SavedConfirmation internal constructor() {
    internal var visible by mutableStateOf(false)

    fun show() {
        visible = true
    }
}

/**
 * Confirmation brève (coche, « Enregistré », vibration légère du système), puis [onDone] (le retour en arrière). Le
 * réglage est déjà enregistré à ce moment : un balayage pendant la confirmation ne perd rien.
 */
@Composable
fun rememberSavedConfirmation(onDone: () -> Unit): SavedConfirmation {
    val state = remember { SavedConfirmation() }
    val done by rememberUpdatedState(onDone)
    val text = stringResource(R.string.saved)
    val style = ConfirmationDialogDefaults.curvedTextStyle
    SuccessConfirmationDialog(
        visible = state.visible,
        onDismissRequest = {
            if (state.visible) {
                state.visible = false
                done()
            }
        },
        curvedText = { confirmationDialogCurvedText(text, style) },
        durationMillis = SAVED_MS,
    )
    return state
}
