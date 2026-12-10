package tech.bagaly.seli.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text

/** Écran défilant standard (liste courbée de Wear OS, indicateur de défilement). */
@Composable
fun ListScreen(
    initialCenterItemIndex: Int = 1,
    state: ScalingLazyListState = rememberScalingLazyListState(initialCenterItemIndex = initialCenterItemIndex),
    content: ScalingLazyListScope.() -> Unit,
) {
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            modifier = Modifier.fillMaxSize(),
            content = content,
        )
    }
}

/** Texte lu par TalkBack quand il diffère du texte affiché (BC103). */
fun Modifier.spokenAs(shown: String, spoken: String): Modifier =
    if (spoken == shown) this else semantics { contentDescription = spoken }

/** Petit texte centré (explications sous un titre). */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val spoken = remember(context, text) { Labels(context).spokenText(text) }
    Text(
        text = text,
        modifier = modifier.fillMaxWidth().spokenAs(text, spoken),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
