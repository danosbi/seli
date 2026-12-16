package tech.bagaly.seli.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.ui.theme.SeliTheme

/** Bouton « Valider » des écrans de réglage (demande du 16/12) : enregistré au toucher, confirmé, puis retour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w227dp-h227dp-round")
class ConfirmTest {

    @get:Rule
    val compose = createComposeRule()

    private var value by mutableIntStateOf(0)
    private var done = 0

    private fun stepper() = compose.setContent {
        SeliTheme { StepperScreen("Fajr", value, -2..2, { "$it min" }, { value = it }, onDone = { done++ }) }
    }

    private fun choice() = compose.setContent {
        SeliTheme { ChoiceScreen("Asr", listOf(Choice(0, "Standard"), Choice(1, "Hanafi")), value, { value = it }, onDone = { done++ }) }
    }

    private fun pass(ms: Long) {
        // La confirmation s'ouvre dans une autre fenêtre : la laisser se composer avant d'avancer l'horloge.
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    @Test
    fun `pas a pas - chaque toucher est enregistre, la coche confirme puis revient une seule fois`() {
        stepper()
        repeat(2) { compose.onNodeWithContentDescription("Augmenter").performClick() }
        assertEquals(2, value)
        assertEquals("rien ne ferme l'écran avant la coche", 0, done)
        compose.onNodeWithContentDescription("Valider").assertIsDisplayed().performClick()
        pass(3_000)
        assertEquals(1, done)
        assertEquals(2, value)
    }

    @Test
    fun `pas a pas - les bornes ne sont pas depassees`() {
        stepper()
        repeat(5) { compose.onNodeWithContentDescription("Diminuer").performClick() }
        assertEquals(-2, value)
    }

    @Test
    @Config(qualifiers = "fr-w227dp-h400dp")
    fun `choix - toucher enregistre et coche sans fermer, la coche du bas revient`() {
        choice()
        compose.onNodeWithText("Hanafi").performClick()
        pass(3_000)
        assertEquals(1, value)
        assertEquals(0, done)
        compose.onNodeWithText("Hanafi").assertIsSelected()
        compose.onNodeWithContentDescription("Valider").performClick()
        pass(3_000)
        assertEquals(1, done)
    }

    @Test
    @Config(qualifiers = "en-w227dp-h227dp-round")
    fun `anglais - Confirm`() {
        stepper()
        compose.onNodeWithContentDescription("Confirm").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w192dp-h192dp-round")
    fun `petite montre - les trois boutons sont a l'ecran`() {
        stepper()
        listOf("Diminuer", "Valider", "Augmenter").forEach { compose.onNodeWithContentDescription(it).assertIsDisplayed() }
    }
}
