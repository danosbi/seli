package tech.bagaly.seli.complication

import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import tech.bagaly.seli.core.day.DayRing
import tech.bagaly.seli.core.day.Segment
import java.time.LocalTime
import java.time.ZoneId

/**
 * « Anneau 24 h » : les six heures du jour pour l'anneau du second cadran Seli ([DayRing], décision du 17/12/2026). Les
 * nombres n'ont de sens que pour ce cadran. Comme le décor, TalkBack ne le lit pas : description vide et aucune action
 * au toucher (BC101) ; la prochaine prière est lue par son propre emplacement.
 */
class DayRingService : SeliComplicationService() {

    override fun data(type: ComplicationType, segment: Segment): ComplicationData? =
        if (type == ComplicationType.RANGED_VALUE) ring(DayRing.of(segment.snapshot.today, ZoneId.systemDefault())) else null

    private fun ring(p: DayRing.Packed): ComplicationData =
        RangedValueComplicationData.Builder(p.value, p.min, p.max, ComplicationText.EMPTY).setMonochromaticImage(monoIcon()).build()

    /** Aperçu de l'éditeur : une journée d'hiver ordinaire, l'Asr à 15:42 comme les autres fournisseurs. */
    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        if (type != ComplicationType.RANGED_VALUE) return null
        fun pack(rank: Int, a: LocalTime, b: LocalTime) =
            (rank * DayRing.RANK + a.toSecondOfDay() / 60 * DayRing.PAIR + b.toSecondOfDay() / 60).toFloat()
        return ring(
            DayRing.Packed(
                pack(0, LocalTime.of(6, 45), LocalTime.of(8, 20)),
                pack(1, LocalTime.of(13, 0), LocalTime.of(15, 42)),
                pack(2, LocalTime.of(18, 5), LocalTime.of(19, 40)),
            ),
        )
    }
}
