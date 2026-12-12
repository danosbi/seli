package tech.bagaly.seli.core.sync

/**
 * Chemins de la Wearable Data Layer entre la montre et l'appli compagnon (décision du 12/12). Tout passe par le
 * Bluetooth des deux appareils, sans Internet. Les deux applis ont le même paquet et la même clé (exigé par Google).
 */
object SyncPaths {
    /** Donnée publiée par la montre : réglages ([SettingsCodec]), version de l'appli, résumé du calendrier. */
    const val STATE = "/seli/state"

    /** Message du téléphone : champs de réglages modifiés ([SettingsCodec.patch]). */
    const val SETTINGS = "/seli/settings"

    /** Message du téléphone : calendrier de la mosquée ([tech.bagaly.seli.core.timetable.MosqueTimetable.encode]), vide pour le retirer. */
    const val TIMETABLE = "/seli/timetable"

    /** Message du téléphone : « republie ton état » (ouverture de l'appli compagnon). */
    const val HELLO = "/seli/hello"

    /**
     * Capacité déclarée par l'appli de la montre (res/values/wear.xml) : le téléphone sait ainsi sur quelle montre
     * Seli est installée.
     */
    const val CAPABILITY_WATCH = "seli_watch"

    /** Clés de la donnée [STATE]. */
    const val KEY_SETTINGS = "settings"
    const val KEY_VERSION = "version"
    const val KEY_TIMETABLE = "timetable"
    const val KEY_UPDATED = "updated"
}
