package tech.bagaly.seli

import android.content.Intent
import java.time.ZoneId
import java.util.TimeZone

/**
 * Fuseau de la montre, à jour dès l'annonce d'un changement.
 *
 * Android prévient les applis (`ACTION_TIMEZONE_CHANGED`) avant d'avoir forcément changé le fuseau par défaut de leur
 * processus : lu juste après, `ZoneId.systemDefault()` rendait encore l'ancien, et la note « Horaires à l'heure de
 * Niort » n'apparaissait qu'au rafraîchissement suivant (recette du 04/12, point 1). Le fuseau annoncé est donc
 * appliqué tout de suite au processus.
 */
object DeviceZone {

    /** Applique le fuseau annoncé par [intent] (`ACTION_TIMEZONE_CHANGED`) ; sans effet pour toute autre annonce. */
    fun apply(intent: Intent?) {
        if (intent?.action != Intent.ACTION_TIMEZONE_CHANGED) return
        val id = intent.getStringExtra(Intent.EXTRA_TIMEZONE) ?: return
        if (id !in ZoneId.getAvailableZoneIds()) return
        TimeZone.setDefault(TimeZone.getTimeZone(id))
    }

    fun current(): ZoneId = ZoneId.systemDefault()
}
