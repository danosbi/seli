package tech.bagaly.seli.debug

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

/**
 * Version debug seulement : un fournisseur « Pas » dont on choisit le texte, pour voir sur émulateur comment le cadran
 * affiche 10 000 ou 99 999 pas (l'émulateur n'a pas de capteur de pas réglable). Titre « Pas », comme le fournisseur du
 * système : le cadran dessine alors ses empreintes.
 *
 * adb -s emulator-5554 shell am broadcast -n tech.bagaly.seli/.debug.TestStepsReceiver --es text "99 999"
 */
class TestStepsService : SuspendingComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? = data(request.complicationType)

    override fun getPreviewData(type: ComplicationType): ComplicationData? = data(type)

    private fun data(type: ComplicationType): ComplicationData? {
        if (type != ComplicationType.SHORT_TEXT) return null
        val text = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY, "99 999") ?: "99 999"
        return ShortTextComplicationData.Builder(plain(text), plain("Pas $text")).setTitle(plain("Pas")).build()
    }

    private fun plain(s: String) = PlainComplicationText.Builder(s).build()

    companion object {
        const val PREFS = "test_steps"
        const val KEY = "text"
    }
}

/** Change le texte du fournisseur de test, puis demande au cadran de le relire. */
class TestStepsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra(TestStepsService.KEY)?.let {
            context.getSharedPreferences(TestStepsService.PREFS, Context.MODE_PRIVATE).edit().putString(TestStepsService.KEY, it).commit()
        }
        ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, TestStepsService::class.java)).requestUpdateAll()
    }
}
