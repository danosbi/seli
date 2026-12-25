package tech.bagaly.seli.phone

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.concurrent.futures.await
import androidx.wear.remote.interactions.RemoteActivityHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tech.bagaly.seli.core.day.AwayRule
import tech.bagaly.seli.core.sync.SyncPaths
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.ui.Awake
import tech.bagaly.seli.phone.ui.FacesScreen
import tech.bagaly.seli.phone.ui.HelpScreen
import tech.bagaly.seli.phone.ui.HomeScreen
import tech.bagaly.seli.phone.ui.KeepScreenOn
import tech.bagaly.seli.phone.ui.MosqueScreen
import tech.bagaly.seli.phone.ui.QiblaScreen
import tech.bagaly.seli.phone.ui.SettingsScreen
import tech.bagaly.seli.phone.ui.SetupScreen
import tech.bagaly.seli.phone.ui.TimetableContent
import tech.bagaly.seli.phone.ui.UserTouches
import tech.bagaly.seli.phone.ui.theme.PhoneTheme
import tech.bagaly.seli.phone.ui.theme.SeliColors

/** Appli compagnon : un seul écran à cinq onglets (maquettes du 12/12, Qibla ajoutée le 13/12). */
open class PhoneActivity : ComponentActivity() {
    private val vm: PhoneViewModel by viewModels()

    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(base.withAppLocale())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) followLink(intent)
        setContent { PhoneTheme { PhoneApp(this, vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        followLink(intent)
    }

    /** « Configurer sur le téléphone », touché sur la montre : la page de configuration, directement (16/12). */
    private fun followLink(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data == Uri.parse(SyncPaths.SETUP_LINK)) vm.openSetup()
    }

    /** Touchers : repoussent la limite de l'écran allumé ([KeepScreenOn]). */
    override fun onUserInteraction() {
        super.onUserInteraction()
        UserTouches.count.intValue++
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }
}

private enum class Tab(val label: Int, val icon: Int) {
    HOME(R.string.tab_home, R.drawable.ic_nav_home),
    MOSQUE(R.string.tab_mosque, R.drawable.ic_nav_mosque),
    // Qibla sur le téléphone (décision de Daouda du 13/12).
    QIBLA(R.string.qibla_title, R.drawable.ic_compass),
    SETTINGS(R.string.settings_title, R.drawable.ic_nav_settings),
    HELP(R.string.help_title, R.drawable.ic_nav_help),
}

/** Durée de « Enregistré ». */
private const val SAVED_MS = 1_500L

/** Fiches Play ouvertes sur la montre (appli Seli, cadran). */
private const val PLAY_APP = "market://details?id=tech.bagaly.seli"
private const val PLAY_FACE = "market://details?id=tech.bagaly.watchface.seli"

@Composable
private fun PhoneApp(activity: ComponentActivity, vm: PhoneViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    // La liste de nos cadrans, par-dessus l'onglet qui l'a ouverte (Réglages ou Aide).
    var showFaces by rememberSaveable { mutableStateOf(false) }
    // Longue absence : retour à l'accueil, sauf sur l'onglet de la mosquée, où une saisie est peut-être en cours.
    var leftAt by rememberSaveable { mutableLongStateOf(0L) }
    LifecycleStartEffect(Unit) {
        if (leftAt > 0 && AwayRule.home(SystemClock.elapsedRealtime() - leftAt)) {
            showFaces = false
            if (tab != Tab.MOSQUE) tab = Tab.HOME
        }
        leftAt = 0
        onStopOrDispose { leftAt = SystemClock.elapsedRealtime() }
    }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    // Écran allumé (audit du 16/12) : configuration et calendrier recopié d'une affiche, Qibla ; réglages et aide, pour choisir et lire.
    KeepScreenOn(
        activity,
        when {
            vm.setup == PhoneViewModel.Setup.RUNNING || tab == Tab.MOSQUE || tab == Tab.QIBLA -> Awake.LONG
            tab == Tab.SETTINGS || tab == Tab.HELP -> Awake.SHORT
            else -> null
        },
    )
    val view = LocalView.current

    /** « Enregistré » brièvement, avec une vibration légère, une fois que la montre a pris le réglage (comme sur la montre). */
    fun saved() {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
        scope.launch { withTimeoutOrNull(SAVED_MS) { snackbar.showSnackbar(res.getString(R.string.saved)) } }
    }
    val canSend = vm.status == LinkStatus.CONNECTED && vm.watch != null
    val settings = vm.watch?.settings
    // Chaque onglet garde son état (défilement, saisies) quand on passe à un autre (revue du 12/12).
    val tabs = rememberSaveableStateHolder()
    var opening by remember { mutableStateOf(false) }
    // Un seul assistant : chacun crée son propre fil, jamais arrêté (revue du 12/12).
    val helper = remember(context) { RemoteActivityHelper(context) }

    /** Ouvre une fiche Play sur la montre reliée ; un message dit de regarder la montre. Un toucher à la fois. */
    fun openOnWatch(uri: String, onlyWithoutSeli: Boolean) {
        if (opening) return
        opening = true
        scope.launch {
            val intent = Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE).setData(Uri.parse(uri))
            // null : toutes les montres reliées.
            val nodes: List<String?> = if (onlyWithoutSeli) vm.watchesWithoutSeli().ifEmpty { listOf(null) } else listOf(null)
            // Chaque montre sans Seli reçoit la fiche (any s'arrêtait à la première).
            val ok = nodes.map { node -> runCatching { helper.startRemoteActivity(intent, node).await() }.isSuccess }.any { it }
            opening = false
            snackbar.showSnackbar(res.getString(if (ok) R.string.look_at_watch else R.string.error_not_sent))
        }
    }

    vm.error?.let { res ->
        val message = stringResource(res)
        LaunchedEffect(res) {
            snackbar.showSnackbar(message)
            vm.dismissError()
        }
    }

    Scaffold(
        containerColor = SeliColors.Night,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            // Pendant la configuration, rien d'autre à faire : pas d'onglets.
            if (vm.setup == PhoneViewModel.Setup.OFF) NavigationBar(containerColor = SeliColors.NavBar) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = {
                            showFaces = false
                            tab = t
                        },
                        icon = { Icon(painterResource(t.icon), contentDescription = null) },
                        label = { Text(stringResource(t.label)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SeliColors.GoldLight,
                            selectedTextColor = SeliColors.GoldLight,
                            indicatorColor = SeliColors.NightLine,
                            unselectedIconColor = SeliColors.Gray,
                            unselectedTextColor = SeliColors.Gray,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (vm.setup != PhoneViewModel.Setup.OFF) SetupScreen(
                vm.setup, vm.status, vm.watch, vm.sending,
                update = { vm.update(it) },
                onFinish = vm::finishSetup,
                onLeave = {
                    tab = Tab.HOME
                    vm.leaveSetup()
                },
                onInstall = { openOnWatch(PLAY_APP, onlyWithoutSeli = true) },
            ) {
                if (settings != null) TimetableContent(settings, canSend, vm.sending, send = { t, done -> vm.sendTimetable(t, done) }, apply = vm::update)
            } else if (showFaces) FacesScreen(
                onNoPlayStore = { scope.launch { snackbar.showSnackbar(res.getString(R.string.faces_no_play_store)) } },
                onClose = { showFaces = false },
            ) else tabs.SaveableStateProvider(tab.name) { when (tab) {
                Tab.HOME -> HomeScreen(vm.status, vm.watch, onMosque = { tab = Tab.MOSQUE }, onInstall = { openOnWatch(PLAY_APP, onlyWithoutSeli = true) })
                Tab.MOSQUE -> MosqueScreen(settings, canSend, vm.sending, vm::update) {
                    if (settings != null) TimetableContent(settings, canSend, vm.sending, send = { t, done -> vm.sendTimetable(t, done) }, apply = vm::update)
                }
                Tab.QIBLA -> QiblaScreen(settings?.place)
                Tab.SETTINGS -> SettingsScreen(settings, canSend, confirm = { vm.update(it, ::saved) }, openFaces = { showFaces = true }) { vm.update(it) }
                Tab.HELP -> HelpScreen(vm.status == LinkStatus.CONNECTED || vm.status == LinkStatus.NOT_INSTALLED, openFaces = { showFaces = true }) { openOnWatch(PLAY_FACE, onlyWithoutSeli = false) }
            } }
        }
    }
}
