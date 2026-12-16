package tech.bagaly.seli.core.sync

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.sync.PhoneAppRule.Display
import tech.bagaly.seli.core.sync.PhoneAppRule.PhoneType
import tech.bagaly.seli.core.sync.PhoneAppRule.Place
import kotlin.test.assertEquals

/** Règle du 14/12 (temps-visible/docs/regle-appli-telephone.md), endroit par endroit. */
class PhoneAppRuleTest {

    private fun display(place: Place, type: PhoneType = PhoneType.ANDROID, installed: Boolean? = false, declined: Boolean = false) =
        PhoneAppRule.display(place, type, installed, declined)

    @Test
    fun `iPhone, pas de telephone ou type inconnu - rien nulle part`() {
        for (type in listOf(PhoneType.IPHONE, PhoneType.NONE, PhoneType.UNKNOWN)) {
            for (place in Place.entries) {
                for (installed in listOf(true, false, null)) {
                    assertEquals(Display.NOTHING, display(place, type, installed), "$type $place $installed")
                }
            }
        }
    }

    @Test
    fun `requete sans reponse - rien nulle part, par prudence`() {
        for (place in Place.entries) assertEquals(Display.NOTHING, display(place, installed = null))
    }

    @Test
    fun `Android sans l'appli - tous les endroits`() {
        for (place in Place.entries) assertEquals(Display.PROPOSE, display(place))
    }

    @Test
    fun `appli installee - Installee dans Reglages et Caler sur ma mosquee seulement`() {
        assertEquals(Display.NOTHING, display(Place.ONBOARDING, installed = true))
        assertEquals(Display.NOTHING, display(Place.HOME, installed = true))
        assertEquals(Display.INSTALLED, display(Place.SETTINGS, installed = true))
        assertEquals(Display.INSTALLED, display(Place.MOSQUE, installed = true))
    }

    @Test
    fun `Ne plus proposer - l'accueil, la fin de la prise en main et la mosquee n'en parlent plus, Reglages oui`() {
        assertEquals(Display.NOTHING, display(Place.ONBOARDING, declined = true))
        assertEquals(Display.NOTHING, display(Place.HOME, declined = true))
        assertEquals(Display.NOTHING, display(Place.MOSQUE, declined = true))
        assertEquals(Display.INSTALLED, display(Place.MOSQUE, installed = true, declined = true))
        assertEquals(Display.PROPOSE, display(Place.SETTINGS, declined = true))
        assertEquals(Display.INSTALLED, display(Place.SETTINGS, installed = true, declined = true))
    }

    @Test
    fun `premier ecran de l'accueil - propose aussi quand l'appli est deja sur le telephone`() {
        assertEquals(Display.PROPOSE, display(Place.SETUP))
        assertEquals(Display.PROPOSE, display(Place.SETUP, installed = true))
        assertEquals(Display.PROPOSE, display(Place.SETUP, installed = true, declined = true))
        assertEquals(Display.NOTHING, display(Place.SETUP, declined = true))
    }
}
