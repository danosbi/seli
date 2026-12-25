package tech.bagaly.seli.settings

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Règle de version (01/12/2026, complétée le 12/12, docs/publication.md) : même numéro MAJEUR.MINEUR.CORRECTIF pour
 * l'appli de la montre, le cadran et l'appli du téléphone. La montre et le téléphone partagent la fiche Play, donc
 * chacun son versionCode : base × 10 + 1 pour la montre, base × 10 pour le téléphone. Le cadran (autre fiche) garde
 * base = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF. Un oubli dans l'un des trois build.gradle.kts fait échouer ce test.
 */
class VersionRuleTest {

    private fun text(path: String) = File(path).readText()

    private fun version(path: String): String =
        Regex("val SELI_VERSION = \"(\\d+\\.\\d+\\.\\d+)\"").find(text(path))!!.groupValues[1]

    @Test
    fun `appli, cadran et telephone - meme version`() {
        val app = version("build.gradle.kts")
        assertEquals(app, version("../../../faces/seli/app/build.gradle.kts"))
        assertEquals(app, version("../phone/build.gradle.kts"))
        assertEquals("1.2.0", app)
    }

    @Test
    fun `montre et telephone - versionCode distincts`() {
        assertTrue(text("build.gradle.kts").contains("(a * 10_000 + b * 100 + c) * 10 + 1 }"))
        assertTrue(text("../phone/build.gradle.kts").contains("(a * 10_000 + b * 100 + c) * 10 }"))
        assertTrue(text("../../../faces/seli/app/build.gradle.kts").contains("a * 10_000 + b * 100 + c }"))
    }
}
