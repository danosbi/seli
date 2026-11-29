package tech.bagaly.seli

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration

/**
 * Applique la langue choisie dans l'appli (réglage par appli d'Android 13) à un contexte.
 *
 * Quand le système démarre l'appli pour une complication ou la tuile, sans passer par l'écran, les
 * ressources sortaient dans la langue de la montre (essayé sur Wear OS 6) : les services s'en servent
 * dans `attachBaseContext`.
 */
fun Context.withAppLocale(): Context {
    val locales = getSystemService(LocaleManager::class.java)?.applicationLocales
    if (locales == null || locales.isEmpty || resources.configuration.locales == locales) return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocales(locales) })
}
