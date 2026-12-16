package tech.bagaly.seli.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.concurrent.futures.await
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OpenOnPhoneDialog
import androidx.wear.compose.material3.OpenOnPhoneDialogDefaults
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.openOnPhoneDialogCurvedText
import androidx.wear.phone.interactions.PhoneTypeHelper
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tech.bagaly.seli.R
import tech.bagaly.seli.core.sync.PhoneAppRule
import tech.bagaly.seli.core.sync.SyncPaths

/**
 * Proposer l'appli du téléphone (règle commune du 14/12, [PhoneAppRule]) : fin de l'accueil, ligne de l'écran du jour
 * juste avant Réglages, et Réglages. Proposer, jamais insister : ni notification, ni fenêtre qui s'ouvre d'elle-même.
 */
object PhoneApp {

    private const val PLAY = "https://play.google.com/store/apps/details?id=tech.bagaly.seli"

    /** Réglage local de la montre, jamais synchronisé avec le téléphone. */
    private const val PREFS = "phone_app"
    private const val DECLINED = "phone_app_declined"

    /** 3 s au plus pour chaque question au système : au-delà, on ne propose rien. */
    private const val TIMEOUT_MS = 3_000L

    /** Ouverture d'une page sur le téléphone : au-delà, « Le téléphone n'a pas répondu ». */
    private const val OPEN_TIMEOUT_MS = 10_000L

    suspend fun phoneType(context: Context): PhoneAppRule.PhoneType {
        val type = withContext(Dispatchers.IO) {
            withTimeoutOrNull(TIMEOUT_MS) { runCatching { PhoneTypeHelper.getPhoneDeviceType(context) }.getOrNull() }
        }
        return when (type) {
            // Une montre seule (émulateur sans téléphone, essai du 14/12) se dit aussi « Android » : il faut en plus un
            // téléphone relié en ce moment, sinon c'est « pas de téléphone ».
            PhoneTypeHelper.DEVICE_TYPE_ANDROID -> when (connectedPhones(context)) {
                null -> PhoneAppRule.PhoneType.UNKNOWN
                0 -> PhoneAppRule.PhoneType.NONE
                else -> PhoneAppRule.PhoneType.ANDROID
            }
            PhoneTypeHelper.DEVICE_TYPE_IOS -> PhoneAppRule.PhoneType.IPHONE
            else -> PhoneAppRule.PhoneType.UNKNOWN
        }
    }

    /** Nombre d'appareils reliés à la montre en ce moment ; null sans réponse en 3 s. */
    private suspend fun connectedPhones(context: Context): Int? = withTimeoutOrNull(TIMEOUT_MS) {
        runCatching { Wearable.getNodeClient(context).connectedNodes.await().size }.getOrNull()
    }

    /** Appli trouvée sur le téléphone (capacité [SyncPaths.CAPABILITY_PHONE]) ; null sans réponse en 3 s. */
    suspend fun installed(context: Context): Boolean? = withTimeoutOrNull(TIMEOUT_MS) {
        runCatching {
            // FILTER_ALL : téléphone connu même s'il est hors de portée en ce moment.
            Wearable.getCapabilityClient(context).getCapability(SyncPaths.CAPABILITY_PHONE, CapabilityClient.FILTER_ALL).await().nodes
        }.getOrNull()?.isNotEmpty()
    }

    fun declined(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DECLINED, false)

    fun decline(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(DECLINED, true) }
    }

    suspend fun display(context: Context, place: PhoneAppRule.Place): PhoneAppRule.Display {
        val type = phoneType(context)
        // Pas un Android : inutile d'interroger le téléphone.
        if (type != PhoneAppRule.PhoneType.ANDROID) return PhoneAppRule.Display.NOTHING
        return PhoneAppRule.display(place, type, installed(context), withContext(Dispatchers.IO) { declined(context) })
    }

    /** Suit l'installation de l'appli sur le téléphone : l'état actuel, puis chaque changement (16/12). */
    fun installedChanges(context: Context): Flow<Boolean> = callbackFlow {
        val client = Wearable.getCapabilityClient(context)
        val listener = CapabilityClient.OnCapabilityChangedListener { trySend(it.nodes.isNotEmpty()) }
        withTimeoutOrNull(TIMEOUT_MS) { runCatching { client.addListener(listener, SyncPaths.CAPABILITY_PHONE).await() } }
        installed(context)?.let { trySend(it) }
        awaitClose { client.removeListener(listener) }
    }

    /** Ce que le téléphone a ouvert. */
    enum class Opened { SETUP, PLAY, FAILED }

    /**
     * « Configurer sur le téléphone » : la page « Configurer Seli pour votre montre » si l'appli y est, sinon sa fiche Play.
     * Appli du téléphone trop ancienne pour cette page : la fiche Play, où la mettre à jour.
     */
    suspend fun openSetup(context: Context): Opened = when {
        installed(context) == true && open(context, SyncPaths.SETUP_LINK, context.packageName) -> Opened.SETUP
        openPlay(context) -> Opened.PLAY
        else -> Opened.FAILED
    }

    /** Ouvre la fiche Play de Seli sur le téléphone (le plus proche, sinon le premier) ; false s'il n'a pas répondu. */
    // Play nommé : sur un téléphone Honor, « market:// » ouvrait la boutique Honor (essai de Temps visible, 14/12).
    suspend fun openPlay(context: Context): Boolean = open(context, PLAY, "com.android.vending")

    private suspend fun open(context: Context, uri: String, packageName: String): Boolean = withTimeoutOrNull(OPEN_TIMEOUT_MS) {
        runCatching {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: error("aucun téléphone relié")
            val intent = Intent(Intent.ACTION_VIEW, uri.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(packageName)
            RemoteActivityHelper(context).startRemoteActivity(intent, node.id).await()
        }.isSuccess
    } ?: false
}

/**
 * Ce qu'il faut montrer à [place] ; null tant que ce n'est pas su (rien n'est montré). Relu à chaque retour sur
 * l'écran : l'appli a pu être installée sur le téléphone entre-temps.
 */
@Composable
fun rememberPhoneAppDisplay(place: PhoneAppRule.Place): PhoneAppRule.Display? {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var display by remember { mutableStateOf<PhoneAppRule.Display?>(null) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { display = PhoneApp.display(context, place) }
    }
    return display
}

/** Ligne « Appli du téléphone » (écran du jour, Réglages) : « Installée sur le téléphone », ou ouvre la page. */
fun ScalingLazyListScope.phoneAppRow(display: PhoneAppRule.Display?, onOpen: () -> Unit) {
    when (display) {
        PhoneAppRule.Display.PROPOSE -> item {
            FilledTonalButton(
                onClick = onOpen,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.phone_app_title), maxLines = Int.MAX_VALUE) },
            )
        }
        // Un état, pas un bouton : rien à toucher.
        PhoneAppRule.Display.INSTALLED -> item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.phone_app_title), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                Text(
                    stringResource(R.string.phone_app_installed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        else -> Unit
    }
}

/** Ce que l'appli du téléphone apporte : les mêmes avantages aux trois endroits, avant le bouton (règle, section 2). */
private val BENEFITS = listOf(R.string.phone_app_benefit_mosque, R.string.phone_app_benefit_settings, R.string.phone_app_benefit_qibla)

/** Animation « Ouvert sur le téléphone » de Wear OS. */
@Composable
fun OpenedOnPhone(visible: Boolean, onDismiss: () -> Unit) {
    val curved = stringResource(R.string.phone_app_curved)
    val style = OpenOnPhoneDialogDefaults.curvedTextStyle
    OpenOnPhoneDialog(visible = visible, onDismissRequest = onDismiss, curvedText = { openOnPhoneDialogCurvedText(curved, style) })
}

/**
 * « Continuez sur votre téléphone » : l'attente, une fois la page ouverte là-bas (demande du 16/12). Plus de gros bouton
 * « Ouvrir sur le téléphone » : la sortie de cet écran ([action]), et un lien discret pour renvoyer la page.
 */
@Composable
fun PhoneWaitContent(notes: List<String>, failed: Boolean, action: String, onAction: () -> Unit, onResend: () -> Unit) {
    val lines = if (failed) listOf(stringResource(R.string.phone_app_failed)) else notes
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.phone_wait_title), textAlign = TextAlign.Center) } }
        // TalkBack annonce chaque changement (ville reçue, téléphone qui ne répond pas).
        lines.forEach { line -> item { Note(line, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }
        item {
            FilledTonalButton(onClick = onAction, modifier = Modifier.fillMaxWidth(), label = { Text(action, maxLines = Int.MAX_VALUE) })
        }
        item {
            CompactButton(
                onClick = onResend,
                colors = ButtonDefaults.childButtonColors(),
                label = { Text(stringResource(R.string.phone_resend), maxLines = 2, textAlign = TextAlign.Center) },
            )
        }
    }
}

/**
 * Page « Appli du téléphone ». Fin de l'accueil : « Ouvrir sur le téléphone » et « Plus tard » (pas un refus). Écran du
 * jour : « Ouvrir sur le téléphone » et « Ne plus proposer » (définitif). Réglages : « Ouvrir sur le téléphone » seul.
 * Une fois la fiche ouverte : l'attente, qui se ferme toute seule quand l'appli est installée (16/12).
 */
@Composable
fun PhoneAppScreen(
    place: PhoneAppRule.Place,
    onClose: () -> Unit,
    openPlay: suspend (Context) -> Boolean = PhoneApp::openPlay,
    installedChanges: (Context) -> Flow<Boolean> = PhoneApp::installedChanges,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val close by rememberUpdatedState(onClose)
    fun open() {
        if (opening) return
        opening = true
        failed = false
        scope.launch {
            val ok = openPlay(context)
            opening = false
            if (ok) opened = true
            dialog = ok
            failed = !ok
        }
    }
    if (opened) LaunchedEffect(Unit) { if (installedChanges(context).firstOrNull { it } == true) close() }
    OpenedOnPhone(dialog) { dialog = false }
    if (opened) {
        PhoneWaitContent(
            notes = listOf(stringResource(R.string.phone_wait_app)),
            failed = failed,
            action = stringResource(if (place == PhoneAppRule.Place.ONBOARDING) R.string.onb_continue else R.string.onb_done_button),
            onAction = onClose,
            onResend = ::open,
        )
        return
    }
    ListScreen {
        val title = if (place == PhoneAppRule.Place.ONBOARDING) R.string.phone_app_onboarding_title else R.string.phone_app_title
        item { ListHeader { Text(stringResource(title), textAlign = TextAlign.Center) } }
        BENEFITS.forEach { benefit ->
            item {
                Text(
                    "• " + stringResource(benefit),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
        }
        item {
            Button(
                onClick = ::open,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.phone_app_open), maxLines = Int.MAX_VALUE) },
            )
        }
        // L'échec, dit sur la page sans reproche (TalkBack l'annonce).
        if (failed) {
            item(key = "result") {
                Note(stringResource(R.string.phone_app_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        when (place) {
            PhoneAppRule.Place.ONBOARDING -> item {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.phone_app_later), maxLines = Int.MAX_VALUE) },
                )
            }
            PhoneAppRule.Place.HOME -> {
                item {
                    OutlinedButton(
                        onClick = {
                            PhoneApp.decline(context)
                            onClose()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.phone_app_decline), maxLines = Int.MAX_VALUE) },
                    )
                }
                item { Note(stringResource(R.string.phone_app_decline_note)) }
            }
            PhoneAppRule.Place.SETTINGS, PhoneAppRule.Place.MOSQUE, PhoneAppRule.Place.SETUP -> Unit
        }
    }
}
