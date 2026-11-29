package tech.bagaly.seli.core.suggest

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.calc.Method
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cahier des charges, section 4.3 : suggestion par pays. */
class MethodSuggestionsTest {

    private val table = MethodSuggestions.bundled

    @Test
    fun `France - aucune presélection, 12, 15 et 18 degres cote a cote`() {
        val fr = table.forCountry("FR")
        assertNull(fr.suggested)
        assertTrue(fr.sideBySide)
        assertEquals(listOf(Method.MF12, Method.FR15, Method.GMP18), fr.alternatives)
    }

    @Test
    fun `Mali, Senegal, Cote d'Ivoire - Ligue islamique mondiale, puis 15 degres et Egypte`() {
        for (cc in listOf("ML", "SN", "CI", "ml")) {
            val s = table.forCountry(cc)
            assertEquals(Method.MWL, s.suggested, cc)
            assertEquals(listOf(Method.FR15, Method.EGYPT), s.alternatives, cc)
            assertFalse(s.sideBySide)
        }
    }

    @Test
    fun `Maghreb - methode nationale puis MWL`() {
        assertEquals(Method.MAROC, table.forCountry("MA").suggested)
        assertEquals(Method.ALGERIE, table.forCountry("DZ").suggested)
        assertEquals(Method.TUNISIE, table.forCountry("TN").suggested)
        assertEquals(listOf(Method.MWL), table.forCountry("MA").alternatives)
    }

    @Test
    fun `Arabie saoudite - Umm al-Qura, autre pays ou inconnu - MWL`() {
        assertEquals(Method.UMM_AL_QURA, table.forCountry("SA").suggested)
        assertEquals(Method.MWL, table.forCountry("DE").suggested)
        assertEquals(Method.MWL, table.forCountry(null).suggested)
    }

    @Test
    fun `liste complete - suggestion en tete, personnalisee a la fin, sans doublon`() {
        val ordered = table.forCountry("ML").ordered
        assertEquals(listOf(Method.MWL, Method.FR15, Method.EGYPT), ordered.take(3))
        assertEquals(Method.CUSTOM, ordered.last())
        assertEquals(Method.entries.size, ordered.size)
        assertEquals(listOf(Method.MF12, Method.FR15, Method.GMP18), table.forCountry("FR").ordered.take(3))
    }

    @Test
    fun `tous les ids du fichier existent`() {
        for (cc in table.countries) table.forCountry(cc) // lève une exception si un id est inconnu
    }
}
