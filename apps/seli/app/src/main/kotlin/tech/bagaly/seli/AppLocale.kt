package tech.bagaly.seli

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/** Langues des textes ; la première (values/) sert quand la montre est dans une autre langue. */
private val LANGUAGES = listOf("fr", "en")

/**
 * Applique la langue choisie dans l'appli (réglage par appli d'Android 13) à un contexte.
 *
 * Quand le système démarre l'appli pour une complication ou la tuile, sans passer par l'écran, les
 * ressources sortaient dans la langue de la montre (essayé sur Wear OS 6) : les services s'en servent
 * dans `attachBaseContext`.
 *
 * Montre en arabe, en turc… : les textes sortent en français ; les dates, les chiffres et le sens de lecture aussi
 * (revue du 11/12 : « Ramadan · jour ١ » et un écran en miroir sur une montre en arabe).
 */
fun Context.withAppLocale(): Context {
    val current = resources.configuration.locales
    val chosen = getSystemService(LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }
    val shown = readable(chosen ?: current)
    if (shown == current) return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocales(shown) })
}

/** [locales] si ses textes existent ; sinon la première langue de la liste qui a des textes, ou le français. */
internal fun readable(locales: LocaleList): LocaleList {
    val all = (0 until locales.size()).map(locales::get)
    if (all.first().language in LANGUAGES) return locales
    return LocaleList(all.firstOrNull { it.language in LANGUAGES } ?: Locale.FRANCE)
}
