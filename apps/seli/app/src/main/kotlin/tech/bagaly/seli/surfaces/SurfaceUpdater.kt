package tech.bagaly.seli.surfaces

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import tech.bagaly.seli.complication.CountdownService
import tech.bagaly.seli.complication.DecorService
import tech.bagaly.seli.complication.FollowingPrayerService
import tech.bagaly.seli.complication.HijriDateService
import tech.bagaly.seli.complication.NextPrayerService
import tech.bagaly.seli.complication.SpecialDayService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tech.bagaly.seli.reminders.Reminders
import tech.bagaly.seli.tile.SeliTileService
import tech.bagaly.seli.widget.WidgetUpdater
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/**
 * Demande au système de recalculer les complications et la tuile (cahier 7 et 18.2).
 *
 * Entre deux recalculs, les timelines couvrent 36 h : aucun réveil à chaque prière. Un seul réveil
 * programmé, **inexact** (aucune permission d'alarme exacte), peu après minuit.
 */
object SurfaceUpdater {

    private val complications = listOf(
        NextPrayerService::class.java,
        FollowingPrayerService::class.java,
        CountdownService::class.java,
        SpecialDayService::class.java,
        HijriDateService::class.java,
        DecorService::class.java,
    )

    private var pending: Job? = null

    /**
     * Recalcul groupé : plusieurs demandes rapprochées (chaque cran d'un réglage, par exemple) n'en font
     * qu'un, une demi-seconde après la dernière.
     */
    fun requestAll(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            pending?.cancel()
            pending = Reminders.scope.launch {
                delay(500)
                refreshNow(app)
            }
        }
    }

    /** Recalcul immédiat : complications, tuile, widget, réveil de minuit, rappels et question de la veille. */
    suspend fun refreshNow(context: Context) {
        val app = context.applicationContext
        complications.forEach {
            ComplicationDataSourceUpdateRequester.create(app, ComponentName(app, it)).requestUpdateAll()
        }
        TileService.getUpdater(app).requestUpdate(SeliTileService::class.java)
        WidgetUpdater.update(app)
        scheduleMidnight(app)
        // Noms des canaux dans la langue actuelle (après un changement de langue).
        Reminders.createChannels(app)
        Reminders.schedule(app)
    }

    /** Réveil inexact entre 00:01 et 00:16 (heure de la montre) ; remplace le précédent. */
    private fun scheduleMidnight(context: Context) {
        val zone = ZoneId.systemDefault()
        val at = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusMinutes(1).toInstant().toEpochMilli()
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        alarms.setWindow(AlarmManager.RTC, at, Duration.ofMinutes(15).toMillis(), refreshIntent(context))
    }

    private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, RefreshReceiver::class.java).setAction(ACTION_REFRESH),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    const val ACTION_REFRESH = "tech.bagaly.seli.action.REFRESH_SURFACES"
}

/**
 * Recalcul après minuit, au démarrage, au changement d'heure, de fuseau ou de langue, après une mise à
 * jour de l'appli et quand l'autorisation d'alarme exacte change (cahier 7 et 18.4).
 */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WidgetUpdater.ACTION_UPDATE) {
            // Changement de créneau : seulement le widget (les complications et la tuile ont leur timeline).
            val result = goAsync()
            Reminders.scope.launch {
                try {
                    WidgetUpdater.update(context)
                } finally {
                    result.finish()
                }
            }
            return
        }
        if (intent.action !in ACTIONS) return
        // Attendre la reprogrammation : au démarrage ou à minuit, le processus pourrait sinon être arrêté avant.
        val result = goAsync()
        Reminders.scope.launch {
            try {
                SurfaceUpdater.refreshNow(context)
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            SurfaceUpdater.ACTION_REFRESH,
        )
    }
}
