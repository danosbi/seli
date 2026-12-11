package tech.bagaly.seli.core.settings

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.geo.Place
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Carte « Vous avez changé de fuseau horaire » (décision du 05/12) : quand la montre change de fuseau. */
class ZoneChangedTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val bamako = ZoneId.of("Africa/Bamako")
    private val niort = Place(46.3237, -0.4588, paris, "Niort", "FR")
    private val base = SeliSettings(onboardingDone = true, methodConfirmed = true, place = niort, zoneAcknowledged = "Europe/Paris")
    private val winter = Instant.parse("2026-12-11T12:00:00Z")

    @Test
    fun `montre partie dans un autre fuseau - carte`() {
        assertTrue(base.zoneChanged(bamako, winter))
    }

    @Test
    fun `meme decalage que le lieu - pas de carte`() {
        assertFalse(base.zoneChanged(paris, winter))
        assertFalse(base.zoneChanged(ZoneId.of("Europe/Brussels"), winter), "Paris ↔ Bruxelles")
    }

    @Test
    fun `Garder Niort a Bamako - plus de carte a Bamako`() {
        val kept = base.copy(zoneAcknowledged = "Africa/Bamako")
        assertFalse(kept.zoneChanged(bamako, winter))
    }

    /** Recette finale du 11/12 : la carte revenait à Paris après « Garder » à Bamako. */
    @Test
    fun `Garder Niort a Bamako puis retour a Paris - pas de carte`() {
        val kept = base.copy(zoneAcknowledged = "Africa/Bamako")
        assertFalse(kept.zoneChanged(paris, winter))
        // Ailleurs que Paris et Bamako, la carte revient.
        assertTrue(kept.zoneChanged(ZoneId.of("Europe/Istanbul"), winter))
    }

    @Test
    fun `lieu a Bamako, montre a Paris - carte`() {
        val there = base.copy(place = niort.copy(zoneId = bamako, name = "Bamako", countryCode = "ML"), zoneAcknowledged = "Africa/Bamako")
        assertTrue(there.zoneChanged(paris, winter))
    }

    @Test
    fun `accueil pas fini ou pas de lieu - pas de carte`() {
        assertFalse(base.copy(onboardingDone = false).zoneChanged(bamako, winter))
        assertFalse(base.copy(place = null).zoneChanged(bamako, winter))
    }
}
