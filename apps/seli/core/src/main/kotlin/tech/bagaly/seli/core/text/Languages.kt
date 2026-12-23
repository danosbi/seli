package tech.bagaly.seli.core.text

import java.text.DecimalFormatSymbols
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale
import kotlin.math.abs

/** Chiffres affichés en arabe et en ourdou (décision du 23/12/2026) ; [AUTO] : l'usage d'Android pour la langue. */
enum class Digits { AUTO, EASTERN, WESTERN }

/** Langues des textes de Seli, montre et téléphone ; la première (values/) sert quand l'appareil en a une autre. */
object Languages {
    val CODES = listOf("fr", "en", "ar", "tr", "ur")

    /** Langues où le choix des chiffres a un sens. */
    private val WITH_DIGITS = setOf("ar", "ur")

    fun hasDigits(locale: Locale): Boolean = locale.language in WITH_DIGITS

    fun isSupported(locale: Locale): Boolean = locale.language in CODES

    /**
     * La langue des textes affichés, parmi les langues de l'appareil ([locales], par préférence), avec les [digits] choisis.
     * [system] : langues de l'appareil quand [locales] vient du réglage de l'appli. « Arabe » choisi dans Seli n'a pas de
     * pays : on reprend celui de l'appareil s'il est dans la même langue (chiffres occidentaux au Maroc, orientaux en Égypte).
     */
    fun shown(locales: List<Locale>, system: List<Locale> = emptyList(), digits: Digits = Digits.AUTO): Locale {
        // La première langue seulement, puis les suivantes : une montre en turc puis anglais affiche le turc.
        val first = locales.firstOrNull(::isSupported) ?: return Locale.FRANCE
        val regional = if (first.country.isEmpty()) system.firstOrNull { it.language == first.language && it.country.isNotEmpty() } else null
        return withDigits(regional ?: first, digits)
    }

    /** [locale] avec les chiffres demandés. L'ourdou a ses propres formes orientales (۴ et non ٤). */
    fun withDigits(locale: Locale, digits: Digits): Locale {
        if (digits == Digits.AUTO || !hasDigits(locale)) return locale
        val system = when {
            digits == Digits.WESTERN -> "latn"
            locale.language == "ur" -> "arabext"
            else -> "arab"
        }
        return Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", system).build()
    }
}

/** Le même format, avec les chiffres de [locale] : java.time écrit toujours 0-9 sans cette précision. */
fun DateTimeFormatter.localDigits(locale: Locale): DateTimeFormatter = withDecimalStyle(DecimalStyle.of(locale))

/** Les chiffres 0-9 de ce texte dans ceux de [locale] (nombre déjà mis en forme). */
fun String.localDigits(locale: Locale): String {
    val zero = DecimalFormatSymbols.getInstance(locale).zeroDigit
    return if (zero == '0') this else map { if (it in '0'..'9') zero + (it - '0') else it }.joinToString("")
}

/**
 * Nombre signé avec le vrai signe moins (U+2212) : « −4 », « +5 », le même partout (recette finale du 11/12). De droite à
 * gauche, le nombre est isolé (U+2066 … U+2069) : le signe passait sinon de l'autre côté des chiffres orientaux.
 */
fun signed(v: Int, locale: Locale): String {
    val text = (if (v < 0) "\u2212" else "+") + abs(v).toString().localDigits(locale)
    return if (Languages.hasDigits(locale)) "\u2066$text\u2069" else text
}
