package tech.bagaly.seli.core.calc

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.CalculationParameters

/**
 * Méthodes de calcul proposées (cahier des charges, section 4.2).
 *
 * Les méthodes qui existent dans Adhan reprennent ses paramètres tels quels (angles, ajustements
 * de méthode, arrondi). Les autres sont construites avec `CalculationMethod.OTHER` et leurs angles.
 *
 * [verified] = faux : valeurs du cahier marquées « à vérifier » sur les calendriers officiels
 * (Maroc, Algérie, Tunisie). À confirmer avec Daouda avant la sortie (cahier 16.4 et 18.10).
 */
enum class Method(
    val id: String,
    private val adhan: CalculationMethod,
    private val fajrAngleOther: Double = 0.0,
    private val ishaAngleOther: Double = 0.0,
    val verified: Boolean = true,
) {
    MF12("mf12", CalculationMethod.OTHER, 12.0, 12.0),
    FR15("fr15", CalculationMethod.OTHER, 15.0, 15.0),
    GMP18("gmp18", CalculationMethod.OTHER, 18.0, 18.0),
    MWL("mwl", CalculationMethod.MUSLIM_WORLD_LEAGUE),
    UMM_AL_QURA("ummalqura", CalculationMethod.UMM_AL_QURA),
    EGYPT("egypt", CalculationMethod.EGYPTIAN),
    KARACHI("karachi", CalculationMethod.KARACHI),
    ISNA("isna", CalculationMethod.NORTH_AMERICA),
    MOONSIGHTING("moonsighting", CalculationMethod.MOON_SIGHTING_COMMITTEE),
    MAROC("maroc", CalculationMethod.OTHER, 19.0, 17.0, verified = false),
    ALGERIE("algerie", CalculationMethod.OTHER, 18.0, 17.0, verified = false),
    TUNISIE("tunisie", CalculationMethod.OTHER, 18.0, 18.0, verified = false),
    DUBAI("dubai", CalculationMethod.DUBAI),
    QATAR("qatar", CalculationMethod.QATAR),
    KUWAIT("kuwait", CalculationMethod.KUWAIT),
    SINGAPORE("singapore", CalculationMethod.SINGAPORE),
    TURKEY("turkey", CalculationMethod.TURKEY),

    /** Angles saisis par l'utilisateur ([CalcSettings.customFajrAngle], [CalcSettings.customIshaAngle]). */
    CUSTOM("custom", CalculationMethod.OTHER);

    /** Paramètres Adhan de base, avant madhab, hautes latitudes et ajustements de l'utilisateur. */
    fun baseParameters(customFajr: Double, customIsha: Double): CalculationParameters = when {
        this == CUSTOM -> CalculationParameters(fajrAngle = customFajr, ishaAngle = customIsha)
        adhan == CalculationMethod.OTHER ->
            CalculationParameters(fajrAngle = fajrAngleOther, ishaAngle = ishaAngleOther)
        else -> adhan.parameters
    }

    /** Vrai si l'Icha est un intervalle fixe après le Maghrib (Umm al-Qura, Qatar). */
    val ishaIsInterval: Boolean get() = baseParameters(0.0, 0.0).ishaInterval > 0

    companion object {
        fun fromId(id: String?): Method? = entries.firstOrNull { it.id == id }
    }
}
