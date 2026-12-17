package tech.bagaly.seli.reminders

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import androidx.core.net.toUri
import tech.bagaly.seli.R

/**
 * Fait entendre l'adhan quand on l'active dans les réglages, et le coupe quand on le désactive ou qu'on quitte
 * l'écran. Comme le rappel : au volume des notifications, muet si la montre est en silencieux.
 */
class AdhanPreview(private val context: Context) {
    private var playing: Ringtone? = null

    fun play(on: Boolean) {
        playing?.stop()
        playing = if (on) RingtoneManager.getRingtone(context, "android.resource://${context.packageName}/${R.raw.adhan}".toUri())
            ?.also { it.audioAttributes = AdhanService.ATTRIBUTES; it.play() } else null
    }
}
