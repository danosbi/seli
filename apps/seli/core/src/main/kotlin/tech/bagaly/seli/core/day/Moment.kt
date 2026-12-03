package tech.bagaly.seli.core.day

import tech.bagaly.seli.core.PrayerKind
import java.time.Instant

/**
 * Un moment affiché par les surfaces (complications, tuile, cadran) : une prière, ou en Ramadan
 * l'imsak et l'iftar (cahier 2 et 6.2).
 */
sealed interface Moment {
    val instant: Instant
    val approximate: Boolean

    data class Prayer(val event: TimedEvent) : Moment {
        override val instant: Instant get() = event.instant
        override val approximate: Boolean get() = event.time.approximate
    }

    /** Fajr − [minutes] ; à 0 minute, l'écran affiche « Fajr » (cahier 6.2). */
    data class Imsak(override val instant: Instant, val minutes: Int, override val approximate: Boolean) : Moment

    /** Iftar = Maghrib. */
    data class Iftar(override val instant: Instant) : Moment {
        override val approximate: Boolean get() = false
    }
}

/**
 * Ce que montrent les complications à un instant donné.
 *
 * - [primary] : le prochain moment (complication principale, compte à rebours, colonne de gauche du
 *   cadran) ; l'anneau va de [since] à `primary.instant`.
 * - [secondary] : le moment d'après (« Prière suivante », colonne de droite).
 *
 * Hors Ramadan : la prochaine prière puis la suivante. En Ramadan (mode automatique) : « Iftar » de
 * l'imsak à l'iftar (le Fajr d'abord, de l'imsak au Fajr), puis « Imsak » de l'iftar à l'imsak ; le moment
 * d'après est l'autre des deux.
 */
data class Surface(val primary: Moment, val since: Instant, val secondary: Moment) {

    /** Part écoulée entre [since] et le prochain moment, dans [0, 1]. */
    fun progress(now: Instant): Float {
        val total = primary.instant.toEpochMilli() - since.toEpochMilli()
        if (total <= 0) return 1f
        return ((now.toEpochMilli() - since.toEpochMilli()).toFloat() / total).coerceIn(0f, 1f)
    }

    companion object {
        fun of(s: DaySnapshot): Surface {
            val r = s.ramadan ?: return Surface(
                primary = Moment.Prayer(s.next),
                since = s.previous.instant,
                secondary = Moment.Prayer(s.following),
            )
            // De l'imsak au Fajr, on peut encore manger : le prochain moment est le Fajr (fin du suhoor), pas
            // l'iftar (revue experte du 30/11 : ne pas laisser croire que le jeûne commence à l'imsak).
            val fastDay = r.fastDay ?: s.today
            if (r.iftarIsNext && s.now < r.fajr) {
                val fajr = fastDay[PrayerKind.FAJR]
                return Surface(
                    primary = Moment.Prayer(TimedEvent(PrayerKind.FAJR, fajr, fastDay.date)),
                    since = r.imsak,
                    secondary = Moment.Iftar(r.iftar),
                )
            }
            return if (r.iftarIsNext && !r.fastsTomorrow) {
                // Dernier jour du jeûne : après l'iftar, pas d'imsak (le lendemain est l'Aïd).
                Surface(
                    primary = Moment.Iftar(r.iftar),
                    since = r.imsak,
                    secondary = Moment.Prayer(TimedEvent(PrayerKind.ISHA, fastDay[PrayerKind.ISHA], fastDay.date)),
                )
            } else if (r.iftarIsNext) {
                // De l'imsak à l'iftar, le jeûne en cours est celui d'aujourd'hui : après l'iftar vient
                // l'imsak de demain.
                val fajr = (r.afterFast ?: s.tomorrow)[PrayerKind.FAJR]
                Surface(
                    primary = Moment.Iftar(r.iftar),
                    since = r.imsak,
                    secondary = Moment.Imsak(fajr.instant.minusSeconds(r.imsakMinutes * 60L), r.imsakMinutes, fajr.approximate),
                )
            } else {
                Surface(
                    primary = Moment.Imsak(r.imsak, r.imsakMinutes, r.fajrApproximate),
                    since = r.previousIftar,
                    secondary = Moment.Iftar(r.iftar),
                )
            }
        }
    }
}
