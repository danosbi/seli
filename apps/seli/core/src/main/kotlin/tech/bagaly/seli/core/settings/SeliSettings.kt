package tech.bagaly.seli.core.settings

import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.jumuah.Jumuah
import tech.bagaly.seli.core.jumuah.JumuahTime
import tech.bagaly.seli.core.mosque.MosqueEntry
import tech.bagaly.seli.core.mosque.MosquePlan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import tech.bagaly.seli.core.special.SpecialDaysSetting
import tech.bagaly.seli.core.timetable.MosqueTimetable

/** Mode de lieu (cahier 5). */
enum class LocationMode { AUTOMATIC, CITY }

/** « Mode Ramadan : Automatique / Désactivé » (cahier 6.2). */
enum class RamadanMode { AUTO, OFF }

/**
 * Tous les réglages de l'appli, sans dépendance Android. L'appli les enregistre dans DataStore.
 * Les valeurs hors bornes sont ramenées dans les bornes à la lecture.
 */
data class SeliSettings(
    val onboardingDone: Boolean = false,
    val locationMode: LocationMode = LocationMode.CITY,
    val place: Place? = null,
    /** Dernier contrôle de la position en mode automatique (ms depuis 1970), 0 = jamais. */
    val locationCheckedAt: Long = 0L,
    /** Vrai une fois que l'utilisateur a choisi (ou confirmé) sa méthode. */
    val methodConfirmed: Boolean = false,
    val calc: CalcSettings = CalcSettings(),
    /**
     * Décalage hégirien de l'utilisateur (−2 à +2). Pas de choix de « source » du calendrier (décision
     * du 29/11) : date calculée Umm al-Qura, corrigée par l'observation locale (ce décalage et la
     * question de la veille du Ramadan et de l'Aïd).
     */
    val hijriOffset: Int = 0,
    val arafatFollowsMecca: Boolean = false,
    val ramadanMode: RamadanMode = RamadanMode.AUTO,
    val imsakMinutes: Int = DEFAULT_IMSAK_MINUTES,
    val specialDays: SpecialDaysSetting = SpecialDaysSetting.MAIN,
    /** Option « Jeûne du lundi et du jeudi » (sunna), désactivée par défaut. */
    val mondayThursdayFast: Boolean = false,
    val remindersEnabled: Boolean = true,
    val reminderKinds: Set<PrayerKind> = DEFAULT_REMINDERS,
    /** Rappel à l'imsak les jours de jeûne (cahier 11 : « suhoor/iftar en Ramadan » ; l'iftar = Maghrib). */
    val imsakReminder: Boolean = true,
    /** Vibration forte des rappels (décision du 09/12) : trois vibrations plus longues ; normale par défaut. */
    val strongVibration: Boolean = false,
    /**
     * Rappel avant la prière (décision du 17/12), en minutes, **en plus** du rappel à l'heure ; 0 : aucun. Vaut pour
     * chaque rappel choisi, Chourouq compris ; la Joumou'a garde son propre réglage ([jumuahAdvance]) s'il est choisi.
     */
    val reminderAdvance: Int = 0,
    /** Adhan entier au rappel d'une prière, sur la montre (décision du 17/12), désactivé par défaut. */
    val adhanSound: Boolean = false,
    /** Iqama : minutes après l'adhan, par prière (décision du 17/12) ; absente ou 0 : pas affichée. */
    val iqama: Map<PrayerKind, Int> = emptyMap(),
    /** Question de la veille du Ramadan et de l'Aïd (cahier 6.1), activée par défaut (décision du 29/11). */
    val eveQuestion: Boolean = true,
    /** Dernière question de la veille répondue (« 1448-9 »), pour ne pas la reposer. */
    val eveAnsweredKey: String? = null,
    /** « Pas encore annoncé » : ne pas reposer la question avant cet instant (ms depuis 1970). */
    val eveSnoozeUntil: Long = 0L,
    /** Débuts de mois observés localement (réponses à la question de la veille) : « 1448-9 » → 1 Ramadan. */
    val observedMonthStarts: Map<String, LocalDate> = emptyMap(),
    /**
     * Fuseau de la montre quand le lieu a été choisi, trouvé ou gardé (« Garder Niort »), identifiant IANA ; null :
     * celui du lieu. Sert à repérer un changement de fuseau de la montre (décision du 05/12, carte « Vous avez changé
     * de fuseau horaire »).
     */
    val zoneAcknowledged: String? = null,
    /** Heure de la Joumou'a à la mosquée (facultatif, décision du 11/12) ; null : celle du Dhohr. */
    val jumuah: JumuahTime? = null,
    /** Rappel de la Joumou'a, en minutes avant l'heure (0 : comme les autres prières). */
    val jumuahAdvance: Int = 0,
    /** Calendrier de la mosquée importé par l'appli compagnon (décision du 12/12) ; null : horaires calculés. */
    val timetable: MosqueTimetable? = null,
    /** Journée recopiée au dernier calage, à compléter à l'autre saison ([MosquePlan], 16/12) ; null : rien à compléter. */
    val mosqueKept: MosqueEntry? = null,
    /** Rappel « Ajoutez les horaires du 21 juin pour affiner » ; null : aucun. */
    val mosqueRemindOn: LocalDate? = null,
) {
    /**
     * La montre a changé de fuseau depuis le dernier choix du lieu (décision du 05/12) : la carte « Mettre à jour votre
     * ville ? » est proposée, en position automatique comme pour une ville choisie, jusqu'à une réponse. Comparé au
     * décalage en vigueur à [now] (Paris ↔ Bruxelles n'est pas un changement). Une montre revenue à l'heure du lieu
     * n'a rien à demander : « Garder Paris » à Bamako, puis retour à Paris, ne ramène plus la carte (recette finale du
     * 11/12).
     */
    fun zoneChanged(device: ZoneId, now: Instant): Boolean {
        val place = place ?: return false
        if (!onboardingDone) return false
        val offset = device.rules.getOffset(now)
        if (place.zoneId.rules.getOffset(now) == offset) return false
        val acknowledged = zoneAcknowledged?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: place.zoneId
        return acknowledged.rules.getOffset(now) != offset
    }

    /**
     * Mode automatique : faut-il relire la position ? Au plus une fois toutes les 6 h, et seulement
     * quand l'appli est ouverte (cahier 5 et 18.4). Relue aussi si l'heure notée est dans le futur (montre avancée puis
     * remise à l'heure).
     */
    fun locationIsStale(nowMillis: Long): Boolean =
        locationMode == LocationMode.AUTOMATIC && nowMillis - locationCheckedAt !in 0 until LOCATION_REFRESH_MS

    /** Date hégirienne de la journée [date] : décalage de l'utilisateur et débuts de mois observés. */
    fun hijriOf(date: LocalDate): HijriDate? = HijriCalendar.of(date, safeHijriOffset, observedMonthStarts)

    /** Date hégirienne en cours (celle du lendemain après le Maghrib). */
    fun hijriAt(date: LocalDate, afterMaghrib: Boolean): HijriDate? = hijriOf(if (afterMaghrib) date.plusDays(1) else date)

    val safeHijriOffset: Int get() = hijriOffset.coerceIn(HijriCalendar.OFFSET_RANGE)
    /** Une avance inconnue (réglage illisible) : à l'heure. */
    val safeJumuahAdvance: Int get() = jumuahAdvance.takeIf { it in Jumuah.ADVANCES } ?: 0
    /** Un délai inconnu (réglage illisible) : aucun rappel en avance. */
    val safeReminderAdvance: Int get() = reminderAdvance.takeIf { it in REMINDER_ADVANCES } ?: 0

    /** Délai de l'iqama de [kind], dans ses bornes ; 0 : aucun. */
    fun iqamaMinutes(kind: PrayerKind): Int = if (kind in Iqama.KINDS) (iqama[kind] ?: 0).coerceIn(Iqama.RANGE) else 0
    val safeImsakMinutes: Int get() = imsakMinutes.coerceIn(IMSAK_RANGE)

    companion object {
        const val DEFAULT_IMSAK_MINUTES = 10
        const val LOCATION_REFRESH_MS = 6 * 3600 * 1000L

        /** Au-delà de cette distance, la nouvelle position remplace l'ancienne (cahier 5). */
        const val LOCATION_MOVE_KM = 25.0
        val IMSAK_RANGE = 0..20

        /** Rappel avant la prière : aucun, ou ce nombre de minutes avant. */
        val REMINDER_ADVANCES = listOf(0, 5, 10, 15, 20, 30)

        /** Les cinq prières ; jamais le Chourouq par défaut (cahier 11). */
        val DEFAULT_REMINDERS: Set<PrayerKind> = PrayerKind.entries.filter { it.isPrayer }.toSet()
    }
}
