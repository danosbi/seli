package tech.bagaly.seli.phone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.suggest.MethodSuggestions
import tech.bagaly.seli.phone.PhoneLabels
import tech.bagaly.seli.phone.PhoneViewModel.Setup
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.link.LinkStatus
import tech.bagaly.seli.phone.link.WatchState
import tech.bagaly.seli.phone.ui.theme.SeliColors

private enum class SetupEdit { CITY, METHOD, ASR }

/**
 * « Configurer Seli pour votre montre » (16/12) : l'accueil de la montre, fait sur le téléphone. Ville, méthode, Asr, et
 * le calendrier de la mosquée si l'on en a un. Chaque choix part tout de suite sur la montre ; « Terminer » la fait passer
 * à la suite.
 *
 * @param timetable l'import du calendrier (le même que dans l'onglet Mosquée).
 */
@Composable
fun SetupScreen(
    setup: Setup,
    status: LinkStatus,
    watch: WatchState?,
    sending: Boolean,
    update: ((SeliSettings) -> SeliSettings) -> Unit,
    onFinish: () -> Unit,
    onLeave: () -> Unit,
    onInstall: () -> Unit,
    timetable: @Composable ColumnScope.() -> Unit,
) {
    var importing by rememberSaveable { mutableStateOf(false) }
    if (setup == Setup.DONE) {
        BackHandler(onBack = onLeave)
        SetupDone(onLeave)
        return
    }
    BackHandler { if (importing) importing = false else onLeave() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (importing) {
            ScreenTitle(stringResource(R.string.setup_timetable))
            timetable()
            SecondaryButton(stringResource(R.string.setup_back), Modifier.fillMaxWidth()) { importing = false }
            return@Column
        }
        ScreenTitle(stringResource(R.string.setup_title))
        val settings = watch?.settings
        val on = status == LinkStatus.CONNECTED && settings != null
        if (!on) WatchCard(status, watch, onInstall)
        Note(stringResource(R.string.setup_intro))
        SetupChoices(settings, on, update) { importing = true }
        PrimaryButton(
            stringResource(R.string.setup_finish),
            Modifier.fillMaxWidth(),
            enabled = on && !sending && settings?.place != null && settings.methodConfirmed,
            onClick = onFinish,
        )
        TextButton(onClick = onLeave, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.setup_leave), color = SeliColors.GoldLight)
        }
    }
}

@Composable
private fun SetupChoices(settings: SeliSettings?, on: Boolean, update: ((SeliSettings) -> SeliSettings) -> Unit, onImport: () -> Unit) {
    val context = LocalContext.current
    val res = LocalResources.current
    val labels = remember(context) { PhoneLabels(context) }
    var edit by rememberSaveable { mutableStateOf<SetupEdit?>(null) }
    val close = { edit = null }
    val place = settings?.place
    val calc = settings?.calc
    val todo = stringResource(R.string.setup_to_choose)
    Section(stringResource(R.string.setup_required)) {
        SettingRow(stringResource(R.string.settings_city), place?.let { listOfNotNull(it.name, it.countryCode).joinToString(", ") } ?: todo, on) { edit = SetupEdit.CITY }
        RowDivider()
        // La ville d'abord : la méthode proposée en tête de liste dépend du pays.
        SettingRow(stringResource(R.string.set_method), if (settings?.methodConfirmed == true && calc != null) labels.methodName(calc.method) else todo, on && place != null) { edit = SetupEdit.METHOD }
        RowDivider()
        SettingRow(stringResource(R.string.set_asr), calc?.let { labels.asr(it.asr) }, on) { edit = SetupEdit.ASR }
    }
    Section(stringResource(R.string.setup_optional), note = stringResource(R.string.setup_timetable_note)) {
        SettingRow(stringResource(R.string.setup_timetable), settings?.timetable?.let { it.name ?: stringResource(R.string.timetable_default_name) }, on && place != null, onImport)
    }
    if (settings == null || calc == null) return
    when (edit) {
        SetupEdit.CITY -> CityDialog(
            title = stringResource(R.string.settings_city),
            note = stringResource(R.string.settings_position_note),
            onPicked = { p -> update { it.copy(place = p, locationMode = LocationMode.CITY) } },
            onDismiss = close,
        )
        SetupEdit.METHOD -> {
            val suggestion = remember(place?.countryCode) { MethodSuggestions.bundled.forCountry(place?.countryCode) }
            ChoiceDialog<Method?>(
                title = stringResource(R.string.onb_method_title),
                options = suggestion.ordered.map { it to labels.methodName(it) },
                // Rien de coché avant un choix : la méthode par défaut n'est pas une réponse (comme sur la montre).
                selected = calc.method.takeIf { settings.methodConfirmed },
                details = { m ->
                    m?.let {
                        val detail = labels.methodDetail(it, calc.customFajrAngle, calc.customIshaAngle)
                        if (it == suggestion.suggested) res.getString(R.string.onb_method_suggested) + " · " + detail else detail
                    }
                },
                hint = stringResource(R.string.onb_method_adjust_hint),
                onPick = { m -> if (m != null) update { it.copy(calc = it.calc.copy(method = m), methodConfirmed = true) } },
                onDismiss = close,
            )
        }
        SetupEdit.ASR -> ChoiceDialog(
            title = stringResource(R.string.set_asr),
            options = AsrSchool.entries.map { it to labels.asr(it) },
            selected = calc.asr,
            details = { if (it == AsrSchool.STANDARD) res.getString(R.string.asr_standard_detail) else null },
            onPick = { a -> update { it.copy(calc = it.calc.copy(asr = a)) } },
            onDismiss = close,
        )
        null -> Unit
    }
}

/** « C'est prêt. Regardez votre montre. » */
@Composable
private fun SetupDone(onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_watch), contentDescription = null, tint = SeliColors.Gold, modifier = Modifier.size(72.dp))
        Column(
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenTitle(stringResource(R.string.setup_done_title))
            Text(stringResource(R.string.look_at_watch), fontSize = 18.sp, textAlign = TextAlign.Center)
            Note(stringResource(R.string.setup_done_detail))
        }
        PrimaryButton(stringResource(R.string.setup_done_close), Modifier.fillMaxWidth(), onClick = onClose)
    }
}
