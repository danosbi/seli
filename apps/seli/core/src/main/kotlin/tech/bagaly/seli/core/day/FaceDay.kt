package tech.bagaly.seli.core.day

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant

/*
 * Ce que Seli envoie aux cadrans Galet et Aiguilles (décision du 24/12/2026).
 *
 * Les règles religieuses se décident ici : ces cadrans ne font qu'afficher ce qu'ils reçoivent. Le cadran Seli, lui, suit
 * [Surface] : pendant le Ramadan il montre l'iftar toute la journée, sans Dhohr ni Asr.
 */

/**
 * La prochaine prière, Ramadan compris : Dhohr et Asr restent affichés, et le Maghrib d'un jour de jeûne s'appelle « Iftar ».
 *
 * [number] ne change jamais, quelles que soient la langue et la date : c'est lui que les cadrans regardent (couleur de la
 * pastille de Galet), jamais le nom.
 */
data class FacePrayer(val moment: Moment, val number: Int, val since: Instant) {

    companion object {
        /** Numéros connus des cadrans déjà vendus : ne jamais les changer. Dhohr et Joumou'a ont le même. */
        private val NUMBERS = mapOf(
            PrayerKind.FAJR to 1,
            PrayerKind.SUNRISE to 2,
            PrayerKind.DHUHR to 3,
            PrayerKind.ASR to 4,
            PrayerKind.MAGHRIB to 5,
            PrayerKind.ISHA to 6,
        )

        fun of(snapshot: DaySnapshot): FacePrayer {
            val next = snapshot.next
            val moment = if (snapshot.nextIsIftar) Moment.Iftar(next.instant) else Moment.Prayer(next)
            return FacePrayer(moment, NUMBERS.getValue(next.kind), since = snapshot.previous.instant)
        }
    }
}

/**
 * La ligne du bas de Galet. Dans l'ordre :
 * 1. entre l'adhan et l'iqama, l'iqama de la prière **en cours** ([IqamaSoon], « Iqama dans 8 min ») ;
 * 2. un jour de jeûne, l'iftar tant que la prochaine prière n'est pas le Maghrib, puis l'imsak après l'iftar ;
 * 3. sinon, l'iqama de la prochaine prière ([IqamaAt]).
 *
 * Aucune ligne (null) si l'iqama n'est pas connue : Seli ne l'invente jamais.
 */
sealed interface FaceLine {

    data class IqamaSoon(val iqama: PrayerTime) : FaceLine

    data class IqamaAt(val iqama: PrayerTime) : FaceLine

    /** Iftar ou imsak à venir. */
    data class Fasting(val moment: Moment) : FaceLine

    companion object {
        /** [now] : début du créneau montré, qui peut commencer après celui de [snapshot] (voir [changes]). */
        fun of(snapshot: DaySnapshot, settings: SeliSettings, now: Instant): FaceLine? {
            val current = iqama(snapshot, snapshot.previous, settings)
            if (current != null && now < current.instant) return IqamaSoon(current)
            return fasting(snapshot) ?: iqama(snapshot, snapshot.next, settings)?.let(::IqamaAt)
        }

        /** Instants où la ligne change sans qu'une prière commence : la fin de « Iqama dans … ». */
        fun changes(snapshot: DaySnapshot, settings: SeliSettings): List<Instant> =
            listOfNotNull(iqama(snapshot, snapshot.previous, settings)?.instant)

        private fun fasting(snapshot: DaySnapshot): Fasting? {
            val ramadan = snapshot.ramadan ?: return null
            return when {
                // La pastille montre déjà l'iftar : la ligne laisse la place à l'iqama.
                snapshot.nextIsIftar -> null
                // De l'imsak au Fajr, l'heure de l'imsak est passée et on peut encore manger : rien sur le jeûne.
                ramadan.iftarIsNext && snapshot.now < ramadan.fajr -> null
                ramadan.iftarIsNext -> Fasting(Moment.Iftar(ramadan.iftar))
                else -> Fasting(Moment.Imsak(ramadan.imsak, ramadan.imsakMinutes, ramadan.fajrApproximate))
            }
        }

        private fun iqama(snapshot: DaySnapshot, prayer: TimedEvent, settings: SeliSettings): PrayerTime? =
            snapshot.dayOf(prayer)?.let { day -> Iqama.of(day, prayer.kind, settings) }
    }
}

/** La prochaine prière est-elle le Maghrib d'un jour de jeûne ? */
private val DaySnapshot.nextIsIftar: Boolean
    get() = next.kind == PrayerKind.MAGHRIB && ramadan?.iftar == next.instant

private fun DaySnapshot.dayOf(event: TimedEvent): PrayerDay? =
    listOfNotNull(yesterday, today, tomorrow).firstOrNull { it.date == event.date }
