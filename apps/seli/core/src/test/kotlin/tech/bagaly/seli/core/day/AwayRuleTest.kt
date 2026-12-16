package tech.bagaly.seli.core.day

import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AwayRuleTest {
    @Test
    fun `accueil apres un quart d'heure, ou apres un redemarrage`() {
        assertFalse(AwayRule.home(0))
        assertFalse(AwayRule.home(14 * 60_000L))
        assertTrue(AwayRule.home(15 * 60_000L))
        assertTrue(AwayRule.home(-1))
    }
}
