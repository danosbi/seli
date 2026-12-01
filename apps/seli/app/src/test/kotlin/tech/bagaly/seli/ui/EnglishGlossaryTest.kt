package tech.bagaly.seli.ui

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Termes anglais décidés par Daouda le 01/12 (glossaire) : « Makkah » partout (jamais « Mecca ») et « Battle of
 * Badr » avec une majuscule (nom propre).
 */
class EnglishGlossaryTest {

    private val xml = File("src/main/res/values-en/strings.xml").readText()

    @Test
    fun `Makkah partout, jamais Mecca`() {
        assertTrue("Mecca" !in xml, "« Mecca » à remplacer par « Makkah »")
        assertTrue("Makkah" in xml)
    }

    @Test
    fun `Battle of Badr avec majuscule`() {
        val badr = Regex("<string name=\"ramadan_note_badr\">(.*?)</string>").find(xml)!!.groupValues[1]
        assertEquals("Battle of Badr", badr)
        assertTrue("battle of Badr" !in xml)
    }
}
