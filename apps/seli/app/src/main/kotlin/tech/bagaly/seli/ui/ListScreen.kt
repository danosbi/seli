package tech.bagaly.seli.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text

/** Fondu au bord bas de la liste, au-dessus de la coche. */
private val FADE = 16.dp

/**
 * Écran défilant standard (liste courbée de Wear OS, indicateur de défilement). [onConfirm] : bouton rond « coche »
 * toujours visible en bas ; la liste défile au-dessus de lui, sans jamais passer dessous.
 */
@Composable
fun ListScreen(
    initialCenterItemIndex: Int = 1,
    state: ScalingLazyListState? = null,
    onConfirm: (() -> Unit)? = null,
    /** À la place de l'heure, en haut de l'écran (la précision de la boussole). */
    top: (@Composable () -> Unit)? = null,
    content: ScalingLazyListScope.() -> Unit,
) {
    // Avec la coche, la liste est moins haute, donc son centre plus haut : même départ qu'une liste sans coche.
    val lower = with(LocalDensity.current) { (ConfirmRoom / 2).roundToPx() }
    val own = rememberScalingLazyListState(initialCenterItemIndex, if (onConfirm == null) 0 else -lower)
    ListScreen(state ?: own, onConfirm, top, content)
}

@Composable
private fun ListScreen(state: ScalingLazyListState, onConfirm: (() -> Unit)?, top: (@Composable () -> Unit)?, content: ScalingLazyListScope.() -> Unit) {
    ScreenScaffold(scrollState = state, timeText = top) { padding ->
        if (onConfirm == null) {
            ScalingLazyColumn(state = state, contentPadding = padding, modifier = Modifier.fillMaxSize(), content = content)
        } else {
            val direction = LocalLayoutDirection.current
            val room = PaddingValues(
                start = padding.calculateStartPadding(direction),
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction),
                bottom = FADE,
            )
            // Défilement possible aussi depuis la zone de la coche : le pouce part souvent du bas de l'écran. « draggable »
            // plutôt que « scrollable » : TalkBack verrait sinon deux zones de défilement.
            val fling = ScrollableDefaults.flingBehavior()
            val drag = rememberDraggableState { state.dispatchRawDelta(-it) }
            Box(
                Modifier.fillMaxSize().draggable(
                    drag,
                    Orientation.Vertical,
                    onDragStopped = { velocity -> state.scroll { with(fling) { performFling(-velocity) } } },
                ),
            ) {
                // La liste s'arrête au-dessus de la coche : une ligne qui passait dessous était illisible, et un toucher à
                // côté du bouton pouvait changer un choix presque invisible (essai du 16/12 sur 5554).
                Box(Modifier.fillMaxSize().padding(bottom = ConfirmRoom).clipToBounds()) {
                    ScalingLazyColumn(
                        state = state,
                        contentPadding = room,
                        autoCentering = AutoCenteringParams(itemIndex = 0),
                        modifier = Modifier.fillMaxSize(),
                        content = content,
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(FADE)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))),
                    )
                }
                ConfirmButton(onConfirm, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
            }
        }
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
