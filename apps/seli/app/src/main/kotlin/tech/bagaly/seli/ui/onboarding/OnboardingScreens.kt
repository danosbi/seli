package tech.bagaly.seli.ui.onboarding

import android.Manifest
import android.app.RemoteInput
import android.content.Intent
import android.view.inputmethod.EditorInfo
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import androidx.wear.input.wearableExtender
import tech.bagaly.seli.R
import tech.bagaly.seli.surfaces.FaceLink
import tech.bagaly.seli.ui.today.faceHelp
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.City
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note
import java.util.Locale
import tech.bagaly.seli.ui.spokenAs

internal const val SEARCH_KEY = "seli_city_query"

/**
 * Texte renvoyé par la saisie du système (clavier ou voix) ; null si l'utilisateur annule ou n'envoie rien.
 * Testé (CitySearchInputTest), y compris sur l'image Wear OS 7 (01/12/2026).
 */
internal fun searchText(data: Intent?): String? =
    data?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(SEARCH_KEY)?.toString()?.trim()?.takeIf { it.isNotEmpty() }

/**
 * Écran 1 : bienvenue (une phrase) + lieu. Avec un téléphone Android relié, un troisième choix : tout configurer là-bas
 * (16/12). Il arrive en dernier, une à trois secondes après l'ouverture : il ne déplace pas les deux autres.
 */
@Composable
fun WelcomeScreen(
    vm: OnboardingViewModel,
    onLocate: () -> Unit,
    onCity: () -> Unit,
    onPhone: () -> Unit = {},
    phone: tech.bagaly.seli.core.sync.PhoneAppRule.Display? =
        tech.bagaly.seli.ui.rememberPhoneAppDisplay(tech.bagaly.seli.core.sync.PhoneAppRule.Place.SETUP),
) {
    var asking by remember { mutableStateOf(false) } // une seule demande à la fois, voir [RemindersScreen]
    LaunchedEffect(Unit) { vm.preloadCities() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        asking = false
        if (granted) onLocate() else {
            vm.permissionDenied()
            onCity()
        }
    }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge) } }
        item { Note(stringResource(R.string.onb_welcome)) }
        item {
            Button(
                onClick = {
                    if (!asking) {
                        asking = true
                        permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_use_location)) },
                secondaryLabel = { Text(stringResource(R.string.onb_use_location_detail), maxLines = Int.MAX_VALUE) },
            )
        }
        item {
            FilledTonalButton(
                onClick = onCity,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_choose_city)) },
                secondaryLabel = { Text(stringResource(R.string.onb_choose_city_detail)) },
            )
        }
        if (phone == tech.bagaly.seli.core.sync.PhoneAppRule.Display.PROPOSE) item {
            FilledTonalButton(
                onClick = onPhone,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.phone_setup), maxLines = Int.MAX_VALUE) },
                secondaryLabel = { Text(stringResource(R.string.phone_setup_detail), maxLines = Int.MAX_VALUE) },
            )
        }
    }
}

/** Recherche de la position ; en cas d'échec, bascule vers le choix d'une ville sans bloquer. */
@Composable
fun LocatingScreen(
    vm: OnboardingViewModel,
    onFound: () -> Unit,
    onFallback: () -> Unit,
    /**
     * Accueil : la ville trouvée est montrée avant la suite, « Continuer » ou « Choisir une autre ville » (demande de
     * Daouda du 12/12 : on passait directement à la méthode sans voir la ville). Aussi dans Réglages › Lieu depuis le
     * 12/12 au soir (même demande : la position trouvée est toujours montrée avant de revenir).
     */
    found: tech.bagaly.seli.core.geo.Place? = null,
    confirm: Boolean = false,
) {
    var located by remember { mutableStateOf(false) }
    fun search() = vm.locate { if (confirm) located = true else onFound() }
    LaunchedEffect(Unit) { search() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.cancelLocate() } }
    // L'écran reste allumé pendant la recherche, dans l'accueil comme dans Réglages › Lieu (navigation, [tech.bagaly.seli.ui.KeepScreenOn]).
    if (located) {
        LocationFoundScreen(found, onContinue = onFound, onOtherCity = onFallback)
        return
    }
    ListScreen {
        val problem = when (vm.locateState) {
            OnboardingViewModel.LocateState.FAILED -> R.string.onb_location_failed
            // Localisation coupée (recette du 04/12, point 2 : rien ne se passait, aucun message).
            OnboardingViewModel.LocateState.DISABLED -> R.string.onb_location_disabled
            OnboardingViewModel.LocateState.DENIED -> R.string.onb_location_denied
            else -> null
        }
        // La même ligne passe de « Recherche… » au message d'échec : TalkBack l'annonce (BC103).
        if (problem == null) item { CircularProgressIndicator() }
        item(key = "status") {
            Note(stringResource(problem ?: R.string.onb_locating), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (problem != null) {
            item {
                Button(onClick = onFallback, modifier = Modifier.fillMaxWidth(), label = {
                    Text(stringResource(R.string.onb_choose_city))
                })
            }
            // Localisation rallumée, ou téléphone rapproché : relancer sans revenir en arrière.
            if (vm.locateState != OnboardingViewModel.LocateState.DENIED) item {
                FilledTonalButton(onClick = ::search, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.onb_retry)) })
            }
        } else {
            // La recherche peut durer 20 s sans téléphone : une issue tout de suite (revue du 02/12).
            item {
                FilledTonalButton(onClick = onFallback, modifier = Modifier.fillMaxWidth(), label = {
                    Text(stringResource(R.string.onb_choose_city))
                })
            }
        }
    }
}

/** « Position trouvée » : la ville et son pays, puis « Continuer » ou « Choisir une autre ville ». */
@Composable
internal fun LocationFoundScreen(place: tech.bagaly.seli.core.geo.Place?, onContinue: () -> Unit, onOtherCity: () -> Unit) {
    val french = Labels(LocalContext.current).isFrench
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.onb_location_found), textAlign = TextAlign.Center) } }
        // TalkBack annonce la ville dès qu'elle remplace « Recherche de la position… ».
        val name = place?.name
        if (name != null) {
            item {
                Text(
                    name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        val country = place?.countryCode?.let { countryName(it, french) }
        if (country != null) item { Note(country) }
        if (name == null) {
            // Pas de ville connue autour (en mer, dans le désert) : on le dit, et le choix d'une ville passe en premier
            // (demande de Daouda du 12/12 : montrer ce qui a été trouvé, sinon proposer de choisir à la main).
            item { Note(stringResource(R.string.onb_location_no_city), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            item {
                Button(onClick = onOtherCity, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.onb_choose_city)) })
            }
            item {
                FilledTonalButton(onClick = onContinue, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.onb_keep_position)) })
            }
        } else {
            item {
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.onb_continue)) })
            }
            item {
                FilledTonalButton(onClick = onOtherCity, modifier = Modifier.fillMaxWidth(), label = {
                    Text(stringResource(R.string.onb_other_city))
                })
            }
        }
    }
}

/**
 * Choix d'une ville : saisie au clavier ou à la voix (RemoteInput), liste hors ligne GeoNames. Accueil : toucher une ville
 * passe à la suite. Réglages ([onDone]) : la ville touchée est cochée et enregistrée, la coche confirme et revient (16/12).
 */
@Composable
fun CityScreen(
    vm: OnboardingViewModel,
    onChosen: () -> Unit,
    /** Dans les réglages : le lieu en cours, coché dans les résultats. */
    current: tech.bagaly.seli.core.geo.Place? = null,
    onDone: (() -> Unit)? = null,
) {
    val saved = tech.bagaly.seli.ui.rememberSavedConfirmation { onDone?.invoke() }
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val label = stringResource(R.string.onb_city_search)
    LaunchedEffect(Unit) { vm.preloadCities() }
    val input = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        searchText(result.data)?.let(vm::search)
    }
    fun launchSearch() {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        val remoteInput = RemoteInput.Builder(SEARCH_KEY)
            .setLabel(label)
            .wearableExtender {
                setEmojisAllowed(false)
                setInputActionType(EditorInfo.IME_ACTION_SEARCH)
            }
            .build()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
        input.launch(intent)
    }

    // Après une recherche, le premier résultat vient au centre de l'écran : sinon il reste caché sous le bouton
    // « Nouvelle recherche » et l'on croit que rien n'a été trouvé (revue du 01/12, BC15).
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    val denied = vm.locateState == OnboardingViewModel.LocateState.DENIED
    LaunchedEffect(vm.results) {
        if (vm.results.isNotEmpty()) state.animateScrollToItem(firstResultIndex(denied))
    }
    // Rien à valider tant qu'aucune ville n'est affichée.
    ListScreen(state = state, onConfirm = if (onDone != null && vm.results.isNotEmpty()) saved::show else null) {
        item { ListHeader { Text(stringResource(R.string.onb_city_title)) } }
        if (denied) {
            item { Note(stringResource(R.string.onb_location_denied)) }
        }
        item {
            Button(
                onClick = ::launchSearch,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(stringResource(if (vm.query == null) R.string.onb_city_search else R.string.onb_city_search_again))
                },
            )
        }
        if (vm.searching) item { CircularProgressIndicator() }
        val q = vm.query
        if (!vm.searching && q != null && vm.results.isEmpty()) {
            item { Note(stringResource(R.string.onb_city_no_result, q)) }
        }
        vm.results.forEach { city ->
            // Homonymes d'un même pays (Springfield, Badr…) : la région les distingue (BC6).
            val where = listOfNotNull(city.region, countryName(city, labels.isFrench)).joinToString(" · ")
            item {
                if (onDone != null) {
                    RadioButton(
                        selected = current?.latitude == city.latitude && current.longitude == city.longitude,
                        onSelect = { vm.chooseCity(city, onChosen) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(city.displayName(labels.isFrench)) },
                        secondaryLabel = { Text(where) },
                    )
                } else {
                    FilledTonalButton(
                        onClick = { vm.chooseCity(city, onChosen) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(city.displayName(labels.isFrench)) },
                        secondaryLabel = { Text(where) },
                    )
                }
            }
        }
    }
}

/** Place du premier résultat dans la liste : titre, note de refus éventuelle, bouton de recherche. */
internal fun firstResultIndex(deniedNote: Boolean): Int = if (deniedNote) 3 else 2

// Locale.Builder : disponible dès l'API 21 (Locale.of n'existe qu'à partir de l'API 36).
private fun countryName(city: City, french: Boolean): String? = countryName(city.countryCode, french)

private fun countryName(code: String, french: Boolean): String? = runCatching {
    Locale.Builder().setRegion(code).build().getDisplayCountry(if (french) Locale.FRENCH else Locale.ENGLISH)
}.getOrNull()?.takeIf { it.isNotBlank() }

/**
 * Méthode : « Quelle méthode suit votre mosquée ? ». Suggestion selon le pays en tête ; en France,
 * 12°, 15° et 18° côte à côte avec le Fajr et l'Icha du jour, sans présélection (cahier 4.3).
 */
@Composable
fun MethodScreen(
    vm: OnboardingViewModel,
    settings: SeliSettings,
    onChosen: () -> Unit,
    includeCustom: Boolean = false,
    /** Dans les réglages : la méthode en cours, cochée (revue du 01/12, BC16) ; null pendant l'onboarding. */
    current: Method? = null,
    /** Dans les réglages : la coche confirme et revient (16/12) ; null pendant l'accueil, où toucher passe à la suite. */
    onDone: (() -> Unit)? = null,
) {
    val saved = tech.bagaly.seli.ui.rememberSavedConfirmation { onDone?.invoke() }
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val suggestion = remember(settings.place?.countryCode) { vm.suggestion(settings) }
    // La méthode en cours est toujours visible, même si elle est rangée dans « Autres méthodes ».
    val currentHidden = current != null && current !in listOfNotNull(suggestion.suggested) + suggestion.alternatives
    var showAll by remember { mutableStateOf(currentHidden) }

    @Composable
    fun MethodButton(method: Method, highlighted: Boolean) {
        val times = vm.fajrIsha(settings, method)
        // Avertissement d'abord, puis angles et horaires du jour : rien ne doit être coupé (revue du 02/12).
        val detail = buildString {
            if (!method.verified) append(stringResource(R.string.onb_method_unverified)).append("\n")
            append(labels.methodDetail(method, settings.calc.customFajrAngle, settings.calc.customIshaAngle))
            if (times != null) append("\n").append(stringResource(R.string.method_today_times, times.first, times.second))
        }
        val onClick = { vm.chooseMethod(method, onChosen) }
        val label: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = { Text(labels.methodName(method)) }
        val spoken = Modifier.spokenAs(detail, labels.spokenText(detail))
        val secondary: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = { Text(detail, modifier = spoken, maxLines = Int.MAX_VALUE) }
        if (current != null) {
            RadioButton(
                selected = method == current,
                onSelect = onClick,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(labels.methodName(method)) },
                secondaryLabel = { Text(detail, modifier = spoken, maxLines = Int.MAX_VALUE) },
            )
        } else if (highlighted) {
            Button(onClick = onClick, modifier = Modifier.fillMaxWidth(), label = label, secondaryLabel = secondary)
        } else {
            FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), label = label, secondaryLabel = secondary)
        }
    }

    ListScreen(onConfirm = onDone?.let { saved::show }) {
        item {
            ListHeader {
                Text(stringResource(R.string.onb_method_title), textAlign = TextAlign.Center)
            }
        }
        item { Note(stringResource(R.string.onb_method_explain)) }
        val first = listOfNotNull(suggestion.suggested) + suggestion.alternatives
        if (suggestion.suggested != null) {
            item { Note(stringResource(R.string.onb_method_suggested)) }
        }
        first.forEach { m ->
            item { MethodButton(m, highlighted = m == suggestion.suggested || suggestion.sideBySide) }
        }
        // « Personnalisée » (angles au choix) n'est proposée que dans les réglages.
        val rest = suggestion.ordered.filter { it !in first && (includeCustom || it != Method.CUSTOM) }
        if (showAll) {
            item { ListHeader { Text(stringResource(R.string.onb_method_others)) } }
            rest.forEach { m -> item { MethodButton(m, highlighted = false) } }
        } else {
            item {
                // Un vrai bouton à bordure : avec les couleurs « outlined » sur un bouton plein, il n'avait ni fond ni
                // bordure et ressemblait à un titre (revue du 02/12).
                androidx.wear.compose.material3.OutlinedButton(
                    onClick = { showAll = true },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.onb_method_others)) },
                )
            }
        }
        item { Note(stringResource(R.string.onb_method_adjust_hint)) }
    }
}

/** Asr : Standard (malékite, chafiite, hanbalite) / Hanafite. */
@Composable
fun AsrScreen(vm: OnboardingViewModel, onChosen: () -> Unit) {
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.onb_asr_title)) } }
        item {
            Button(
                onClick = { vm.chooseAsr(AsrSchool.STANDARD, onChosen) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.asr_standard)) },
                secondaryLabel = { Text(stringResource(R.string.asr_standard_detail), maxLines = Int.MAX_VALUE) },
            )
        }
        item {
            FilledTonalButton(
                onClick = { vm.chooseAsr(AsrSchool.HANAFI, onChosen) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.asr_hanafi)) },
            )
        }
    }
}

/** Rappels : activés par défaut, désactivables ; permission de notification (Android 13+). */
@Composable
fun RemindersScreen(vm: OnboardingViewModel, settings: SeliSettings, onNext: () -> Unit) {
    // Android n'accepte qu'une demande à la fois et répond « refusé » à la seconde : un double toucher coupait les rappels
    // alors qu'on allait accepter (revue du 11/12).
    var asking by remember { mutableStateOf(false) }
    var unanswered by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        asking = false
        // Ni accepté ni refusé : la montre s'est endormie sur la fenêtre du système (10 s, Pixel Watch 3, 16/12), et les
        // rappels étaient coupés sans un mot. On reste ici, « Continuer » redemande ; une seule fois, car un refus
        // définitif répond de la même façon.
        val refused = activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
        if (!granted && !refused && !unanswered) {
            unanswered = true
            return@rememberLauncherForActivityResult
        }
        if (!granted) vm.setReminders(false)
        onNext()
    }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.onb_reminders_title)) } }
        item {
            SwitchButton(
                checked = settings.remindersEnabled,
                onCheckedChange = vm::setReminders,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_reminders_switch), maxLines = Int.MAX_VALUE) },
            )
        }
        item { Note(stringResource(R.string.onb_reminders_detail)) }
        // Vibration forte dès l'accueil (Daouda, 09/12) : un réglage qu'on ne va pas chercher ensuite. La montre la
        // fait sentir tout de suite. L'heure exacte suit, sur l'étape d'après la permission de notification.
        if (settings.remindersEnabled) item {
            val context = LocalContext.current
            tech.bagaly.seli.ui.SwitchRow(
                stringResource(R.string.reminders_strong),
                settings.strongVibration,
                { on ->
                    vm.setStrongVibration(on)
                    tech.bagaly.seli.reminders.Reminders.preview(context, strong = on)
                },
                detail = stringResource(R.string.reminders_strong_detail),
            )
        }
        item {
            Button(
                onClick = {
                    // La question de la veille (active par défaut) passe aussi par une notification : demander la
                    // permission même si les rappels sont coupés (revue du 01/12, BC14).
                    if (!settings.remindersEnabled && !settings.eveQuestion) {
                        onNext()
                    } else if (!asking) {
                        asking = true
                        notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_continue)) },
            )
        }
    }
}

/**
 * Heure exacte des rappels (BC97, décision du 08/12) : une étape à part, juste après la permission de notification,
 * quand les rappels sont actifs et que l'heure exacte manque (refusée par défaut depuis Android 14, aucune fenêtre
 * système possible : c'est un accès spécial, un interrupteur dans les réglages). « Autoriser » ouvre cet interrupteur ;
 * au retour, l'étape se ferme d'elle-même si l'heure exacte est accordée.
 */
@Composable
fun ExactAlarmScreen(onNext: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        granted = tech.bagaly.seli.reminders.Reminders.canScheduleExact(context)
        onPauseOrDispose { }
    }
    // Changer d'écran après la reprise, pas pendant : naviguer dans le rappel de reprise modifiait la pile de la
    // navigation pendant qu'elle la parcourait (ConcurrentModificationException au retour des réglages, 5566, 08/12).
    LaunchedEffect(granted) {
        if (granted && !gone) {
            gone = true
            onNext()
        }
    }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.onb_exact_title)) } }
        item { Note(stringResource(R.string.onb_exact_text)) }
        item {
            Button(
                onClick = { tech.bagaly.seli.ui.settings.openExactAlarmSettings(context) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_exact_allow)) },
            )
        }
        item {
            FilledTonalButton(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_exact_later)) },
            )
        }
        item { Note(stringResource(R.string.onb_exact_later_note)) }
    }
}

/** L'étape « heure exacte » est utile : rappels actifs, notifications accordées, heure exacte pas encore accordée. */
internal fun needsExactStep(context: android.content.Context, remindersEnabled: Boolean): Boolean =
    remindersEnabled &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
        !tech.bagaly.seli.reminders.Reminders.canScheduleExact(context)

/** Terminé : comment ajouter la complication au cadran. L'heure exacte a son étape à part ([ExactAlarmScreen]). */
@Composable
/**
 * @param onFinished reçoit vrai s'il faut ensuite proposer l'appli du téléphone (dernière page de l'accueil, règle du
 *   14/12) ; faux si les conditions ne sont pas réunies ou pas encore connues.
 */
fun DoneScreen(vm: OnboardingViewModel, settings: SeliSettings, onJumuah: () -> Unit, onFinished: (Boolean) -> Unit) {
    val context = LocalContext.current
    val labels = remember(context) { Labels(context) }
    val faceInstalled = remember { FaceLink.needsHelp(context) }
    val faceBefore = remember { FaceLink.faceBeforeApp(context) }
    val phone = tech.bagaly.seli.ui.rememberPhoneAppDisplay(tech.bagaly.seli.core.sync.PhoneAppRule.Place.ONBOARDING)
    // « C'est prêt » doit être vrai tout de suite : quitter ici pour suivre la consigne (appui long sur le cadran), sans
    // toucher « Terminé », laissait « Régler » sur le cadran et aucun rappel (revue du 11/12).
    LaunchedEffect(Unit) { vm.finish {} }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.onb_done_title)) } }
        // Cadran Seli déjà installé mais pas relié : ce conseil d'abord, à la place de la consigne générale.
        if (faceInstalled) {
            faceHelp(faceBefore, FaceLink.canOpenPicker(context)) { FaceLink.openPicker(context) }
        } else {
            item { Note(stringResource(R.string.onb_done_complication)) }
        }
        // Heure de la Joumou'a : proposée, jamais imposée (décision du 11/12) ; sans y toucher, celle du Dhohr.
        item {
            tech.bagaly.seli.ui.SettingRow(stringResource(R.string.prayer_jumuah), labels.jumuah(settings), maxLines = Int.MAX_VALUE, onClick = onJumuah)
        }
        item {
            Button(
                onClick = { vm.finish { onFinished(phone == tech.bagaly.seli.core.sync.PhoneAppRule.Display.PROPOSE) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onb_done_button)) },
            )
        }
    }
}
