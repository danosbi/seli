package tech.bagaly.seli.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import tech.bagaly.seli.SeliApp
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.jumuah.JumuahTime
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import tech.bagaly.seli.core.text.Digits
import tech.bagaly.seli.digits
import java.time.LocalTime
import java.time.ZoneId

/**
 * Version d'essai seulement : remet des réglages de départ connus (Paris, tous les jours spéciaux, aucune réponse à la
 * question de la veille), pour que les captures des langues se comparent (tools/emulateur/captures.py).
 *
 * adb -s emulator-5554 shell am broadcast -n tech.bagaly.seli/.debug.TrialSettingsReceiver [--es chiffres EASTERN]
 * [--ez rappels false] : sans rappel de prière, pour que celui de l'Icha ne cache pas la question de la veille.
 * [--ei iqama 15] : le même délai d'iqama pour les cinq prières (0 : aucune) ; sans lui, Asr + 10 min seulement.
 */
class TrialSettingsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as SeliApp
        app.digits = intent.getStringExtra("chiffres")?.let(Digits::valueOf) ?: Digits.AUTO
        val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
        val iqama = if (intent.hasExtra("iqama")) Iqama.KINDS.associateWith { intent.getIntExtra("iqama", 0) } else mapOf(PrayerKind.ASR to 10)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            app.settings.update {
                SeliSettings(
                    onboardingDone = true, place = paris, methodConfirmed = true, calc = CalcSettings(method = Method.FR15),
                    specialDays = SpecialDaysSetting.ALL, iqama = iqama.filterValues { it != 0 }, jumuah = JumuahTime(LocalTime.of(12, 30), paris),
                    remindersEnabled = intent.getBooleanExtra("rappels", true),
                )
            }
            pending.finish()
        }
    }
}
