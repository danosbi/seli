package tech.bagaly.seli.core.sync

/**
 * Chemins de la Wearable Data Layer entre la montre et l'appli compagnon (décision du 12/12). Tout passe par les
 * services Google pour montres (Bluetooth, ou Wi-Fi par Google), sans permission réseau pour Seli. Les deux applis
 * ont le même paquet et la même clé (exigé par Google).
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
     * Message du téléphone : « Configurer Seli pour votre montre » est terminé (16/12). La montre, en attente dans son
     * accueil, passe alors toute seule à la suite.
     */
    const val SETUP_DONE = "/seli/setup-done"

    /**
     * Adresse ouverte sur le téléphone par la montre (« Ouvrir sur le téléphone ») : la page « Configurer Seli pour
     * votre montre ». Elle n'ouvre qu'une page de l'appli, sans rien changer.
     */
    const val SETUP_LINK = "seli://configurer"

    /**
     * Capacité déclarée par l'appli de la montre (res/values/wear.xml) : le téléphone sait ainsi sur quelle montre
     * Seli est installée.
     */
    const val CAPABILITY_WATCH = "seli_watch"

    /**
     * Capacité déclarée par l'appli du téléphone (res/values/wear.xml du module phone) : la montre sait ainsi si
     * l'appli compagnon est installée, et ne propose de l'installer que si elle ne l'est pas (décision du 13/12).
     */
    const val CAPABILITY_PHONE = "seli_phone"

    /** Clés de la donnée [STATE]. */
    const val KEY_SETTINGS = "settings"
    const val KEY_VERSION = "version"
    const val KEY_TIMETABLE = "timetable"

    /**
     * Numéros des dernières demandes du téléphone traitées par la montre, dans l'ordre, séparés par « ; », chacun suivi
     * de sa marque s'il n'a pas été appliqué ([SyncMessage.outcomes]).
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
     * Marque d'une demande refusée par la montre (calendrier illisible, champ ou valeur inconnus d'une version plus
     * ancienne) : le téléphone ne doit pas la croire faite (revue du 12/12).
     */
    const val REFUSED = "!"

    /** Marque d'une demande que la montre n'a pas pu enregistrer (stockage plein) : réessayer suffit. */
    const val NOT_SAVED = "!w"

    /**
     * Nombre de demandes dont la montre garde le résultat : la Data Layer peut ne transmettre que le dernier état, et
     * l'écho d'une demande ne doit pas masquer le refus de la précédente (revue du 12/12, 3e tour).
     */
    const val RECENT = 32

    /** [recent] (« a;b!;c ») avec le résultat de la demande [id] ajouté à la fin ([mark] : "", [REFUSED], [NOT_SAVED]). */
    fun record(recent: String, id: String, mark: String): String =
        (recent.split(';').filter { it.isNotEmpty() } + (id + mark)).takeLast(RECENT).joinToString(";")

    /** Résultat de chaque demande de [recent] : numéro → marque ("" si appliquée). */
    fun outcomes(recent: String): Map<String, String> = recent.split(';').filter { it.isNotEmpty() }.associate { e ->
        when {
            e.endsWith(NOT_SAVED) -> e.removeSuffix(NOT_SAVED) to NOT_SAVED
            e.endsWith(REFUSED) -> e.removeSuffix(REFUSED) to REFUSED
            else -> e to ""
        }
    }

    fun wrap(id: String, body: String): String = "$id\n$body"

    /** Numéro et contenu ; sans saut de ligne, numéro vide et tout le texte en contenu. */
    fun unwrap(text: String): Pair<String, String> {
        val cut = text.indexOf('\n')
        // Numéro réduit aux lettres, chiffres et tirets : « ; » et « ! » servent de séparateur et de marques.
        return if (cut < 0) "" to text else text.substring(0, cut).filter { it.isLetterOrDigit() || it == '-' }.take(40) to text.substring(cut + 1)
    }
}
