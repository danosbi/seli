package tech.bagaly.seli.core.sync

/**
 * Proposer l'appli du téléphone depuis la montre : règle commune à toutes les applis de Daouda (décision du 14/12,
 * `temps-visible/docs/regle-appli-telephone.md`). Proposer, jamais insister ; le choix reste à l'utilisateur.
 */
object PhoneAppRule {

    /** Type du téléphone jumelé, tel que le dit le système de la montre. */
    enum class PhoneType { ANDROID, IPHONE, NONE, UNKNOWN }

    /** Les trois endroits de la règle commune, plus l'écran « Caler sur ma mosquée » propre à Seli. */
    enum class Place {
        /** Dernière page de l'accueil : « Ouvrir sur le téléphone » et « Plus tard » (pas un refus). */
        ONBOARDING,

        /** Écran du jour, ligne juste avant Réglages : la page a « Ne plus proposer ». */
        HOME,

        /** Réglages, toujours sauf iPhone ou pas de téléphone : on y revient quand on change d'avis. */
        SETTINGS,

        /**
         * « Caler sur ma mosquée » (décision de Daouda du 14/12, propre à Seli) : une phrase, sans bouton, sur l'import
         * du calendrier de l'année, que seule l'appli du téléphone sait faire. Installée : où l'importer ; pas
         * installée : qu'elle existe, sauf après « Ne plus proposer ».
         */
        MOSQUE,

        /**
         * Premier écran de l'accueil (16/12) : « Configurer sur le téléphone », que l'appli y soit déjà (elle s'ouvre sur
         * « Configurer Seli pour votre montre ») ou pas encore (sa fiche Play, puis la suite). Un choix parmi trois, à côté
         * de la position et de la ville.
         */
        SETUP,
    }

    enum class Display {
        /** Rien du tout. */
        NOTHING,

        /** Ligne ou page qui propose d'ouvrir la fiche sur le téléphone (une phrase seule dans « Caler sur ma mosquée »). */
        PROPOSE,

        /** « Installée sur le téléphone » (Réglages, et « Caler sur ma mosquée » : où importer le calendrier). */
        INSTALLED,
    }

    /**
     * @param installed appli trouvée sur le téléphone (capacité Data Layer) ; null si la requête a échoué ou duré plus
     *   de 3 s : par prudence, on ne propose rien.
     * @param declined l'utilisateur a répondu « Ne plus proposer » (réglage local de la montre, jamais synchronisé).
     */
    fun display(place: Place, type: PhoneType, installed: Boolean?, declined: Boolean): Display {
        if (type != PhoneType.ANDROID || installed == null) return Display.NOTHING
        if (place == Place.SETUP) return if (installed || !declined) Display.PROPOSE else Display.NOTHING
        if (installed) return if (place == Place.SETTINGS || place == Place.MOSQUE) Display.INSTALLED else Display.NOTHING
        return when (place) {
            Place.SETTINGS -> Display.PROPOSE
            Place.ONBOARDING, Place.HOME, Place.MOSQUE, Place.SETUP -> if (declined) Display.NOTHING else Display.PROPOSE
        }
    }
}
