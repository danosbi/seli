package tech.bagaly.seli

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.TimeTextDefaults
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.currentBackStackEntryAsState
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.AwayRule
import tech.bagaly.seli.core.mosque.MosquePlan
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.sync.PhoneAppRule
import tech.bagaly.seli.ui.Awake
import tech.bagaly.seli.ui.KeepScreenOn
import tech.bagaly.seli.ui.PhoneAppScreen
import tech.bagaly.seli.ui.SeliViewModel
import tech.bagaly.seli.ui.UserTouches
import tech.bagaly.seli.ui.about.AboutScreen
import tech.bagaly.seli.ui.mosque.MosqueDateScreen
import tech.bagaly.seli.ui.mosque.MosqueResultScreen
import tech.bagaly.seli.ui.mosque.MosqueScreen
import tech.bagaly.seli.ui.mosque.MosqueTimeScreen
import tech.bagaly.seli.ui.mosque.MosqueViewModel
import tech.bagaly.seli.ui.onboarding.AsrScreen
import tech.bagaly.seli.ui.onboarding.CityScreen
import tech.bagaly.seli.ui.onboarding.DoneScreen
import tech.bagaly.seli.ui.onboarding.ExactAlarmScreen
import tech.bagaly.seli.ui.onboarding.LocatingScreen
import tech.bagaly.seli.ui.onboarding.LocationFoundScreen
import tech.bagaly.seli.ui.onboarding.MethodScreen
import tech.bagaly.seli.ui.onboarding.OnboardingProgress
import tech.bagaly.seli.ui.onboarding.OnboardingStep
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.ui.onboarding.PhoneSetupScreen
import tech.bagaly.seli.ui.onboarding.RemindersScreen
import tech.bagaly.seli.ui.onboarding.WelcomeScreen
import tech.bagaly.seli.ui.onboarding.needsExactStep
import tech.bagaly.seli.ui.qibla.QiblaScreen
import tech.bagaly.seli.ui.ramadan.RamadanCalendarScreen
import tech.bagaly.seli.ui.settings.AdjustScreen
import tech.bagaly.seli.ui.settings.AdjustmentsScreen
import tech.bagaly.seli.ui.settings.AsrSettingScreen
import tech.bagaly.seli.ui.settings.CustomAngleScreen
import tech.bagaly.seli.ui.settings.DigitsScreen
import tech.bagaly.seli.ui.settings.FacesScreen
import tech.bagaly.seli.ui.settings.HighLatitudeScreen
import tech.bagaly.seli.ui.settings.HijriOffsetScreen
import tech.bagaly.seli.ui.settings.ImsakScreen
import tech.bagaly.seli.ui.settings.IntervalScreen
import tech.bagaly.seli.ui.settings.IqamaDelayScreen
import tech.bagaly.seli.ui.settings.IqamaScreen
import tech.bagaly.seli.ui.settings.JumuahReminderScreen
import tech.bagaly.seli.ui.settings.JumuahScreen
import tech.bagaly.seli.ui.settings.JumuahTimeScreen
import tech.bagaly.seli.ui.settings.LanguageScreen
import tech.bagaly.seli.ui.settings.MonthStartScreen
import tech.bagaly.seli.ui.settings.PlaceScreen
import tech.bagaly.seli.ui.settings.ReminderAdvanceScreen
import tech.bagaly.seli.ui.settings.RemindersSettingsScreen
import tech.bagaly.seli.ui.settings.SettingsPage
import tech.bagaly.seli.ui.settings.SettingsScreen
import tech.bagaly.seli.ui.settings.SpecialDaysScreen
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.ui.today.EveScreen
import tech.bagaly.seli.ui.today.FaceHelpScreen
import tech.bagaly.seli.ui.today.TodayScreen
import tech.bagaly.seli.ui.week.WeekScreen

class MainActivity : ComponentActivity() {
    /** Montre dans une langue que Seli n'a pas : dates, chiffres et sens de lecture en français, comme les textes. */
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(base.withAppLocale())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readRequest(intent)
        setContent { SeliTheme { SeliNavigation(this, mosqueAsked, screenAsked) } }
    }

    /** « Ajoutez les horaires du 21 juin » touché : « Caler sur ma mosquée » s'ouvre par-dessus l'écran affiché. */
    private val mosqueAsked = mutableStateOf(false)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        readRequest(intent)
    }

    private fun readRequest(intent: android.content.Intent?) {
        if (intent?.action == ACTION_MOSQUE) mosqueAsked.value = true
        if (BuildConfig.DEBUG) {
            intent?.getStringExtra("ecran")?.let { screenAsked.value = it }
            intent?.getIntExtra("precision", -1)?.let { tech.bagaly.seli.ui.qibla.trialAccuracy = it.takeIf { p -> p >= 0 } }
        }
    }

    /** Version d'essai seulement : écran ouvert par l'outil de captures (tools/emulateur/captures.py). */
    private val screenAsked = mutableStateOf<String?>(null)

    companion object {
        const val ACTION_MOSQUE = "tech.bagaly.seli.action.MOSQUE"
    }

    /** Touchers et boutons : repoussent la limite de l'écran allumé ([KeepScreenOn]). */
    override fun onUserInteraction() {
        super.onUserInteraction()
        UserTouches.count.intValue++
    }

    /**
     * À chaque ouverture : reprogrammer rappels et recalculs. Après un « Forcer l'arrêt », ou si l'heure
     * exacte a été retirée, Android a effacé les réveils sans prévenir l'appli (revue experte du 30/11).
     */
    override fun onStart() {
        super.onStart()
        tech.bagaly.seli.surfaces.SurfaceUpdater.requestAll(this)
    }
}

/**
 * Heure en haut des écrans, en 12 ou 24 h comme les horaires ([Labels.is24Hour]). Celle de Wear Compose suit la langue de
 * l'écran : sur une montre en arabe, Seli en français, elle passait en 24 h à côté de prières en 12 h (revue du 11/12).
 * Relue à chaque retour dans l'appli : lue une seule fois, elle gardait l'ancien format après un passage 12 ↔ 24 h dans
 * les réglages de la montre, jusqu'à la relance de l'appli (recette finale du 11/12).
 */
@Composable
private fun SeliTimeText() {
    val context = LocalContext.current
    var full by remember { mutableStateOf(tech.bagaly.seli.ui.Labels(context).is24Hour()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        full = tech.bagaly.seli.ui.Labels(context).is24Hour()
        onPauseOrDispose { }
    }
    val format = if (full) TimeTextDefaults.TimeFormat24Hours else TimeTextDefaults.TimeFormat12Hours
    key(format) { TimeText(timeSource = TimeTextDefaults.rememberTimeSource(format)) }
}

/** Le jour en cours, au lieu réglé. */
private fun today(s: SeliSettings): java.time.LocalDate = java.time.LocalDate.now(s.place?.zoneId ?: java.time.ZoneId.systemDefault())

private object Routes {
    // Onboarding (J1)
    const val WELCOME = "welcome"
    const val LOCATING = "locating"
    const val LOCATED = "located"
    const val PHONE_SETUP = "phone-setup"
    const val CITY = "city"
    const val METHOD = "method"
    const val ASR = "asr"
    const val REMINDERS = "reminders"
    const val DONE = "done"
    const val EXACT = "exact"
    const val PHONE_APP_ONBOARDING = "phone-app-onboarding"

    // Appli (J2)
    const val TODAY = "today"
    const val WEEK = "week"
    const val QIBLA = "qibla"
    const val SETTINGS = "settings"
    const val PAGE = "settings/{page}"
    const val ADJUST = "adjust/{kind}"
    const val IQAMA = "iqama/{kind}"
    const val SET_LOCATING = "settings-locating"
    const val SET_CITY = "settings-city"
    const val FACE_HELP = "face-help"
    const val RAMADAN_CALENDAR = "ramadan-calendar"
    const val EVE = "eve"
    const val MONTH_START = "month-start/{key}"
    const val MOSQUE = "mosque"
    const val MOSQUE_DATE = "mosque-date/{day}"
    const val MOSQUE_TIME = "mosque-time/{day}/{kind}"
    const val MOSQUE_RESULT = "mosque-result"
    const val PHONE_APP_HOME = "phone-app-home"

    /** Étapes de l'accueil où l'on reprend ([OnboardingProgress]). */
    val steps = mapOf(
        OnboardingStep.WELCOME to WELCOME, OnboardingStep.LOCATING to LOCATING, OnboardingStep.LOCATED to LOCATED,
        OnboardingStep.CITY to CITY, OnboardingStep.PHONE to PHONE_SETUP, OnboardingStep.METHOD to METHOD,
        OnboardingStep.ASR to ASR, OnboardingStep.REMINDERS to REMINDERS, OnboardingStep.EXACT to EXACT,
    )

    /**
     * Écrans qui restent allumés (audit du 16/12, tableau dans docs/avancement.md). Absents, donc en veille normale : ceux
     * qu'on regarde d'un coup d'œil (Aujourd'hui, 7 jours, calendrier du Ramadan, liste des Réglages).
     */
    private val long = steps.values + listOf(DONE, PHONE_APP_ONBOARDING, PHONE_APP_HOME, QIBLA, SET_LOCATING, MOSQUE, MOSQUE_DATE, MOSQUE_TIME, MOSQUE_RESULT)
    private val short = listOf(PAGE, ADJUST, SET_CITY, EVE, MONTH_START, FACE_HELP)

    /** Saisie en cours, retrouvée même après une longue absence ([AwayRule]). */
    val kept = listOf(MOSQUE, MOSQUE_DATE, MOSQUE_TIME, MOSQUE_RESULT)

    fun awake(route: String?, page: String?): Awake? = when {
        // Attente de l'installation sur le téléphone.
        route == PAGE && page == SettingsPage.PHONE_APP.name -> Awake.LONG
        route in long -> Awake.LONG
        route in short -> Awake.SHORT
        else -> null
    }

    fun page(p: SettingsPage) = "settings/${p.name}"
    fun adjust(k: PrayerKind) = "adjust/${k.name}"
    fun iqama(k: PrayerKind) = "iqama/${k.name}"
    fun monthStart(key: String) = "month-start/$key"
    fun mosqueDate(day: Int) = "mosque-date/$day"
    fun mosqueTime(day: Int, k: PrayerKind) = "mosque-time/$day/${k.name}"
}

@Composable
private fun SeliNavigation(activity: ComponentActivity, mosqueAsked: androidx.compose.runtime.MutableState<Boolean>, screenAsked: androidx.compose.runtime.MutableState<String?>, app: SeliViewModel = viewModel(), onboarding: OnboardingViewModel = viewModel()) {
    val loaded by app.settings.collectAsStateWithLifecycle()
    val settings = loaded ?: return
    val nav = rememberSwipeDismissableNavController()
    // Écran de départ fixé au premier chargement des réglages.
    val start = remember { if (settings.onboardingDone && settings.place != null) Routes.TODAY else Routes.WELCOME }
    val update = app::update

    /**
     * Les réglages lus en direct dans chaque écran : le graphe de navigation garde ses fonctions
     * d'écran d'une recomposition à l'autre, une valeur capturée resterait figée.
     */
    @Composable
    fun live(): SeliSettings = app.settings.collectAsStateWithLifecycle().value ?: settings
    // À chaque retour au premier plan, quel que soit l'écran ouvert : fuseau de la montre et position relus. Attaché
    // d'abord au seul écran Aujourd'hui : l'appli laissée sur Réglages ne relisait rien après un voyage (essai du
    // 01/12 sur emulator-5554).
    var leftAt by rememberSaveable { mutableLongStateOf(0L) }
    var goHome by rememberSaveable { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        app.onForeground()
        if (leftAt > 0 && AwayRule.home(SystemClock.elapsedRealtime() - leftAt)) goHome = true
        leftAt = 0
        onStopOrDispose {
            app.onBackground()
            leftAt = SystemClock.elapsedRealtime()
        }
    }
    // Jamais l'écran de départ : un double toucher pendant l'animation de sortie viderait la pile (écran noir).
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    // Retour après le choix d'un lieu : aux Réglages, ou à Aujourd'hui quand on vient de la carte « Vous avez changé de
    // fuseau horaire » (recette du 04/12, point 2 : sans Réglages dans la pile, toucher une ville ne faisait rien).
    val backToSettings: () -> Unit = {
        if (!nav.popBackStack(Routes.SETTINGS, inclusive = false)) nav.popBackStack(Routes.TODAY, inclusive = false)
    }

    val entry = nav.currentBackStackEntryAsState().value
    val route = entry?.destination?.route
    KeepScreenOn(activity, Routes.awake(route, entry?.arguments?.getString("page")))

    // Accueil repris où l'on s'était arrêté (16/12), y compris après un arrêt de l'appli. L'étape enregistrée est lue
    // avant d'être remplacée par celle de l'écran affiché.
    val saved = remember { OnboardingProgress.step(activity) }
    var resumed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(route) {
        if (route == null || app.settings.value?.onboardingDone == true) return@LaunchedEffect
        if (!resumed) {
            resumed = true
            if (start == Routes.WELCOME && route == Routes.WELCOME) {
                val steps = OnboardingProgress.resume(saved, settings)
                steps.forEach { nav.navigate(Routes.steps.getValue(it)) }
                if (steps.isNotEmpty()) return@LaunchedEffect
            }
        }
        Routes.steps.entries.firstOrNull { it.value == route }?.let { OnboardingProgress.save(activity, it.key) }
    }
    // Avant le rappel de la mosquée, qui ouvre son écran par-dessus. Pendant la première configuration, Aujourd'hui n'est pas
    // dans la pile : rien ne bouge.
    LaunchedEffect(goHome, route != null) {
        if (!goHome || route == null) return@LaunchedEffect
        goHome = false
        // Un accueil neuf, en haut de page : l'ancien reviendrait défilé là où on l'avait laissé.
        if (route !in Routes.kept && nav.popBackStack(Routes.TODAY, inclusive = false)) {
            nav.navigate(Routes.TODAY) { popUpTo(Routes.TODAY) { inclusive = true } }
        }
    }
    LaunchedEffect(mosqueAsked.value, route != null) {
        if (!mosqueAsked.value || route == null) return@LaunchedEffect
        mosqueAsked.value = false
        if (start == Routes.TODAY || settings.onboardingDone) nav.navigate(Routes.MOSQUE) { launchSingleTop = true }
    }
    LaunchedEffect(screenAsked.value, route != null) {
        val asked = screenAsked.value ?: return@LaunchedEffect
        if (route == null) return@LaunchedEffect
        screenAsked.value = null
        nav.navigate(asked)
    }
    // Le téléphone a terminé la configuration : lieu, méthode et Asr sont là, la montre passe toute seule à la suite.
    val phoneDone by remember { OnboardingProgress.phoneDone(activity) }.collectAsStateWithLifecycle()
    LaunchedEffect(phoneDone, route, settings.place, settings.methodConfirmed) {
        val waiting = route in Routes.steps.values && route != Routes.REMINDERS && route != Routes.EXACT
        if (phoneDone && waiting && !settings.onboardingDone && settings.place != null && settings.methodConfirmed) {
            OnboardingProgress.setPhoneDone(activity, false)
            nav.navigate(Routes.REMINDERS) { popUpTo(Routes.WELCOME) }
        }
    }

    AppScaffold(timeText = { SeliTimeText() }) {
        SwipeDismissableNavHost(navController = nav, startDestination = start) {
            // --- Onboarding ---
            composable(Routes.WELCOME) {
                WelcomeScreen(
                    onboarding,
                    onLocate = { nav.navigate(Routes.LOCATING) },
                    onCity = { nav.navigate(Routes.CITY) },
                    onPhone = {
                        onboarding.openPhone = true
                        nav.navigate(Routes.PHONE_SETUP) { launchSingleTop = true }
                    },
                )
            }
            composable(Routes.PHONE_SETUP) {
                val current = live()
                PhoneSetupScreen(
                    current,
                    openNow = remember { onboarding.openPhone.also { onboarding.openPhone = false } },
                    onWatch = {
                        when (val next = OnboardingProgress.nextOnWatch(current)) {
                            OnboardingStep.WELCOME -> back()
                            else -> nav.navigate(Routes.steps.getValue(next)) { popUpTo(Routes.WELCOME) }
                        }
                    },
                )
            }
            composable(Routes.LOCATING) {
                LocatingScreen(
                    onboarding,
                    onFound = { nav.navigate(Routes.LOCATED) { popUpTo(Routes.WELCOME) } },
                    onFallback = { nav.navigate(Routes.CITY) { popUpTo(Routes.WELCOME) } },
                )
            }
            // « Position trouvée » : un écran à part dans l'accueil, pour y revenir sans refaire la recherche (16/12).
            composable(Routes.LOCATED) {
                LocationFoundScreen(
                    live().place,
                    onContinue = { nav.navigate(Routes.METHOD) { popUpTo(Routes.WELCOME) } },
                    onOtherCity = { nav.navigate(Routes.CITY) { popUpTo(Routes.WELCOME) } },
                )
            }
            composable(Routes.CITY) { CityScreen(onboarding, onChosen = { nav.navigate(Routes.METHOD) }) }
            composable(Routes.METHOD) { MethodScreen(onboarding, live(), onChosen = { nav.navigate(Routes.ASR) }) }
            composable(Routes.ASR) { AsrScreen(onboarding, onChosen = { nav.navigate(Routes.REMINDERS) }) }
            composable(Routes.REMINDERS) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val current = live()
                RemindersScreen(onboarding, current, onNext = {
                    // Heure exacte des rappels : une étape à part si elle manque (BC97, décision du 08/12). Notifications
                    // refusées : needsExactStep le voit (permission relue), même si le réglage n'est pas encore écrit.
                    nav.navigate(if (needsExactStep(context, current.remindersEnabled)) Routes.EXACT else Routes.DONE)
                })
            }
            // L'étape sort de la pile : accordée, elle renverrait aussitôt à « C'est prêt » au retour en arrière (revue du 11/12).
            composable(Routes.EXACT) { ExactAlarmScreen(onNext = { nav.navigate(Routes.DONE) { popUpTo(Routes.EXACT) { inclusive = true } } }) }
            composable(Routes.DONE) {
                DoneScreen(onboarding, live(), onJumuah = { nav.navigate(Routes.page(SettingsPage.JUMUAH)) }, onFinished = { phoneApp ->
                    nav.navigate(Routes.TODAY) { popUpTo(nav.graph.id) { inclusive = true } }
                    // Dernière page de l'accueil, par-dessus l'écran du jour : « Plus tard » ou un balayage y ramènent.
                    if (phoneApp) nav.navigate(Routes.PHONE_APP_ONBOARDING)
                })
            }
            composable(Routes.PHONE_APP_ONBOARDING) { PhoneAppScreen(PhoneAppRule.Place.ONBOARDING, onClose = back) }

            // --- Appli ---
            composable(Routes.TODAY) {
                TodayScreen(
                    live(),
                    onWeek = { nav.navigate(Routes.WEEK) },
                    onQibla = { nav.navigate(Routes.QIBLA) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onPhoneApp = { nav.navigate(Routes.PHONE_APP_HOME) },
                    onFaceHelp = { nav.navigate(Routes.FACE_HELP) },
                    onRamadanCalendar = { nav.navigate(Routes.RAMADAN_CALENDAR) },
                    onEve = { nav.navigate(Routes.EVE) },
                    deviceZone = app.zone.collectAsStateWithLifecycle().value,
                    zoneChange = app.zoneChange.collectAsStateWithLifecycle().value,
                    locating = app.locating.collectAsStateWithLifecycle().value,
                    // Sans autorisation de position, « Utiliser ma position » mène au choix du lieu, qui la demande.
                    onUseLocation = {
                        if (app.canLocate()) nav.navigate(Routes.SET_LOCATING) else nav.navigate(Routes.page(SettingsPage.PLACE))
                    },
                    onChooseCity = { nav.navigate(Routes.SET_CITY) },
                    onKeepCity = app::keepCity,
                )
            }
            composable(Routes.FACE_HELP) { FaceHelpScreen() }
            composable(Routes.PHONE_APP_HOME) { PhoneAppScreen(PhoneAppRule.Place.HOME, onClose = back) }
            composable(Routes.RAMADAN_CALENDAR) { RamadanCalendarScreen(live()) }
            composable(Routes.EVE) { EveScreen(live(), onAnswer = app::answerEve, done = back) }
            composable(Routes.WEEK) { WeekScreen(live()) }
            composable(Routes.QIBLA) { QiblaScreen(live()) }
            composable(Routes.SETTINGS) {
                SettingsScreen(live(), update, openMonthStart = { nav.navigate(Routes.monthStart(it)) }) { nav.navigate(Routes.page(it)) }
            }
            composable(Routes.MONTH_START) { entry ->
                entry.arguments?.getString("key")?.let { MonthStartScreen(it, live(), update, back) }
            }
            composable(Routes.PAGE) { entry ->
                when (entry.arguments?.getString("page")?.let { p -> SettingsPage.entries.firstOrNull { it.name == p } }) {
                    SettingsPage.PLACE -> PlaceScreen(
                        onLocate = { nav.navigate(Routes.SET_LOCATING) },
                        onCity = { nav.navigate(Routes.SET_CITY) },
                        onDenied = { onboarding.permissionDenied(); nav.navigate(Routes.SET_CITY) },
                        settings = live(),
                    )
                    SettingsPage.METHOD -> live().let { s -> MethodScreen(onboarding, s, onChosen = {}, includeCustom = true, current = s.calc.method, onDone = back) }
                    SettingsPage.ASR -> AsrSettingScreen(live(), update, back)
                    SettingsPage.HIGH_LATITUDE -> HighLatitudeScreen(live(), update, back)
                    SettingsPage.ADJUSTMENTS -> AdjustmentsScreen(
                        live(), update,
                        onMosque = { nav.navigate(Routes.MOSQUE) },
                        open = { nav.navigate(Routes.page(it)) },
                    ) { nav.navigate(Routes.adjust(it)) }
                    SettingsPage.INTERVAL_FAJR -> IntervalScreen(fajr = true, live(), update, back)
                    SettingsPage.INTERVAL_ISHA -> IntervalScreen(fajr = false, live(), update, back)
                    SettingsPage.CUSTOM_FAJR -> CustomAngleScreen(fajr = true, live(), update, back)
                    SettingsPage.CUSTOM_ISHA -> CustomAngleScreen(fajr = false, live(), update, back)
                    SettingsPage.HIJRI_OFFSET -> HijriOffsetScreen(live(), update, back)
                    SettingsPage.IMSAK -> ImsakScreen(live(), update, back)
                    SettingsPage.SPECIAL_DAYS -> SpecialDaysScreen(live(), update, back)
                    SettingsPage.REMINDERS -> RemindersSettingsScreen(live(), update, back) { nav.navigate(Routes.page(it)) }
                    SettingsPage.REMINDER_ADVANCE -> ReminderAdvanceScreen(live(), update, back)
                    SettingsPage.IQAMA -> IqamaScreen(live()) { nav.navigate(Routes.iqama(it)) }
                    SettingsPage.LANGUAGE -> LanguageScreen(back)
                    SettingsPage.DIGITS -> DigitsScreen(back)
                    SettingsPage.FACES -> FacesScreen()
                    SettingsPage.ABOUT -> AboutScreen()
                    SettingsPage.JUMUAH -> JumuahScreen(live(), update, back) { nav.navigate(Routes.page(it)) }
                    SettingsPage.JUMUAH_TIME -> JumuahTimeScreen(live(), update, back)
                    SettingsPage.JUMUAH_REMINDER -> JumuahReminderScreen(live(), update, back)
                    SettingsPage.PHONE_APP -> PhoneAppScreen(PhoneAppRule.Place.SETTINGS, onClose = back)
                    null -> Unit
                }
            }
            composable(Routes.ADJUST) { entry ->
                PrayerKind.entries.firstOrNull { it.name == entry.arguments?.getString("kind") }?.let { AdjustScreen(it, live(), update, back) }
            }
            composable(Routes.IQAMA) { entry ->
                PrayerKind.entries.firstOrNull { it.name == entry.arguments?.getString("kind") }?.let { IqamaDelayScreen(it, live(), update, back) }
            }
            composable(Routes.SET_LOCATING) {
                LocatingScreen(
                    onboarding,
                    onFound = backToSettings,
                    onFallback = { nav.navigate(Routes.SET_CITY) },
                    found = live().place,
                    confirm = true,
                )
            }
            composable(Routes.SET_CITY) { CityScreen(onboarding, onChosen = {}, current = live().place, onDone = backToSettings) }
            // « Caler sur ma mosquée » : un même état pour la saisie, le choix des heures et le résultat, lié à la saisie.
            composable(Routes.MOSQUE) { entry ->
                val vm: MosqueViewModel = viewModel(entry)
                MosqueScreen(vm, live(), onDate = { nav.navigate(Routes.mosqueDate(it)) }, onTime = { day, kind -> nav.navigate(Routes.mosqueTime(day, kind)) }, onFind = { nav.navigate(Routes.MOSQUE_RESULT) })
            }
            composable(Routes.MOSQUE_DATE) { entry ->
                val owner = remember(entry) { nav.getBackStackEntry(Routes.MOSQUE) }
                val vm: MosqueViewModel = viewModel(owner)
                MosqueDateScreen(vm, live(), entry.arguments?.getString("day")?.toIntOrNull() ?: 0, back)
            }
            composable(Routes.MOSQUE_TIME) { entry ->
                val owner = remember(entry) { nav.getBackStackEntry(Routes.MOSQUE) }
                val vm: MosqueViewModel = viewModel(owner)
                val day = entry.arguments?.getString("day")?.toIntOrNull() ?: 0
                PrayerKind.entries.firstOrNull { it.name == entry.arguments?.getString("kind") }?.let { MosqueTimeScreen(vm, day, it, back) }
            }
            composable(Routes.MOSQUE_RESULT) { entry ->
                val owner = remember(entry) { nav.getBackStackEntry(Routes.MOSQUE) }
                val vm: MosqueViewModel = viewModel(owner)
                val current = live()
                MosqueResultScreen(
                    vm, current,
                    onApply = { r ->
                        val days = vm.inputs(current)
                        val remind = vm.remind
                        update { s -> MosquePlan.applied(s, days, r, remind, today(s)) }
                        nav.popBackStack(Routes.MOSQUE, inclusive = true)
                    },
                    onAddDay = { vm.addSecondDay(current, it); back() },
                )
            }
        }
    }
}
