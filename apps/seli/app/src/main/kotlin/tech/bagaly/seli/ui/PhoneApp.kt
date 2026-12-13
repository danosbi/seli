package tech.bagaly.seli.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.concurrent.futures.await
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.OpenOnPhoneDialog
import androidx.wear.compose.material3.OpenOnPhoneDialogDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.openOnPhoneDialogCurvedText
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import tech.bagaly.seli.R
import tech.bagaly.seli.core.sync.SyncPaths

/**
 * Faire connaître l'appli du téléphone (décision de Daouda du 13/12) : à la fin de l'accueil, dans Réglages et sur
 * « Caler sur ma mosquée ». La montre ouvre la fiche Play sur le téléphone ; rien n'est montré si l'appli y est déjà
 * (capacité [SyncPaths.CAPABILITY_PHONE]) ou si la montre est jumelée à un iPhone (l'appli n'existe que sur Android).
 */
object PhoneApp {
    enum class State {
        /** Pas encore su, ou pas de réponse : rien n'est montré. */
        UNKNOWN,

        /** Appli du téléphone installée. */
        INSTALLED,

        /** Téléphone Android sans l'appli : la proposer. */
        MISSING,

        /** Montre jumelée à un iPhone : rien à proposer. */
        NOT_ANDROID,
    }

    private const val PLAY = "market://details?id=tech.bagaly.seli"

    suspend fun state(context: Context): State {
        // Statut lu tout de suite chez les services Google ; 3 s au plus, comme les autres échanges avec le téléphone.
        val status = withTimeoutOrNull(3_000) {
            runCatching { RemoteActivityHelper(context).availabilityStatus.first() }.getOrNull()
        }
        if (status == RemoteActivityHelper.STATUS_UNAVAILABLE) return State.NOT_ANDROID
        // FILTER_ALL : téléphone connu même s'il est hors de portée en ce moment.
        val nodes = withTimeoutOrNull(3_000) {
            runCatching {
                Wearable.getCapabilityClient(context).getCapability(SyncPaths.CAPABILITY_PHONE, CapabilityClient.FILTER_ALL).await().nodes
            }.getOrNull()
        } ?: return State.UNKNOWN
        return if (nodes.isNotEmpty()) State.INSTALLED else State.MISSING
    }

    /** Ouvre la fiche Play de Seli sur le téléphone ; false si le téléphone n'a pas répondu. */
    suspend fun openPlay(context: Context): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE).setData(Uri.parse(PLAY))
        RemoteActivityHelper(context).startRemoteActivity(intent).await()
    }.isSuccess
}

/** État de l'appli du téléphone, lu une fois à l'ouverture de l'écran. */
@Composable
fun rememberPhoneApp(): PhoneApp.State {
    val context = LocalContext.current
    var state by remember { mutableStateOf(PhoneApp.State.UNKNOWN) }
    LaunchedEffect(Unit) { state = PhoneApp.state(context.applicationContext) }
    return state
}

/**
 * Bouton « Appli du téléphone » : ouvre la fiche Play sur le téléphone, puis l'animation « Voir le téléphone » de Wear
 * OS. Montré seulement si [state] vaut [PhoneApp.State.MISSING].
 */
fun ScalingLazyListScope.phoneAppItems(state: PhoneApp.State, detail: Int = R.string.phone_app_detail) {
    if (state != PhoneApp.State.MISSING) return
    item { PhoneAppButton(detail) }
}

@Composable
private fun PhoneAppButton(detail: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilledTonalButton(
            onClick = {
                if (!opening) {
                    opening = true
                    failed = false
                    scope.launch {
                        val ok = PhoneApp.openPlay(context.applicationContext)
                        opening = false
                        if (ok) opened = true else failed = true
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.phone_app_title), maxLines = Int.MAX_VALUE) },
            secondaryLabel = { Text(stringResource(detail), maxLines = Int.MAX_VALUE) },
        )
        // Téléphone hors de portée, ou services Google qui ne répondent pas.
        if (failed) Note(stringResource(R.string.phone_app_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    val curved = stringResource(R.string.phone_app_opened)
    val style = OpenOnPhoneDialogDefaults.curvedTextStyle
    OpenOnPhoneDialog(
        visible = opened,
        onDismissRequest = { opened = false },
        curvedText = { openOnPhoneDialogCurvedText(curved, style) },
    )
}
