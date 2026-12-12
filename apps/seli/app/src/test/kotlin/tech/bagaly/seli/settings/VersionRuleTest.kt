package tech.bagaly.seli.settings

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals

/**
 * Règle de version (01/12/2026, docs/publication.md) : même numéro MAJEUR.MINEUR.CORRECTIF pour l'appli et le
 * cadran, versionCode = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF. Un oubli dans l'un des deux build.gradle.kts
 * ferait échouer ce test.
 */
class VersionRuleTest {

    private fun version(path: String): String =
        Regex("val SELI_VERSION = \"(\\d+\\.\\d+\\.\\d+)\"").find(File(path).readText())!!.groupValues[1]

    @Test
    fun `appli et cadran - meme version`() {
        val app = version("build.gradle.kts")
        val face = version("../../../faces/seli/app/build.gradle.kts")
        assertEquals(app, face)
        assertEquals("1.0.1", app)
    }
}
