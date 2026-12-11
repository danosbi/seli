package tech.bagaly.seli.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Stepper
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import tech.bagaly.seli.R
import tech.bagaly.seli.ui.theme.SeliColors

/** Une option d'un écran de choix. */
data class Choice<T>(val value: T, val label: String, val detail: String? = null)

/** Écran de choix unique (boutons radio) ; [onSelect] enregistre et revient en arrière. */
@Composable
fun <T> ChoiceScreen(title: String, options: List<Choice<T>>, selected: T, onSelect: (T) -> Unit, hint: String? = null) {
    ListScreen {
        item { ListHeader { Text(title, textAlign = TextAlign.Center) } }
        options.forEach { option ->
            item {
                RadioButton(
                    selected = option.value == selected,
                    onSelect = { onSelect(option.value) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(option.label) },
                    secondaryLabel = option.detail?.let { d -> { Text(d) } },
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

/** Écran « − valeur + » (Stepper Wear OS, couronne rotative comprise). */
@Composable
fun StepperScreen(
    title: String,
    value: Int,
    range: IntRange,
    format: (Int) -> String,
    onChange: (Int) -> Unit,
    detail: (Int) -> String? = { null },
) {
    // Petit écran ou texte agrandi : le texte, coincé entre « + » et « − », était coupé (revue du 11/12).
    val small = LocalConfiguration.current.screenWidthDp < COMPACT_WIDTH_DP
    val large = LocalDensity.current.fontScale >= 1.15f
    val compact = small || large
    val type = MaterialTheme.typography
    // Pas d'heure en haut : elle masquait le bouton « + » (revue experte du 30/11).
    ScreenScaffold(timeText = {}) {
        Stepper(
            value = value,
            onValueChange = { onChange(it.coerceIn(range)) },
            valueProgression = range,
            // TalkBack : « Diminuer » / « Augmenter » plutôt que « moins » / « plus » sans contexte (BC18).
            decreaseIcon = {
                val d = stringResource(R.string.a11y_decrease)
                Text("−", modifier = Modifier.semantics { contentDescription = d }, style = MaterialTheme.typography.titleLarge)
            },
            increaseIcon = {
                val d = stringResource(R.string.a11y_increase)
                Text("+", modifier = Modifier.semantics { contentDescription = d }, style = MaterialTheme.typography.titleLarge)
            },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val shown = format(value)
                val more = detail(value)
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
                    more?.let { Text(it, style = if (compact) type.bodySmall else type.bodyMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                }
            }
        }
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
        secondaryLabel = value?.let { v -> { Text(v, color = MaterialTheme.colorScheme.primary, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) } },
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
