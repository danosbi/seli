package tech.bagaly.seli.core.day

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import java.time.ZoneId

/**
 * Anneau de la journée sur 24 h (second cadran Seli, décision du 17/12/2026) : les six heures du jour, en minutes depuis
 * minuit, rangées dans les trois nombres d'une complication RANGED_VALUE. Un cadran WFF a huit emplacements au plus et
 * n'a aucun code : un seul emplacement suffit ainsi à dessiner tout l'anneau, sans image.
 *
 * Deux heures par nombre, `rang × [RANK] + première × [PAIR] + seconde` : min = Fajr et Chourouq, valeur = Dhohr et Asr,
 * max = Maghrib et Icha. Le rang garde min ≤ valeur ≤ max, exigé par Wear OS, quelles que soient les heures. Tout tient
 * sous 2^24 : exact dans un nombre à virgule de 32 bits. Le cadran fait le calcul inverse (tools/seli/gen_face24.py).
 */
object DayRing {
    const val PAIR = 2048
    const val RANK = 4_194_304
    const val MINUTES = 1440

    data class Packed(val min: Float, val value: Float, val max: Float)

    /**
     * Heures de [day] à l'horloge de la **montre** ([watchZone]), comme le point « maintenant » que dessine le cadran : en
     * voyage, l'anneau reste juste. Ramenées entre 0 et 1439 (une Icha après minuit revient en bas de l'anneau).
     */
    fun of(day: PrayerDay, watchZone: ZoneId): Packed {
        fun m(kind: PrayerKind) = day[kind].instant.atZone(watchZone).toLocalTime().let { it.hour * 60 + it.minute }
        fun pack(rank: Int, a: PrayerKind, b: PrayerKind) = (rank * RANK + m(a) * PAIR + m(b)).toFloat()
        return Packed(
            pack(0, PrayerKind.FAJR, PrayerKind.SUNRISE),
            pack(1, PrayerKind.DHUHR, PrayerKind.ASR),
            pack(2, PrayerKind.MAGHRIB, PrayerKind.ISHA),
        )
    }

    /** Les deux heures d'un nombre, comme les lit le cadran (tests). */
    fun unpack(n: Float): Pair<Int, Int> = (n % RANK / PAIR).toInt() to (n % PAIR).toInt()
}
