package tech.bagaly.seli.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import tech.bagaly.seli.R
import kotlinx.coroutines.delay
import kotlin.math.abs
import tech.bagaly.seli.ui.theme.SeliColors

/** Une option d'un écran de choix. */
data class Choice<T>(val value: T, val label: String, val detail: String? = null)

/**
 * Écran de choix unique (boutons radio). [onSelect] enregistre tout de suite, sans quitter l'écran ; la coche confirme et
 * revient ([onDone]). Un balayage retour garde donc aussi le choix (demande du 16/12 : jusque-là, toucher une option
 * fermait l'écran sans rien dire).
 */
@Composable
fun <T> ChoiceScreen(title: String, options: List<Choice<T>>, selected: T, onSelect: (T) -> Unit, onDone: () -> Unit, hint: String? = null) {
    // Cochée dès le toucher, sans attendre l'écriture du réglage.
    var current by remember(selected) { mutableStateOf(selected) }
    val saved = rememberSavedConfirmation(onDone)
    ListScreen(onConfirm = saved::show) {
        item { ListHeader { Text(title, textAlign = TextAlign.Center) } }
        options.forEach { option ->
            item {
                RadioButton(
                    selected = option.value == current,
                    onSelect = {
                        current = option.value
                        onSelect(option.value)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(option.label) },
                    secondaryLabel = option.detail?.let { d -> { Text(d, maxLines = Int.MAX_VALUE) } },
                )
            }
        }
        hint?.let { item { Note(it) } }
    }
}

/** En dessous de cette largeur : petites montres rondes (192 dp, Pixel Watch 41 mm). */
private const val COMPACT_WIDTH_DP = 205

/** Au-delà, le détail du Stepper tient sur deux lignes (une date hégirienne en prend une). */
private const val LONG_DETAIL = 28

/** Au-delà, la valeur passe sur deux lignes en texte agrandi sur un petit écran (« 10 min avant le Fajr »). */
private const val LONG_VALUE = 16

/** Défilement de la couronne pour un pas. */
private const val ROTARY_STEP_PX = 60f

/** Réglage stable depuis ce temps : la valeur affichée s'y réaligne. */
private const val SETTLE_MS = 600L

/**
 * Écran « − valeur + », couronne comprise, avec la coche en bas (demande du 16/12 : rien ne disait comment valider).
 * Chaque pas est enregistré tout de suite : la coche confirme et revient ([onDone]), un balayage retour garde aussi la
 * valeur. Le Stepper de Wear OS occupe tout le bas de l'écran avec « − » : les trois boutons sont donc en arc, la valeur
 * au-dessus.
 */
@Composable
fun StepperScreen(
    title: String,
    value: Int,
    range: IntRange,
    format: (Int) -> String,
    onChange: (Int) -> Unit,
    onDone: () -> Unit = {},
    detail: (Int) -> String? = { null },
) {
    // Petit écran ou texte agrandi : le texte était coupé (revue du 11/12).
    val small = LocalConfiguration.current.screenWidthDp < COMPACT_WIDTH_DP
    val large = LocalDensity.current.fontScale >= 1.15f
    val compact = small || large
    val type = MaterialTheme.typography
    val saved = rememberSavedConfirmation(onDone)
    // Valeur affichée tout de suite : le réglage s'enregistre en tâche de fond, et des pas rapides (couronne, touchers
    // répétés) partaient sinon tous de la même valeur. Réalignée sur le réglage une fois les écritures finies.
    var shownValue by remember { mutableIntStateOf(value) }
    LaunchedEffect(value) {
        delay(SETTLE_MS)
        shownValue = value
    }
    val change by rememberUpdatedState(onChange)
    fun step(by: Int) {
        val next = (shownValue + by).coerceIn(range)
        if (next != shownValue) {
            shownValue = next
            change(next)
        }
    }
    var turned by remember { mutableFloatStateOf(0f) }
    // Pas d'heure en haut : elle prendrait la place du titre (revue experte du 30/11).
    ScreenScaffold(timeText = {}) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onRotaryScrollEvent { event ->
                    turned += event.verticalScrollPixels
                    if (abs(turned) >= ROTARY_STEP_PX) {
                        step(if (turned > 0) 1 else -1)
                        turned = 0f
                    }
                    true
                }
                .requestFocusOnHierarchyActive()
                .focusable(),
        ) {
            val w = maxWidth
            val h = maxHeight
            val button = maxOf(48.dp, w * 0.25f)
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = h * 0.09f).fillMaxWidth(0.8f).height(h * 0.43f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val shown = format(shownValue)
                val more = detail(shownValue)
                // Place pour trois lignes seulement : une explication, ou un texte agrandi sur un petit écran, prend celle
                // du titre (celui de la ligne qu'on vient de toucher).
                val untitled = (more?.length ?: 0) > LONG_DETAIL || (small && large && (more != null || shown.length > LONG_VALUE))
                if (!untitled) Text(title, style = if (compact) type.labelSmall else type.labelMedium, textAlign = TextAlign.Center)
                Column(
                    // TalkBack annonce la nouvelle valeur après « Diminuer » / « Augmenter » (BC103).
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = listOfNotNull(title.takeIf { untitled }, shown, more).joinToString(", ")
                        liveRegion = LiveRegionMode.Polite
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(shown, style = if (small && large) type.labelMedium else if (compact) type.titleMedium else type.titleLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    more?.let { Text(it, style = if (compact) type.bodySmall else type.bodyMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
            // TalkBack : « Diminuer » / « Augmenter » plutôt que « moins » / « plus » sans contexte (BC18).
            val side = h * 0.66f - button / 2
            StepButton("−", stringResource(R.string.a11y_decrease), shownValue > range.first, Modifier.align(Alignment.TopCenter).offset(x = -w * 0.3f, y = side), button) { step(-1) }
            StepButton("+", stringResource(R.string.a11y_increase), shownValue < range.last, Modifier.align(Alignment.TopCenter).offset(x = w * 0.3f, y = side), button) { step(1) }
            ConfirmButton(saved::show, Modifier.align(Alignment.BottomCenter).padding(bottom = h * 0.03f), button)
        }
    }
}

@Composable
private fun StepButton(sign: String, label: String, enabled: Boolean, modifier: Modifier, size: Dp, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(size).semantics { contentDescription = label }) {
        Text(sign, modifier = Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
    }
}

/** Une ligne de réglage qui ouvre un sous-écran : libellé + valeur actuelle. */
@Composable
fun SettingRow(label: String, value: String?, maxLines: Int = 2, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label, maxLines = Int.MAX_VALUE) },
        // Deux lignes au plus : en texte agrandi, « Ramadan, Aïd al-Fitr, Dhou al-hijja » était coupé (revue du 02/12).
        secondaryLabel = value?.let { v -> { Text(v, color = MaterialTheme.colorScheme.primary, maxLines = maxLines, overflow = TextOverflow.Ellipsis) } },
    )
}

/** Une ligne de réglage à interrupteur. */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) {
    SwitchButton(
        checked = checked,
        onCheckedChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label, maxLines = Int.MAX_VALUE) },
        // Détail entier, sur autant de lignes qu'il faut : « Trois vibrations plus longues, plus faciles à remarquer »
        // était coupé à deux lignes (5554, 09/12), comme les notes de BC95.
        secondaryLabel = detail?.let { d -> { Text(d, maxLines = Int.MAX_VALUE) } },
    )
}
