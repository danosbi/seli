package tech.bagaly.seli.phone.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.ui.theme.SeliColors
import java.time.LocalTime

/** Titre d'écran, dans la police à empattements des maquettes. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = SeliColors.Sand) {
    Text(
        text,
        modifier = modifier.semantics { heading() },
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        color = color,
    )
}

/** Petit texte d'explication, gris. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = 13.sp, lineHeight = 19.sp, color = SeliColors.Gray)
}

/** Une [Note] en liste à puces : la seconde ligne s'aligne sur le texte, pas sous la puce (revue de design du 13/12). */
@Composable
fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Note("•", Modifier.clearAndSetSemantics {})
        Note(text, Modifier.weight(1f))
    }
}

/** Groupe de lignes de réglage, sous un titre. */
@Composable
fun Section(title: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = SeliColors.GoldLight,
        )
        note?.let { Note(it, Modifier.padding(horizontal = 4.dp)) }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SeliColors.NightHigh),
            content = content,
        )
    }
}

/** Séparateur entre deux lignes d'une [Section]. */
@Composable
fun RowDivider() = HorizontalDivider(color = SeliColors.NightLine)

/** Ligne de réglage : titre, valeur actuelle, chevron ; touchée, elle ouvre le choix. */
@Composable
fun SettingRow(title: String, value: String?, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, color = if (enabled) SeliColors.Sand else SeliColors.Gray)
            if (!value.isNullOrEmpty()) Text(value, fontSize = 13.sp, color = SeliColors.Gray)
        }
        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = SeliColors.Gray, modifier = Modifier.size(18.dp))
    }
}

/** Ligne à interrupteur : toute la ligne bascule (une seule zone pour TalkBack). */
@Composable
fun SwitchRow(title: String, checked: Boolean, enabled: Boolean = true, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, color = if (enabled) SeliColors.Sand else SeliColors.Gray)
            if (!detail.isNullOrEmpty()) Text(detail, fontSize = 13.sp, color = SeliColors.Gray)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Bouton principal, doré. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SeliColors.Gold, contentColor = SeliColors.Night),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

/** Bouton secondaire, bordé d'or. */
@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (enabled) SeliColors.Gold else SeliColors.Outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = SeliColors.GoldLight),
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

/**
 * Choix d'une valeur dans une liste (boutons radio), avec une explication facultative. Toucher coche ; « Valider »
 * enregistre et ferme, comme la coche de la montre (16/12 : la fenêtre se fermait au premier toucher, sans rien dire).
 */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    details: (T) -> String? = { null },
    hint: String? = null,
) {
    // Rang coché, gardé en tournant l'écran ; −1 : rien encore.
    var picked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(options.indexOfFirst { it.first == selected }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                itemsIndexed(options) { index, (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .selectable(selected = index == picked, role = Role.RadioButton) { picked = index }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = index == picked, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(label, fontSize = 15.sp)
                            details(value)?.let { Text(it, fontSize = 13.sp, color = SeliColors.Gray) }
                        }
                    }
                }
                if (hint != null) item { Note(hint, Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(options[picked].first); onDismiss() }, enabled = picked >= 0) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        containerColor = SeliColors.NightHigh,
    )
}

/** Choix d'une heure (cadran du téléphone, en 12 ou 24 h). */
@Composable
fun TimeDialog(title: String, initial: LocalTime, is24Hour: Boolean, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)); onDismiss() }) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        containerColor = SeliColors.NightHigh,
    )
}

/** Choix d'un nombre par pas (− / +), avec la valeur lue en clair. */
@Composable
fun StepperDialog(
    title: String,
    initial: Int,
    range: IntRange,
    step: Int = 1,
    format: (Int) -> String,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    hint: String? = null,
) {
    val decrease = stringResource(R.string.a11y_decrease)
    val increase = stringResource(R.string.a11y_increase)
    var value by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(initial.coerceIn(range)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedButton(
                        onClick = { value = (value - step).coerceIn(range) },
                        enabled = value > range.first,
                        modifier = Modifier.size(56.dp).semantics { contentDescription = decrease },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    ) { Text("−", fontSize = 22.sp, color = SeliColors.GoldLight) }
                    Text(
                        format(value),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).semantics { liveRegionPolite() },
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    OutlinedButton(
                        onClick = { value = (value + step).coerceIn(range) },
                        enabled = value < range.last,
                        modifier = Modifier.size(56.dp).semantics { contentDescription = increase },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    ) { Text("+", fontSize = 22.sp, color = SeliColors.GoldLight) }
                }
                if (hint != null) Note(hint)
            }
        },
        confirmButton = { TextButton(onClick = { onPick(value); onDismiss() }) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        containerColor = SeliColors.NightHigh,
    )
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.liveRegionPolite() {
    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
}
