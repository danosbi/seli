package tech.bagaly.seli.widget

import androidx.core.content.edit
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.first
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.seli
import tech.bagaly.seli.surfaces.RefreshReceiver
import java.time.Instant

/**
 * Actualisation du widget Wear OS 7. Les widgets n'ont pas de timeline : un réveil **non réveillant** (`RTC`)
 * à la fin du créneau en cours (prière, imsak, minuit) demande un nouveau rendu. Écran éteint, il attend le
 * réveil de la montre.
 *
 * Rien sur Wear OS 4 à 6 (API < 37) : pas de widgets, la tuile suffit.
 */
object WidgetUpdater {

    private val supported: Boolean get() = Build.VERSION.SDK_INT >= 37

    /**
     * Nouveau rendu de tous les widgets Seli, puis réveil au prochain créneau. Un échec (bibliothèque alpha, hôte
     * indisponible) n'est pas ignoré : il est journalisé et le rendu est retenté 1, 5 puis 15 min plus tard, pour
     * qu'un widget ne garde pas une prière passée jusqu'au créneau suivant (revue du 01/12, BC10).
     */
    suspend fun update(context: Context) {
        if (!supported) return
        update(context.applicationContext) { SeliWidget().triggerUpdateAll(it) }
    }

    /** Rendu [render], puis réveil suivant ; relance après un échec (interne : le test simule l'échec). */
    internal suspend fun update(app: Context, render: suspend (Context) -> Unit) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        try {
            render(app)
            prefs.edit { putInt(FAILURES, 0) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            val failures = prefs.getInt(FAILURES, 0)
            Log.w(TAG, "rendu du widget impossible (essai ${failures + 1})", e)
            val retry = RETRY_MINUTES.getOrNull(failures)
            if (retry != null) {
                prefs.edit { putInt(FAILURES, failures + 1) }
                app.getSystemService(AlarmManager::class.java)
                    ?.setWindow(AlarmManager.RTC, System.currentTimeMillis() + retry * 60_000L, 60_000, intent(app))
                return
            }
            prefs.edit { putInt(FAILURES, 0) }
        }
        scheduleNext(app)
    }

    private val RETRY_MINUTES = listOf(1L, 5L, 15L)
    private const val PREFS = "seli_widget"
    private const val FAILURES = "failures"

    /**
     * Réveil à la fin du créneau en cours. Toujours programmé sur Wear OS 7 : la liste des widgets actifs
     * (`GlanceWearWidgetManager.fetchActiveWidgets`) est vide pour un widget ajouté sur l'émulateur (essai du
     * 01/12) ; s'y fier risquerait un widget jamais actualisé. Coût : quelques réveils non réveillants par jour.
     */
    suspend fun scheduleNext(context: Context) {
        if (!supported) return
        val app = context.applicationContext
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val settings = app.seli.settings.settings.first()
        if (settings.place == null || !settings.onboardingDone) return
        val end = SeliTimeline.segments(Instant.now(), settings).firstOrNull()?.end ?: return
        // Une seconde après la fin du créneau, pour tomber dans le suivant.
        val at = end.toEpochMilli() + 1_000
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, at, intent(app))
        } else {
            alarms.setWindow(AlarmManager.RTC, at, 60_000, intent(app))
        }
        Log.d(TAG, "prochain rendu du widget : $end")
    }

    private fun intent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, RefreshReceiver::class.java).setAction(ACTION_UPDATE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private const val TAG = "SeliWidget"

    const val ACTION_UPDATE = "tech.bagaly.seli.action.UPDATE_WIDGET"
}
