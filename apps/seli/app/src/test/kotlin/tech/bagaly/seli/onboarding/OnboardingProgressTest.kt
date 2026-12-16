package tech.bagaly.seli.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.onboarding.OnboardingProgress
import tech.bagaly.seli.ui.onboarding.OnboardingStep
import java.time.ZoneId

/** Reprise de l'accueil là où l'on s'était arrêté (demande du 16/12). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingProgressTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val empty = SeliSettings()
    private val placed = SeliSettings(place = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR"))

    @Test
    fun `rien d'enregistre - depuis le debut`() {
        assertNull(OnboardingProgress.step(app))
        assertEquals(emptyList<OnboardingStep>(), OnboardingProgress.resume(null, empty))
        assertEquals(emptyList<OnboardingStep>(), OnboardingProgress.resume(OnboardingStep.WELCOME, empty))
    }

    @Test
    fun `reprise a une etape - les precedentes sont dessous pour le balayage retour`() {
        assertEquals(
            listOf(OnboardingStep.METHOD, OnboardingStep.ASR, OnboardingStep.REMINDERS),
            OnboardingProgress.resume(OnboardingStep.REMINDERS, placed),
        )
        assertEquals(listOf(OnboardingStep.LOCATED), OnboardingProgress.resume(OnboardingStep.LOCATED, placed))
        assertEquals(listOf(OnboardingStep.PHONE), OnboardingProgress.resume(OnboardingStep.PHONE, empty))
        assertEquals(listOf(OnboardingStep.LOCATING), OnboardingProgress.resume(OnboardingStep.LOCATING, empty))
    }

    @Test
    fun `une etape qui demande un lieu n'est pas reprise sans lieu`() {
        listOf(OnboardingStep.LOCATED, OnboardingStep.METHOD, OnboardingStep.ASR, OnboardingStep.REMINDERS, OnboardingStep.EXACT)
            .forEach { assertEquals(it.name, emptyList<OnboardingStep>(), OnboardingProgress.resume(it, empty)) }
    }

    @Test
    fun `Configurer sur la montre - la premiere etape que le telephone n'a pas remplie`() {
        assertEquals(OnboardingStep.WELCOME, OnboardingProgress.nextOnWatch(empty))
        assertEquals(OnboardingStep.METHOD, OnboardingProgress.nextOnWatch(placed))
        assertEquals(OnboardingStep.ASR, OnboardingProgress.nextOnWatch(placed.copy(methodConfirmed = true)))
    }

    @Test
    fun `etape et fin du telephone gardees, puis effacees a la fin de l'accueil`() {
        OnboardingStep.entries.forEach {
            OnboardingProgress.save(app, it)
            assertEquals(it, OnboardingProgress.step(app))
        }
        OnboardingProgress.setPhoneDone(app, true)
        assertTrue(OnboardingProgress.phoneDone(app).value)
        OnboardingProgress.clear(app)
        assertNull(OnboardingProgress.step(app))
        assertFalse(OnboardingProgress.phoneDone(app).value)
    }
}
