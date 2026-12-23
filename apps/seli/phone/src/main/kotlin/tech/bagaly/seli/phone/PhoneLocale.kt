package tech.bagaly.seli.phone

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import tech.bagaly.seli.core.text.Digits
import tech.bagaly.seli.core.text.Languages
import java.util.Locale

/**
 * Langue affichée par l'appli du téléphone : la première de l'appareil que Seli connaît, sinon le français, avec les
 * chiffres choisis (arabe, ourdou). Dates, chiffres et sens de lecture suivent les textes, comme sur la montre.
 */
fun Context.withAppLocale(): Context {
    val current = resources.configuration.locales
    val system = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getSystemService(LocaleManager::class.java)?.systemLocales?.list().orEmpty()
    } else {
        emptyList()
    }
    val shown = Languages.shown(current.list(), system, digits)
    if (shown == current[0]) return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocales(LocaleList(shown)) })
}

private fun LocaleList.list(): List<Locale> = (0 until size()).map(::get)

private const val PREFS = "affichage"
private const val KEY_DIGITS = "chiffres"

/** Chiffres de l'appli du téléphone (arabe et ourdou) ; la montre a son propre réglage, comme pour la langue. */
var Context.digits: Digits
    get() = getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DIGITS, null)
        ?.let { name -> Digits.entries.firstOrNull { it.name == name } } ?: Digits.AUTO
    set(value) = getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DIGITS, value.name).apply()
