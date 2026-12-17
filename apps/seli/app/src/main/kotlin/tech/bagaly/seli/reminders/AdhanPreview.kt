package tech.bagaly.seli.reminders

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager

/**
 * Fait entendre l'adhan court quand on l'active dans les réglages, et le coupe quand on le désactive ou qu'on quitte
 * l'écran. Comme le rappel : au volume des notifications, muet si la montre est en silencieux.
 */
class AdhanPreview(private val context: Context) {
    private var playing: Ringtone? = null

    fun play(on: Boolean) {
        playing?.stop()
        playing = if (on) RingtoneManager.getRingtone(context, Reminders.adhanUri(context))?.also { it.play() } else null
    }
}
