package tech.bagaly.seli.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import tech.bagaly.seli.R

/**
 * Joue l'adhan en entier à l'heure d'une prière (décision du 17/12 : jamais découpé). Pas par le son d'un canal de
 * notification : Wear OS le coupe quand l'interface du système libère sa mémoire (provoqué 3 fois sur 3 sur 5554). Le
 * rappel est la notification du service, avec « Arrêter » ; elle reste, sans le bouton, une fois l'adhan fini.
 */
class AdhanService : Service() {

    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var after: Notification? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val playing = intent.getParcelableExtra(EXTRA_PLAYING, Notification::class.java)
                if (playing == null) stopSelf() else {
                    after = intent.getParcelableExtra(EXTRA_AFTER, Notification::class.java)
                    startForeground(Reminders.NOTIF_REMINDER, playing, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                    play()
                }
            }
            ACTION_DISMISSED -> finish(keep = false)
            else -> finish(keep = true)
        }
        return START_NOT_STICKY
    }

    private fun play() {
        release()
        val audio = getSystemService(AudioManager::class.java)
        // Un appel ou une autre lecture prend le son : l'adhan s'arrête, il ne reprend pas au milieu.
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(ATTRIBUTES)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) finish(keep = true)
            }
            .build()
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return finish(keep = true)
        focus = request
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(ATTRIBUTES)
                setWakeMode(this@AdhanService, PowerManager.PARTIAL_WAKE_LOCK)
                resources.openRawResourceFd(R.raw.adhan).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setOnCompletionListener { finish(keep = true) }
                setOnErrorListener { _, what, extra ->
                    Log.w("Seli", "adhan : erreur $what / $extra")
                    finish(keep = true)
                    true
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w("Seli", "adhan", e)
            finish(keep = true)
        }
    }

    private fun finish(keep: Boolean) {
        release()
        stopForeground(if (keep) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
        if (keep) after?.let { Reminders.notify(this, Reminders.NOTIF_REMINDER, it) }
        after = null
        stopSelf()
    }

    private fun release() {
        player?.release()
        player = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    companion object {
        internal const val ACTION_PLAY = "tech.bagaly.seli.action.ADHAN_PLAY"
        internal const val ACTION_STOP = "tech.bagaly.seli.action.ADHAN_STOP"
        internal const val ACTION_DISMISSED = "tech.bagaly.seli.action.ADHAN_DISMISSED"
        internal const val EXTRA_PLAYING = "playing"
        internal const val EXTRA_AFTER = "after"

        /** Volume des notifications, comme un rappel. */
        internal val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        /** Ni mode silencieux ou vibreur, ni « Ne pas déranger » (mode Coucher compris) : sinon, le rappel ordinaire. */
        fun audible(context: Context): Boolean =
            context.getSystemService(AudioManager::class.java)?.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
                context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter.let {
                    it == NotificationManager.INTERRUPTION_FILTER_ALL || it == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                }

        /**
         * Faux si Android refuse le démarrage : sans l'heure exacte accordée, un réveil n'a pas le droit de lancer un
         * service au premier plan. Le rappel ordinaire prend alors le relais.
         */
        fun start(context: Context, playing: Notification, after: Notification): Boolean = try {
            context.startForegroundService(
                Intent(context, AdhanService::class.java).setAction(ACTION_PLAY).putExtra(EXTRA_PLAYING, playing).putExtra(EXTRA_AFTER, after),
            )
            true
        } catch (e: IllegalStateException) {
            Log.w("Seli", "adhan refusé", e)
            false
        }

        internal fun pending(context: Context, action: String): PendingIntent = PendingIntent.getService(
            context, 0, Intent(context, AdhanService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
