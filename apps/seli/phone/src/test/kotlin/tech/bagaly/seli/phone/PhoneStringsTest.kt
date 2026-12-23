package tech.bagaly.seli.phone

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Chaînes de l'appli du téléphone : celles qu'elle partage avec la montre (noms des prières, méthodes, réglages…)
 * restent identiques, mot pour mot (glossaire) ; typographie française (espace insécable U+00A0, règle de la montre).
 */
class PhoneStringsTest {

    private fun strings(path: String): Map<String, String> =
        Regex("<(string|plurals|string-array) name=\"([a-z_0-9]+)\"[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
            .findAll(File(path).readText()).associate { it.groupValues[2] to it.groupValues[3] }

    @Test
    fun `chaines communes - identiques a la montre, dans chaque langue`() {
        for (folder in listOf("values", "values-en", "values-ar", "values-tr", "values-ur")) {
            val phone = strings("src/main/res/$folder/strings.xml")
            val watch = strings("../app/src/main/res/$folder/strings.xml")
            val common = phone.keys intersect watch.keys
            assertTrue(common.size > 100, "$folder : ${common.size} chaînes communes")
            common.forEach { assertEquals(watch[it], phone[it], "$folder/$it") }
        }
    }

    @Test
    fun `toutes les chaines traduisibles, dans chaque langue`() {
        val fr = Regex("<(string|plurals) name=\"([a-z_0-9]+)\"(?![^>]*translatable=\"false\")")
            .findAll(File("src/main/res/values/strings.xml").readText()).map { it.groupValues[2] }.toSet()
        for (lang in listOf("en", "ar", "tr", "ur")) assertEquals(emptySet(), fr - strings("src/main/res/values-$lang/strings.xml").keys, lang)
    }

    @Test
    fun `chaines francaises - espaces insecables`() {
        val xml = File("src/main/res/values/strings.xml").readText()
        val texts = Regex("<(string|item)\\b[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.groupValues[2] }.toList()
        val bad = texts.filter { t -> Regex(" [:;!?](\\s|$)").containsMatchIn(t) || t.contains("« ") || t.contains(" »") || t.contains(" ") }
        assertTrue(bad.isEmpty(), "espace ordinaire à remplacer : $bad")
    }
}
