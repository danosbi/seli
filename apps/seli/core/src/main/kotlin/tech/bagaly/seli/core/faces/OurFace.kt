package tech.bagaly.seli.core.faces

/** Version d'Android des montres Wear OS 4 et Wear OS 5. */
private const val WEAR_OS_4 = 33
private const val WEAR_OS_5 = 34

/**
 * Nos cadrans montrés dans l'écran « Cadrans » de la montre et du téléphone (décision du 25/12/2026), dans l'ordre affiché :
 * celui de Seli, gratuit, puis les cadrans payants, qui marchent aussi sans Seli.
 *
 * C'est le seul endroit à changer pour en ajouter ou en retirer un. Règle : ne garder ici que des cadrans **publiés** en même
 * temps que cette version de Seli, sinon leur ligne ouvre une fiche Play vide. L'Anneau 24 h n'y est pas : il n'est pas publié.
 */
enum class OurFace(
    /** Fin du nom de paquet, à déclarer aussi dans `<queries>` du manifeste de la montre. */
    private val packageSuffix: String,
    val isPaid: Boolean = true,
    /** Version d'Android la plus ancienne où le cadran s'installe. */
    val minimumSdk: Int = WEAR_OS_5,
) {
    SELI("seli", isPaid = false, minimumSdk = WEAR_OS_4),
    HANDS("aiguilles", minimumSdk = WEAR_OS_4),
    PEBBLE("galet"),
    SNOW("neige"),
    PRISTINE_SNOW("neigepure"),
    SNOW_ON_ICE("neigeglace"),
    DIGITAL_SNOW("neigechiffres"),
    SAND("sable"),
    FINE_SAND("sablefin"),
    SCULPTED_SAND("sablesculpte"),
    DIGITAL_SAND("sablechiffres"),
    WATER("eau"),
    DIGITAL_WATER("eauchiffres"),
    MOSAIC("mosaique"),
    BIG_DATE("grandedate"),
    CHRONO("chrono"),
    ;

    val packageName: String get() = PACKAGE_PREFIX + packageSuffix

    /**
     * Fiche Play du cadran, à ouvrir avec [PLAY_STORE]. Une adresse https plutôt que « market:// » : sur un téléphone Honor,
     * celle-ci ouvrait la boutique Honor.
     */
    val playPage: String get() = "https://play.google.com/store/apps/details?id=$packageName"

    val needsWearOs5: Boolean get() = minimumSdk >= WEAR_OS_5

    companion object {
        /** Début du nom de paquet de tous nos cadrans. */
        const val PACKAGE_PREFIX = "tech.bagaly.watchface."

        /** Paquet de l'appli Play Store, sur la montre comme sur le téléphone. */
        const val PLAY_STORE = "com.android.vending"

        /** Les cadrans qu'une montre de cette version d'Android peut installer. */
        fun installableOn(sdk: Int): List<OurFace> = entries.filter { sdk >= it.minimumSdk }
    }
}
