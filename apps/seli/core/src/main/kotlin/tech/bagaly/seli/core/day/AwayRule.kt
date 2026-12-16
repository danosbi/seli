package tech.bagaly.seli.core.day

/**
 * Retour dans l'appli après une longue absence : l'accueil plutôt que le dernier écran ouvert (demande du 16/12 au soir).
 * Même règle sur la montre et sur le téléphone, sauf pendant la première configuration et la saisie des horaires de la
 * mosquée, qu'on retrouve où on les a laissées.
 */
object AwayRule {
    const val HOME_MS = 15 * 60_000L

    /** Faut-il revenir à l'accueil après [awayMs] hors de l'appli ? Négatif : l'appareil a redémarré entre-temps. */
    fun home(awayMs: Long): Boolean = awayMs !in 0 until HOME_MS
}
