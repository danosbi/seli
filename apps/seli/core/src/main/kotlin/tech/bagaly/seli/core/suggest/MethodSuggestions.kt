package tech.bagaly.seli.core.suggest

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tech.bagaly.seli.core.calc.Method
import java.util.Locale

/**
 * Suggestion de méthode pour un pays (cahier 4.3).
 *
 * @property suggested méthode présélectionnée, ou null quand il n'y a pas de norme unique (France).
 * @property alternatives méthodes à proposer en tête de liste.
 * @property sideBySide vrai → l'onboarding montre les [alternatives] côte à côte, avec l'heure du Fajr
 *   et de l'Icha du jour, sans présélection (« Quelle est la méthode de votre mosquée ? »).
 */
data class MethodSuggestion(
    val suggested: Method?,
    val alternatives: List<Method>,
    val sideBySide: Boolean,
) {
    /** Toutes les méthodes, la suggestion et les alternatives d'abord, la personnalisée à la fin. */
    val ordered: List<Method>
        get() = (listOfNotNull(suggested) + alternatives + Method.entries.filter { it != Method.CUSTOM } + Method.CUSTOM)
            .distinct()
}

/** Table pays → méthode, lue dans `suggestions.json` (fichier de configuration, facile à corriger). */
class MethodSuggestions internal constructor(private val table: Table) {

    @Serializable
    internal data class Entry(
        val suggested: String? = null,
        val alternatives: List<String> = emptyList(),
        val sideBySide: Boolean = false,
    )

    @Serializable
    internal data class Table(val default: Entry, val countries: Map<String, Entry>)

    fun forCountry(countryCode: String?): MethodSuggestion {
        val code = countryCode?.uppercase(Locale.ROOT)
        val e = table.countries[code] ?: table.default
        return MethodSuggestion(
            suggested = e.suggested?.let { requireNotNull(Method.fromId(it)) { "méthode inconnue : $it" } },
            alternatives = e.alternatives.map { requireNotNull(Method.fromId(it)) { "méthode inconnue : $it" } },
            sideBySide = e.sideBySide,
        )
    }

    /** Codes pays présents dans la table (pour les tests). */
    val countries: Set<String> get() = table.countries.keys

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String) = MethodSuggestions(json.decodeFromString(Table.serializer(), text))

        /** Table livrée avec l'appli. */
        val bundled: MethodSuggestions by lazy {
            val text = MethodSuggestions::class.java
                .getResourceAsStream("/tech/bagaly/seli/core/suggestions.json")!!
                .bufferedReader().use { it.readText() }
            parse(text)
        }
    }
}
