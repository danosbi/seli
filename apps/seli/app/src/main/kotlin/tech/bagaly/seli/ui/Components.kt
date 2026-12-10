package tech.bagaly.seli.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                Text(title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                val shown = format(value)
                val more = detail(value)
                Column(
                    // TalkBack annonce la nouvelle valeur après « Diminuer » / « Augmenter » (BC103).
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = listOfNotNull(shown, more).joinToString(", ")
                        liveRegion = LiveRegionMode.Polite
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(shown, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    more?.let { Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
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
        label = { Text(label) },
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
        label = { Text(label) },
        // Détail entier, sur autant de lignes qu'il faut : « Trois vibrations plus longues, plus faciles à remarquer »
        // était coupé à deux lignes (5554, 09/12), comme les notes de BC95.
        secondaryLabel = detail?.let { d -> { Text(d, maxLines = Int.MAX_VALUE) } },
    )
}
