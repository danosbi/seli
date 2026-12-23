package tech.bagaly.seli

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import tech.bagaly.seli.core.text.Digits
import tech.bagaly.seli.core.text.Languages
import java.util.Locale

/**
 * Applique la langue choisie dans l'appli (réglage par appli d'Android 13) et les chiffres choisis à un contexte.
 *
 * Quand le système démarre l'appli pour une complication ou la tuile, sans passer par l'écran, les
 * ressources sortaient dans la langue de la montre (essayé sur Wear OS 6) : les services s'en servent
 * dans `attachBaseContext`.
 *
 * Montre dans une langue que Seli n'a pas : les textes sortent en français ; les dates, les chiffres et le sens de
 * lecture aussi (revue du 11/12). Langues de Seli : [Languages.CODES].
 */
fun Context.withAppLocale(): Context {
    val current = resources.configuration.locales
    val manager = getSystemService(LocaleManager::class.java)
    val chosen = manager?.applicationLocales?.takeIf { !it.isEmpty }
    val shown = readable(chosen ?: current, if (chosen == null) null else manager.systemLocales, digits)
    if (shown == current) return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocales(shown) })
}

/** La langue affichée d'abord (voir [Languages.shown]) ; [locales] telles quelles si rien ne change. */
internal fun readable(locales: LocaleList, system: LocaleList? = null, digits: Digits = Digits.AUTO): LocaleList {
    val shown = Languages.shown(locales.list(), system?.list().orEmpty(), digits)
    return if (shown == locales[0]) locales else LocaleList(shown)
}

private fun LocaleList.list(): List<Locale> = (0 until size()).map(::get)

private const val PREFS = "affichage"
private const val KEY_DIGITS = "chiffres"

/**
 * Chiffres choisis pour l'arabe et l'ourdou. Hors des réglages de prière (DataStore) : il faut les lire tout de suite,
 * dans `attachBaseContext`, et ils ne partent pas sur le téléphone, qui a sa propre langue.
 */
var Context.digits: Digits
    get() = getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DIGITS, null)
        ?.let { name -> Digits.entries.firstOrNull { it.name == name } } ?: Digits.AUTO
    set(value) = getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DIGITS, value.name).apply()
