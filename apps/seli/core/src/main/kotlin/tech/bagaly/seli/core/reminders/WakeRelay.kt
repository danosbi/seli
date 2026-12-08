package tech.bagaly.seli.core.reminders

import java.time.Duration
import java.time.Instant

/**
 * Réveils d'un rappel sans l'autorisation « heure exacte » (BC97, décision du 08/12/2026).
 *
 * Sur la Pixel Watch 3 de Daouda, la montre au poignet reste en veille profonde presque tout le temps : un réveil
 * ordinaire (`setWindow`) attendait la fenêtre de maintenance suivante (toutes les ~28 min, aucune pendant 4 h la nuit)
 * et le rappel arrivait trop tard. Un réveil `setAndAllowWhileIdle` est livré même en veille profonde, sans
 * autorisation, avec deux limites d'Android (AOSP `AlarmManagerService`, Android 12 à 16, relues sur l'émulateur avec
 * `dumpsys alarm` : `allow_while_idle_compat_quota=1`, `allow_while_idle_compat_window=+9m`) :
 * - il est livré entre l'heure demandée et l'heure demandée + 75 % du délai, sans dépasser une heure
 *   (`maxTriggerTime`) : demandé six heures avant, il peut arriver une heure après ;
 * - en veille profonde, l'appli n'en reçoit qu'un toutes les 9 minutes ([QUOTA]).
 *
 * D'où des relais : chaque réveil est demandé assez tôt pour que, même livré au plus tard, il tombe avant l'heure visée,
 * et le dernier relais vise [LAST_RELAY] avant l'heure, pour que la limite des 9 minutes ne retienne pas le dernier
 * réveil. À moins de [AIM] de l'heure, on vise l'heure elle-même. Quand Android livre chaque réveil à l'heure demandée,
 * le rappel arrive à l'heure ; au pire (livré au bout de sa fenêtre), avec 0,75 × [AIM] de retard, sous la limite des
 * 20 minutes au-delà de laquelle Seli jette un rappel.
 */
object WakeRelay {

    /** Une seule livraison toutes les 9 minutes en veille profonde (`allow_while_idle_compat_window`). */
    val QUOTA: Duration = Duration.ofMinutes(9)

    /** Le dernier relais vise ce délai avant l'heure du rappel (plus que [QUOTA]). */
    val LAST_RELAY: Duration = Duration.ofMinutes(10)

    /** En dessous de cet écart, on vise l'heure du rappel elle-même : un relais de plus serait retenu par [QUOTA]. */
    val AIM: Duration = LAST_RELAY.plus(QUOTA)

    /** Décalage possible d'Android, avec une marge : 0,75 du délai demandé dans Android, 0,8 ici. */
    private const val SLACK = 0.8

    /** Plafond du décalage dans Android (une heure), plus une minute de marge. */
    private val CAP: Duration = Duration.ofMinutes(61)

    /** Heure du prochain réveil à demander pour viser [target] depuis [now]. */
    fun next(now: Instant, target: Instant): Instant {
        val left = Duration.between(now, target)
        if (left <= AIM) return target
        // Réveil demandé dans d : livré au plus tard à d + min(0,8 d, 61 min). Les deux choix tombent avant l'heure
        // visée ; le plus tardif fait le moins de relais. Jamais après LAST_RELAY avant l'heure.
        val byRatio = (left.toMillis() / (1 + SLACK)).toLong()
        val byCap = left.minus(CAP).toMillis()
        return minOf(now.plusMillis(maxOf(byRatio, byCap)), target.minus(LAST_RELAY))
    }

    /**
     * Livraison d'un réveil demandé à [at] depuis [now] selon la règle d'Android (pour les tests) : au plus tôt et au
     * plus tard. [lastDelivery] : dernier réveil de ce type livré à l'appli (limite des 9 minutes), s'il y en a un.
     */
    fun delivery(now: Instant, at: Instant, lastDelivery: Instant?): ClosedRange<Instant> {
        val delay = Duration.between(now, at).toMillis()
        val slack = if (delay < 10_000) 0 else minOf((0.75 * delay).toLong(), Duration.ofHours(1).toMillis())
        val quota = lastDelivery?.plus(QUOTA) ?: Instant.MIN
        return maxOf(at, quota)..maxOf(at.plusMillis(slack), quota)
    }
}
