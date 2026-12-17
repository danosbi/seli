package tech.bagaly.seli.reminders

import androidx.core.content.edit
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tech.bagaly.seli.MainActivity
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerTime
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.eve.Eve
import tech.bagaly.seli.core.eve.EveAnswer
import tech.bagaly.seli.core.eve.EveQuestion
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.mosque.MosquePlan
import tech.bagaly.seli.core.reminders.Reminder
import tech.bagaly.seli.core.reminders.ReminderPlan
import tech.bagaly.seli.core.reminders.WakeRelay
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.withAppLocale
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Rappels vibrants et question de la veille (cahier 6.1, 11 et 18.4).
 *
 * Un seul réveil à la fois pour les rappels : à chaque rappel, le suivant est programmé. À l'heure exacte
 * (`setExactAndAllowWhileIdle`) si l'utilisateur l'a autorisé (`SCHEDULE_EXACT_ALARM`), sinon par des réveils relais
 * livrés même en veille profonde (`setAndAllowWhileIdle`, [WakeRelay], BC97 du 08/12) : plusieurs minutes de retard
 * possibles (6 min pour l'Icha sur la Pixel Watch 3 de Daouda le 12/12 : un relais livré tard, puis la limite d'un
 * réveil toutes les 9 minutes).
 * Jamais `USE_EXACT_ALARM`.
 * Les réveils visent des instants (UTC) : une ville dans un autre fuseau reste juste (cahier 18.4).
 */
object Reminders {

    /** Heure courante, remplacée dans les tests (décision du 02/12 : tester la double vibration des soirs de veille). */
    internal var clock: java.time.Clock = java.time.Clock.systemUTC()

    const val CHANNEL_REMINDERS = "rappels"
    /** Même chose, vibration forte (décision du 09/12) : le motif d'un canal ne change plus une fois créé. */
    const val CHANNEL_REMINDERS_STRONG = "rappels_forts"
    /** Avec l'adhan (décision du 17/12), vibration normale ou forte : canal sans son, [AdhanService] joue l'adhan. */
    const val CHANNEL_ADHAN = "adhan"
    const val CHANNEL_ADHAN_STRONG = "adhan_fort"
    const val CHANNEL_QUESTIONS = "questions"
    internal const val ACTION_REMIND = "tech.bagaly.seli.action.REMIND"
    internal const val ACTION_ASK = "tech.bagaly.seli.action.ASK_EVE"
    internal const val ACTION_MOSQUE = "tech.bagaly.seli.action.REMIND_MOSQUE"
    const val ACTION_ANSWER = "tech.bagaly.seli.action.ANSWER_EVE"
    const val EXTRA_ANSWER = "answer"
    const val EXTRA_EVE_DATE = "eve_date"
    internal const val NOTIF_REMINDER = 10
    private const val NOTIF_QUESTION = 20
    private const val NOTIF_MOSQUE = 30
    private const val GOLD = 0xFFD9A441.toInt()

    /** Vibration normale : deux impulsions de 0,4 s (jouées à pleine puissance par la Pixel Watch 3, 08/12). */
    val PATTERN_NORMAL = longArrayOf(0, 400, 200, 400)

    /**
     * Vibration forte (décision du 09/12) : la puissance est déjà au maximum, on vibre donc plus longtemps, trois
     * impulsions de 0,7 s (2,6 s en tout).
     */
    val PATTERN_STRONG = longArrayOf(0, 700, 250, 700, 250, 700)

    /** Un rappel plus en retard que ça vibre sans l'adhan : l'appel n'annoncerait plus l'heure. */
    private val ADHAN_LATE = Duration.ofMinutes(5)

    /** Durée d'affichage sans heure de prière suivante connue (latitude extrême) : l'ancienne règle, 30 minutes. */
    private val SHOWN_FALLBACK = Duration.ofMinutes(30)

    /** Un rappel arrivé avec plus de retard que ça (montre éteinte…) n'est plus montré. */
    private val STALE = Duration.ofMinutes(20)

    /** Une erreur dans un recalcul ne doit jamais faire tomber l'appli (revue experte du 30/11). */
    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("Seli", "rappels", e) },
    )

    fun createChannels(context: Context) {
        val ctx = context.withAppLocale()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, ctx.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = PATTERN_NORMAL
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS_STRONG, ctx.getString(R.string.channel_reminders_strong), NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = PATTERN_STRONG
            },
        )
        listOf(
            Triple(CHANNEL_ADHAN, R.string.channel_adhan, PATTERN_NORMAL),
            Triple(CHANNEL_ADHAN_STRONG, R.string.channel_adhan_strong, PATTERN_STRONG),
        ).forEach { (id, name, pattern) ->
            manager.createNotificationChannel(
                NotificationChannel(id, ctx.getString(name), NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                    vibrationPattern = pattern
                    setSound(null, null)
                },
            )
        }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_QUESTIONS, ctx.getString(R.string.channel_questions), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    /** La montre a un haut-parleur (certaines n'en ont pas) : sinon l'adhan n'est pas proposé. */
    fun hasSpeaker(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_AUDIO_OUTPUT) &&
            context.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } == true

    /**
     * Canal du rappel : l'adhan seulement à l'heure d'une prière (ni Chourouq, ni imsak, ni rappel en avance), et pas
     * s'il arrive avec plus de [ADHAN_LATE] de retard. L'adhan est joué en entier, jamais découpé (décision du 17/12). Pas au
     * Fajr : son adhan a une phrase de plus, absente de cet enregistrement. [audible] : faux en silencieux.
     */
    internal fun channelOf(due: Reminder, settings: tech.bagaly.seli.core.settings.SeliSettings, now: Instant, audible: Boolean): String {
        val adhan = audible && settings.adhanSound && due is Reminder.Prayer && due.advanceMinutes == 0 && due.event.kind.isPrayer &&
            due.event.kind != PrayerKind.FAJR &&
            Duration.between(due.at, now) <= ADHAN_LATE
        return when {
            adhan -> if (settings.strongVibration) CHANNEL_ADHAN_STRONG else CHANNEL_ADHAN
            else -> if (settings.strongVibration) CHANNEL_REMINDERS_STRONG else CHANNEL_REMINDERS
        }
    }

    /** Fait sentir la vibration choisie dans les réglages (appli au premier plan). */
    fun preview(context: Context, strong: Boolean) {
        val vibrator = context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator ?: return
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(android.os.VibrationEffect.createWaveform(if (strong) PATTERN_STRONG else PATTERN_NORMAL, -1))
    }

    fun canScheduleExact(context: Context): Boolean =
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    /** Reprogramme le prochain rappel et la prochaine question de la veille (ou les annule). */
    suspend fun schedule(context: Context) {
        scheduleReminder(context)
        scheduleAsk(context)
        scheduleMosque(context)
    }

    /**
     * Rappel de la deuxième date du calage ([MosquePlan], 16/12) : un simple réveil, sans heure exacte ni passage en
     * veille profonde (gardés pour les prières). Montré dès que la montre sert, une seule fois.
     */
    private suspend fun scheduleMosque(context: Context) {
        val app = context.applicationContext
        val settings = app.seli.settings.readOrNull() ?: return
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(app, ACTION_MOSQUE, 3)
        val at = if (settings.onboardingDone && canNotify(app)) MosquePlan.reminderAt(settings, clock.instant()) else null
        if (at == null) alarms.cancel(pi) else alarms.set(AlarmManager.RTC, maxOf(at, clock.instant()).toEpochMilli(), pi)
    }

    /** Le jour est venu : « Ajoutez les horaires du 21 juin pour affiner », qui ouvre « Caler sur ma mosquée ». */
    internal suspend fun onMosque(context: Context) {
        val app = context.applicationContext
        val settings = app.seli.settings.readOrNull() ?: return
        val now = clock.instant()
        val at = MosquePlan.reminderAt(settings, now) ?: return
        val on = settings.mosqueRemindOn ?: return
        if (now < at.minusSeconds(2)) return scheduleMosque(app)
        if (!canNotify(app)) return
        val ctx = app.withAppLocale()
        val text = ctx.getString(R.string.mosque_remind_detail, Labels(ctx).dayMonth(on))
        val open = PendingIntent.getActivity(
            app, 3, Intent(app, MainActivity::class.java).setAction(MainActivity.ACTION_MOSQUE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        notify(
            app, NOTIF_MOSQUE,
            NotificationCompat.Builder(app, CHANNEL_QUESTIONS)
                .setSmallIcon(R.drawable.ic_complication)
                .setColor(GOLD)
                .setContentTitle(ctx.getString(R.string.mosque_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build(),
        )
        app.seli.settings.update { if (it.mosqueRemindOn == on) it.copy(mosqueRemindOn = null) else it }
    }

    /**
     * Le prochain rappel seulement. Le réveil d'un rappel ne reprogramme pas la question de la veille (et
     * inversement) : les soirs de veille, la question et le rappel de l'Icha sonnent au même instant ; chacun
     * réarmait l'autre « tout de suite » avant qu'il soit noté comme livré, d'où une double vibration (revue du 02/12).
     */
    private suspend fun scheduleReminder(context: Context) {
        val app = context.applicationContext
        val settings = app.seli.settings.readOrNull() ?: return
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val now = clock.instant()
        val remind = pending(app, ACTION_REMIND, 1)
        // Sans permission de notification, aucun réveil (la question de la veille reste dans l'écran Aujourd'hui).
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val next = if (settings.onboardingDone && canNotify(app)) {
            ReminderPlan.next(
                now, settings, delivered(app, LAST_REMINDER, now), STALE,
                // Pas de mémoire du rappel programmé (première fois) : aucun rattrapage.
                scheduled = prefs.getString(SCHEDULED_REMINDER, "") ?: "",
                delivered = prefs.getString(DELIVERED_REMINDER, null),
                deliveredAt = deliveredAt(prefs),
            )
        } else {
            null
        }
        prefs.edit { putString(SCHEDULED_REMINDER, next?.id ?: "") }
        if (next == null) {
            alarms.cancel(remind)
        } else {
            // Heure passée = rappel programmé, dû, pas encore livré : tout de suite.
            setReminderAlarm(app, alarms, maxOf(next.at, now), remind)
        }
    }

    /** La prochaine question de la veille seulement (voir [scheduleReminder]). */
    private suspend fun scheduleAsk(context: Context) {
        val app = context.applicationContext
        val settings = app.seli.settings.readOrNull() ?: return
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val now = clock.instant()
        val notify = canNotify(app)
        val ask = pending(app, ACTION_ASK, 2)
        val askAt = if (settings.onboardingDone && notify) EveQuestion.nextAsk(now, settings, delivered(app, LAST_ASK, now)) else null
        if (askAt == null) alarms.cancel(ask) else setAskAlarm(app, alarms, maxOf(askAt, now), ask)
        // La question en attente reste affichée tant qu'elle n'est pas répondue ; sinon on la retire.
        if (EveQuestion.pending(now, settings) == null) NotificationManagerCompat.from(app).cancel(NOTIF_QUESTION)
    }

    /**
     * Rappel de prière : à l'heure exacte si l'utilisateur l'a autorisé (passe aussi en veille profonde). Sinon, réveils
     * relais livrés même en veille profonde ([WakeRelay], BC97, décision du 08/12) : avant, `setWindow` attendait la
     * fenêtre de maintenance suivante de la montre et le rappel arrivait trop tard (Fajr et Dhohr perdus sur la Pixel
     * Watch 3 de Daouda). L'heure visée est gardée : un relais arrivé avant elle ne fait que poser le suivant ([relayed]).
     */
    private fun setReminderAlarm(context: Context, alarms: AlarmManager, at: Instant, pi: PendingIntent) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putLong(TARGET_REMINDER, at.toEpochMilli()) }
        if (canScheduleExact(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, WakeRelay.next(clock.instant(), at).toEpochMilli(), pi)
        }
    }

    /**
     * Question de la veille : à l'heure exacte si autorisé, sinon dans une fenêtre de 10 min (`setWindow`), qui peut
     * attendre le réveil suivant de la montre. Pas de relais : Android ne livre en veille profonde qu'un réveil
     * `setAndAllowWhileIdle` toutes les 9 minutes par appli ; ils sont gardés pour les rappels de prière. La question
     * reste affichée jusqu'à la réponse : un retard ne la perd pas.
     */
    private fun setAskAlarm(context: Context, alarms: AlarmManager, at: Instant, pi: PendingIntent) {
        if (canScheduleExact(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), Duration.ofMinutes(10).toMillis(), pi)
        }
    }

    /**
     * Relais d'un rappel arrivé avant l'heure visée (sans heure exacte) : poser le suivant, plus près, et rien d'autre.
     * Faux à l'heure visée (2 s de marge, comme [ReminderPlan.due]) : le rappel est alors traité normalement.
     */
    private fun relayed(context: Context, pi: PendingIntent): Boolean {
        val target = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(TARGET_REMINDER, 0L)
        if (target == 0L) return false
        val at = Instant.ofEpochMilli(target)
        if (clock.instant() >= at.minusSeconds(2)) return false
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return false
        setReminderAlarm(context, alarms, at, pi)
        return true
    }

    /**
     * Dernier rappel (ou dernière question) livré, à part des réglages (pas de recalcul des surfaces à chaque
     * rappel). Absent (1er lancement) : maintenant, pour ne pas rattraper un rappel d'avant l'installation.
     */
    private fun delivered(context: Context, key: String, now: Instant): Instant {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(key)) prefs.edit { putLong(key, now.toEpochMilli()) }
        return Instant.ofEpochMilli(prefs.getLong(key, now.toEpochMilli()))
    }

    private fun markDelivered(context: Context, key: String, at: Instant) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putLong(key, at.toEpochMilli()) }

    /** Heure prévue du dernier rappel livré ; null : inconnue (livré par une version d'avant le 11/12). */
    private fun deliveredAt(prefs: android.content.SharedPreferences): Instant? =
        prefs.getLong(DELIVERED_AT, 0L).takeIf { it != 0L }?.let(Instant::ofEpochMilli)

    private const val PREFS = "seli_reminders"
    private const val LAST_REMINDER = "last_reminder"
    private const val LAST_ASK = "last_ask"
    private const val SCHEDULED_REMINDER = "scheduled_reminder"
    private const val DELIVERED_REMINDER = "delivered_reminder"
    private const val DELIVERED_AT = "delivered_at"
    private const val TARGET_REMINDER = "target_reminder"

    private fun pending(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code,
        Intent(context, ReminderReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun canNotify(context: Context) =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Notifie seulement si la permission est accordée (Android 13+) ; refus = rien, sans plantage. */
    internal fun notify(context: Context, id: Int, notification: android.app.Notification) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // permission retirée entre-temps
        }
    }

    /** Le réveil d'un rappel a sonné : vibrer pour le rappel dû, puis programmer le suivant. */
    internal suspend fun onRemind(context: Context) {
        val app = context.applicationContext
        if (relayed(app, pending(app, ACTION_REMIND, 1))) return
        val settings = app.seli.settings.readOrNull() ?: return
        val now = clock.instant()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val due = ReminderPlan.due(now, settings, STALE, prefs.getString(DELIVERED_REMINDER, null), deliveredAt(prefs))
        val zone = settings.place?.zoneId
        if (due != null && zone != null && canNotify(app)) {
            val ctx = app.withAppLocale()
            val labels = Labels(ctx)
            val (title, text) = when (due) {
                is Reminder.Prayer -> prayerTitle(ctx, labels, due, settings) to labels.time(due.event.time, zone).let {
                    // Rappel en avance : « À 13:00 », pour ne pas croire qu'elle commence maintenant.
                    if (due.advanceMinutes > 0) ctx.getString(R.string.notif_jumuah_text, it) else it
                }.let { text ->
                    // Iqama réglée pour cette prière (17/12) : « 16:32 · Iqama 16:42 ».
                    iqama(due, settings)?.let { ctx.getString(R.string.notif_iqama_text, text, labels.time(it, zone)) } ?: text
                }
                is Reminder.Imsak -> ctx.getString(R.string.imsak) to ctx.getString(
                    R.string.notif_imsak_text,
                    labels.time(PrayerTime(due.at, due.fajr.approximate), zone),
                    labels.time(due.fajr, zone),
                )
            }
            // Jusqu'à la prière suivante (décision du 09/12 : un Fajr vibré pendant le sommeil se voit encore au réveil).
            val shown = ReminderPlan.shownUntil(due, settings)?.let { Duration.between(now, it) }
                ?.takeIf { !it.isNegative && !it.isZero } ?: SHOWN_FALLBACK
            val channel = channelOf(due, settings, now, AdhanService.audible(app))
            fun reminder(channel: String) = NotificationCompat.Builder(app, channel)
                .setSmallIcon(R.drawable.ic_complication)
                .setColor(GOLD)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setTimeoutAfter(shown.toMillis())
                .setContentIntent(openApp(app))
            val adhan = channel == CHANNEL_ADHAN || channel == CHANNEL_ADHAN_STRONG
            val started = adhan && AdhanService.start(
                app,
                playing = reminder(channel)
                    .addAction(0, ctx.getString(R.string.adhan_stop), AdhanService.pending(app, AdhanService.ACTION_STOP))
                    .setDeleteIntent(AdhanService.pending(app, AdhanService.ACTION_DISMISSED))
                    .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                    .build(),
                // L'adhan fini, le même rappel sans le bouton, sans vibrer de nouveau.
                after = reminder(channel).setOnlyAlertOnce(true).build(),
            )
            // Une notification refusée par le système ne doit pas couper la suite des rappels (revue du 11/12).
            try {
                if (!started) {
                    // Même notification que celle de l'adhan : s'il joue encore, « Arrêter » disparaîtrait.
                    app.stopService(Intent(app, AdhanService::class.java))
                    notify(app, NOTIF_REMINDER, reminder(channelOf(due, settings, now, audible = false)).build())
                }
            } catch (e: RuntimeException) {
                android.util.Log.w("Seli", "rappel non affiché", e)
            }
        }
        if (due != null) prefs.edit { putString(DELIVERED_REMINDER, due.id).putLong(DELIVERED_AT, due.at.toEpochMilli()) }
        markDelivered(app, LAST_REMINDER, now)
        scheduleReminder(app)
    }

    private fun iqama(due: Reminder.Prayer, settings: tech.bagaly.seli.core.settings.SeliSettings): PrayerTime? {
        val place = settings.place ?: return null
        return SeliDay.times(due.event.date, place, settings)?.let { Iqama.of(it, due.event.kind, settings) }
    }

    /** Titre d'un rappel de prière : « Iftar » pour le Maghrib d'un jour de jeûne (décision du 02/12, Q5). */
    internal fun prayerTitle(ctx: Context, labels: Labels, due: Reminder.Prayer, settings: tech.bagaly.seli.core.settings.SeliSettings): String {
        val fasting = settings.ramadanMode == tech.bagaly.seli.core.settings.RamadanMode.AUTO &&
            settings.hijriOf(due.event.date)?.month == tech.bagaly.seli.core.hijri.HijriDate.RAMADAN
        return if (due.event.kind == PrayerKind.MAGHRIB && fasting) ctx.getString(R.string.iftar) else labels.prayer(due.event)
    }

    /** Le réveil de la question de la veille a sonné : la poser si elle est toujours en attente. */
    internal suspend fun onAsk(context: Context) {
        val app = context.applicationContext
        val settings = app.seli.settings.readOrNull() ?: return
        val eve = EveQuestion.pending(clock.instant(), settings)
        val zone = settings.place?.zoneId
        if (eve != null && zone != null && canNotify(app)) showQuestion(app, eve, zone)
        markDelivered(app, LAST_ASK, clock.instant())
        scheduleAsk(app)
    }

    private fun showQuestion(context: Context, eve: Eve, zone: java.time.ZoneId) {
        val ctx = context.withAppLocale()
        val today = LocalDate.now(clock.withZone(zone))
        val texts = Labels(ctx).eveQuestion(eve, EveQuestion.daysAfterEve(eve, today))
        val answers = texts.answers
        val body = listOfNotNull(texts.question.takeIf { texts.title != null }, texts.subtitle).joinToString(" ")
        val builder = NotificationCompat.Builder(context, CHANNEL_QUESTIONS)
            // Même question encore affichée (réveil en double) : mise à jour sans nouvelle vibration.
            .setOnlyAlertOnce(true)
            .setSmallIcon(R.drawable.ic_complication)
            .setColor(GOLD)
            .setContentTitle(texts.title ?: texts.question)
            .apply { if (body.isNotEmpty()) setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)) }
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(context))
            // Les réponses disent « demain » : la notification ne doit pas survivre à minuit (elle est reposée
            // au Chourouq avec « aujourd'hui »).
            .setTimeoutAfter(Duration.between(clock.instant(), today.plusDays(1).atStartOfDay(zone).toInstant()).toMillis())
        answers.forEachIndexed { i, (answer, label) ->
            val intent = Intent(context, EveAnswerReceiver::class.java)
                .setAction(ACTION_ANSWER)
                .putExtra(EXTRA_ANSWER, answer.name)
                .putExtra(EXTRA_EVE_DATE, eve.date.toString())
            val pi = PendingIntent.getBroadcast(context, 100 + i, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(0, label, pi)
        }
        notify(context, NOTIF_QUESTION, builder.build())
    }

    /** Enregistre la réponse (depuis la notification ou l'écran Aujourd'hui). */
    suspend fun answer(context: Context, eveDate: LocalDate, answer: EveAnswer) {
        val app = context.applicationContext
        val repo = app.seli.settings
        repo.update { s ->
            val eve = EveQuestion.eveOn(eveDate, s) ?: return@update s
            if (answer == EveAnswer.NOT_YET) {
                EveQuestion.notYet(clock.instant(), eve, s)
            } else {
                EveQuestion.answer(eve, answer, s)
            }
        }
        NotificationManagerCompat.from(app).cancel(NOTIF_QUESTION)
        schedule(app)
    }
}

/** Réveils des rappels et de la question de la veille. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        Reminders.scope.launch {
            try {
                when (intent.action) {
                    "tech.bagaly.seli.action.REMIND" -> Reminders.onRemind(context)
                    "tech.bagaly.seli.action.ASK_EVE" -> Reminders.onAsk(context)
                    Reminders.ACTION_MOSQUE -> Reminders.onMosque(context)
                }
            } finally {
                result.finish()
            }
        }
    }
}

/** Réponse donnée depuis la notification de la question de la veille. */
class EveAnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Reminders.ACTION_ANSWER) return
        val answer = intent.getStringExtra(Reminders.EXTRA_ANSWER)?.let { a -> EveAnswer.entries.firstOrNull { it.name == a } } ?: return
        val date = intent.getStringExtra(Reminders.EXTRA_EVE_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        val result = goAsync()
        Reminders.scope.launch {
            try {
                Reminders.answer(context, date, answer)
            } finally {
                result.finish()
            }
        }
    }
}

