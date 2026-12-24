package tech.bagaly.seli.debug

import android.graphics.drawable.Icon
import android.view.View
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import tech.bagaly.seli.R
import java.util.Locale

/**
 * Version debug seulement : calories et minutes actives inventées, pour les côtés du cadran Galet. L'émulateur n'a pas de
 * fournisseur de ces données ; sur une vraie montre, l'utilisateur choisit celui de Fitbit ou de Samsung Health.
 * [arabicTitle] : pour voir des lettres liées sur le texte courbe, montre en arabe ou en ourdou.
 */
abstract class TestSideService(
    private val latinTitle: String,
    private val arabicTitle: String,
    private val value: Float,
    private val goal: Float,
) : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? = data(request.complicationType)

    override fun getPreviewData(type: ComplicationType): ComplicationData? = data(type)

    private fun data(type: ComplicationType): ComplicationData? {
        val rightToLeft = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val title = if (rightToLeft) arabicTitle else latinTitle
        val text = plain("%,d".format(if (rightToLeft) resources.configuration.locales[0] else Locale.FRANCE, value.toInt()))
        val spoken = plain("$title ${value.toInt()}")
        return when (type) {
            ComplicationType.RANGED_VALUE ->
                RangedValueComplicationData.Builder(value, 0f, goal, spoken).setText(text).setTitle(plain(title)).build()
            // Sans objectif : l'icône du fournisseur, et le cadran cache sa jauge.
            ComplicationType.SHORT_TEXT ->
                ShortTextComplicationData.Builder(text, spoken).setTitle(plain(title)).setMonochromaticImage(icon()).build()
            else -> null
        }
    }

    private fun icon() = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_complication)).build()

    private fun plain(text: String) = PlainComplicationText.Builder(text).build()
}

class TestCaloriesService : TestSideService("kcal", "سعرة", 1840f, 2100f)

class TestActiveMinutesService : TestSideService("min", "د", 32f, 60f)
