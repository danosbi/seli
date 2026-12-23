package tech.bagaly.seli.core.text

import org.junit.jupiter.api.Test
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.test.assertEquals

/** Langues affichées et chiffres (décision du 23/12/2026). */
class LanguagesTest {
    private fun l(vararg tags: String) = tags.map(Locale::forLanguageTag)
    private fun clock(locale: Locale) =
        DateTimeFormatter.ofPattern("HH:mm", locale).localDigits(locale).format(LocalTime.of(12, 34))

    @Test
    fun `langue affichee - la premiere que Seli connait, sinon le francais`() {
        assertEquals("tr", Languages.shown(l("tr-TR", "en-GB")).language)
        assertEquals("en", Languages.shown(l("es-ES", "en-GB")).language)
        assertEquals("fr", Languages.shown(l("es-ES")).language)
        assertEquals("ar", Languages.shown(l("ar-EG")).language)
    }

    @Test
    fun `arabe choisi dans l'appli - le pays de la montre est garde`() {
        assertEquals("ar-MA", Languages.shown(l("ar"), l("fr-FR", "ar-MA")).toLanguageTag())
        assertEquals("ar", Languages.shown(l("ar"), l("fr-FR")).toLanguageTag())
    }

    @Test
    fun `chiffres - orientaux, ourdous, occidentaux`() {
        val ar = l("ar-EG").first()
        val ur = l("ur-PK").first()
        assertEquals("١٢:٣٤", clock(Languages.withDigits(ar, Digits.EASTERN)))
        assertEquals("12:34", clock(Languages.withDigits(ar, Digits.WESTERN)))
        assertEquals("۱۲:۳۴", clock(Languages.withDigits(ur, Digits.EASTERN)))
        assertEquals("12:34", clock(Languages.withDigits(ur, Digits.WESTERN)))
    }

    @Test
    fun `chiffres - sans effet en francais, anglais et turc`() {
        for (tag in listOf("fr-FR", "en-US", "tr-TR")) {
            val locale = l(tag).first()
            assertEquals(locale, Languages.withDigits(locale, Digits.EASTERN))
            assertEquals("12:34", clock(locale))
        }
    }

    @Test
    fun `nombre signe`() {
        assertEquals("−4", signed(-4, Locale.FRANCE))
        assertEquals("+5", signed(5, Locale.forLanguageTag("tr-TR")))
        assertEquals("\u2066−٤\u2069", signed(-4, Languages.withDigits(l("ar").first(), Digits.EASTERN)))
    }
}
