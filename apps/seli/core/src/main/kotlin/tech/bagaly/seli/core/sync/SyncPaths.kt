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

    /**
     * Numéro de la dernière demande du téléphone traitée par la montre ([SyncMessage]), suivi de
     * [SyncMessage.REFUSED] si la montre n'a pas pu l'appliquer.
     */
    const val KEY_UPDATED = "updated"
}

/**
 * Message du téléphone : numéro de la demande, saut de ligne, contenu. La montre renvoie ce numéro dans son état
 * ([SyncPaths.KEY_UPDATED]) une fois la demande traitée : le téléphone sait ainsi que son changement est pris en compte
 * (revue du 12/12 : sans cet écho, un changement perdu restait affiché comme fait).
 */
object SyncMessage {
    /**
     * Marque d'une demande refusée par la montre (calendrier illisible, champ inconnu d'une version plus ancienne,
     * écriture impossible) : le téléphone ne doit pas la croire faite (revue du 12/12).
     */
    const val REFUSED = "!"

    fun wrap(id: String, body: String): String = "$id\n$body"

    /** Numéro et contenu ; sans saut de ligne, numéro vide et tout le texte en contenu. */
    fun unwrap(text: String): Pair<String, String> {
        val cut = text.indexOf('\n')
        return if (cut < 0) "" to text else text.substring(0, cut).trim().take(40) to text.substring(cut + 1)
    }
}
