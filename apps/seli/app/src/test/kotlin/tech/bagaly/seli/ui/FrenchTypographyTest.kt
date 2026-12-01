package tech.bagaly.seli.ui

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertTrue

/**
 * Typographie française des chaînes (revue du 01/12, BC25) : espace insécable (U+00A0) avant « : ; ! ? » et à
 * l'intérieur des guillemets, pour qu'un « ? » ne se retrouve jamais seul en début de ligne sur l'écran rond.
 * U+00A0 et non l'espace fine U+202F : la police du cadran (Hanken Grotesk), qui affiche aussi ces textes, ne
 * contient pas U+202F.
 */
class FrenchTypographyTest {

    @Test
    fun `chaines francaises - espaces insecables`() {
        val xml = File("src/main/res/values/strings.xml").readText()
        val texts = Regex("<(string|item)\\b[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.groupValues[2] }.toList()
        assertTrue(texts.size > 200)
        val bad = texts.filter { t ->
            Regex(" [:;!?](\\s|$)").containsMatchIn(t) || t.contains("« ") || t.contains(" »") || t.contains(" ")
        }
        assertTrue(bad.isEmpty(), "espace ordinaire à remplacer : $bad")
    }
}
