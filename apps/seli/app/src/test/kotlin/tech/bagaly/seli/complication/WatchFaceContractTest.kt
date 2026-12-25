package tech.bagaly.seli.complication

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicFloat
import androidx.wear.protolayout.expression.pipeline.DynamicTypeBindingRequest
import androidx.wear.protolayout.expression.pipeline.DynamicTypeEvaluator
import androidx.wear.protolayout.expression.pipeline.DynamicTypeValueReceiver
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.chrono.HijrahDate

/**
 * Le contrat entre Seli et les cadrans (docs/contrat-cadrans.md) : ce que reçoivent des cadrans déjà vendus, que Seli ne
 * peut pas corriger. Un test qui échoue ici annonce un cadran cassé : garder l'ancien comportement, ou changer le numéro de
 * version du contrat et prévenir les cadrans.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class WatchFaceContractTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)

    private val thursday = LocalDate.of(2026, 12, 24)
    private val firstFast = LocalDate.from(HijrahDate.of(1448, 9, 1))

    @Before
    fun use24HourClock() {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
    }

    // --- Outils ---

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Instant =
        date.atTime(LocalTime.of(hour, minute)).atZone(paris.zoneId).toInstant()

    private fun prayer(date: LocalDate, kind: PrayerKind): Instant = SeliDay.times(date, paris, settings)!![kind].instant

    private fun ComplicationText?.shown(): String? = this?.getTextAt(context.resources, Instant.EPOCH)?.toString()

    private fun clock(instant: Instant): String = instant.atZone(paris.zoneId).toLocalTime().toString().take(5)

    /** Ce que la montre affiche à [shownAt] après une demande de données faite à [requestedAt]. */
    private fun shown(
        service: Class<out SeliComplicationService>,
        type: ComplicationType,
        requestedAt: Instant,
        shownAt: Instant = requestedAt,
        settings: SeliSettings = this.settings,
    ): ComplicationData {
        val timeline = Robolectric.buildService(service).create().get().timeline(type, requestedAt, settings)
        val entry = timeline.timelineEntries.orEmpty().firstOrNull { shownAt >= it.validity.start && shownAt < it.validity.end }
        return entry?.complicationData ?: timeline.defaultComplicationData
    }

    private fun nextPrayer(requestedAt: Instant, shownAt: Instant = requestedAt): RangedValueComplicationData =
        shown(NextPrayerService::class.java, ComplicationType.RANGED_VALUE, requestedAt, shownAt) as RangedValueComplicationData

    private fun hijriDate(requestedAt: Instant, shownAt: Instant = requestedAt): String? =
        (shown(HijriDateService::class.java, ComplicationType.LONG_TEXT, requestedAt, shownAt) as LongTextComplicationData).text.shown()

    /** La valeur que la montre calcule seule à [instant], sans réveiller Seli. */
    private fun RangedValueComplicationData.valueAt(instant: Instant): Float {
        val evaluator = DynamicTypeEvaluator(DynamicTypeEvaluator.Config.Builder().setClock { instant }.build())
        var value: Float? = null
        val receiver = object : DynamicTypeValueReceiver<Float> {
            override fun onData(newData: Float) { value = newData }
            override fun onInvalidated() = error("valeur dynamique non calculable")
        }
        val expression: DynamicFloat = checkNotNull(dynamicValue) { "la valeur n'avance plus seule" }
        evaluator.bind(DynamicTypeBindingRequest.forDynamicFloat(expression, Runnable::run, receiver)).use { it.startEvaluation() }
        return checkNotNull(value)
    }

    /** Titre, heure et durée du moment affiché : de [since] à [target]. */
    private fun assertMoment(data: RangedValueComplicationData, title: String, since: Instant, target: Instant) {
        assertEquals(title, data.title.shown())
        assertEquals(clock(target), data.text.shown())
        assertEquals("minimum", 0f, data.min)
        assertEquals("maximum : durée totale en secondes", Duration.between(since, target).seconds.toFloat(), data.max)
    }

    // --- Services et types ---

    @Test
    fun `services - noms, types et acces sans restriction de cadran`() {
        val supportedTypes = mapOf(
            "NextPrayerService" to "RANGED_VALUE,SHORT_TEXT,LONG_TEXT",
            "FollowingPrayerService" to "SHORT_TEXT,LONG_TEXT",
            "CountdownService" to "SHORT_TEXT,LONG_TEXT",
            "HijriDateService" to "LONG_TEXT,SHORT_TEXT",
            "FacePrayerService" to "RANGED_VALUE",
            "FaceLineService" to "RANGED_VALUE,SHORT_TEXT,LONG_TEXT",
        )
        for ((name, types) in supportedTypes) {
            val component = ComponentName("tech.bagaly.seli", "tech.bagaly.seli.complication.$name")
            val service = context.packageManager.getServiceInfo(component, PackageManager.GET_META_DATA)
            assertTrue("$name exporté", service.exported)
            assertEquals(name, types, service.metaData.getString("android.support.wearable.complications.SUPPORTED_TYPES"))
            assertEquals("$name : aucun cadran écarté", null, service.metaData.getString("android.support.wearable.complications.SAFE_WATCH_FACES"))
        }
    }

    // --- Prochaine prière ---

    @Test
    fun `jour normal - nom, heure, duree totale et toucher`() {
        val data = nextPrayer(at(thursday, 10))
        assertMoment(data, "Dhohr", since = prayer(thursday, PrayerKind.SUNRISE), target = prayer(thursday, PrayerKind.DHUHR))
        assertNotNull("toucher ouvre Seli", data.tapAction)
    }

    @Test
    fun `valeur - secondes ecoulees, maximum moins valeur donne les minutes pleines qui restent`() {
        val sunrise = prayer(thursday, PrayerKind.SUNRISE)
        val dhuhr = prayer(thursday, PrayerKind.DHUHR)
        val data = nextPrayer(sunrise)
        assertEquals("au début", 0f, data.valueAt(sunrise))
        assertEquals("à la prière", data.max, data.valueAt(dhuhr))
        for (secondsLeft in listOf(1L, 59, 60, 61, 3_599, 3_600, 3_601, 10_000)) {
            val remaining = data.max - data.valueAt(dhuhr.minusSeconds(secondsLeft))
            assertEquals("$secondsLeft s avant", (secondsLeft / 60 * 60).toFloat(), remaining)
        }
    }

    @Test
    fun `valeur - la montre l'avance seule, sans nouvelle demande`() {
        val requestedAt = at(thursday, 10)
        val data = nextPrayer(requestedAt)
        assertEquals(1_800f, data.valueAt(requestedAt.plusSeconds(1_800)) - data.valueAt(requestedAt))
    }

    @Test
    fun `vendredi - Joumou'a a la place du Dhohr`() {
        val friday = thursday.plusDays(1)
        assertMoment(nextPrayer(at(friday, 10)), "Joumou'a", prayer(friday, PrayerKind.SUNRISE), prayer(friday, PrayerKind.DHUHR))
    }

    @Test
    fun `passage de minuit - le Fajr et sa duree ne changent pas`() {
        val friday = thursday.plusDays(1)
        val requestedAt = at(thursday, 22)
        for (shownAt in listOf(requestedAt, at(friday, 0), at(friday, 0, 1))) {
            val data = nextPrayer(requestedAt, shownAt)
            assertMoment(data, "Fajr", since = prayer(thursday, PrayerKind.ISHA), target = prayer(friday, PrayerKind.FAJR))
            assertTrue("valeur dans les bornes à $shownAt", data.valueAt(shownAt) in data.min..data.max)
        }
    }

    @Test
    fun `veille du Ramadan - Maghrib, puis Imsak des le Maghrib passe`() {
        val eve = firstFast.minusDays(1)
        val maghrib = prayer(eve, PrayerKind.MAGHRIB)
        val requestedAt = maghrib.minusSeconds(600)
        assertMoment(nextPrayer(requestedAt), "Maghrib", since = prayer(eve, PrayerKind.ASR), target = maghrib)
        val imsak = prayer(firstFast, PrayerKind.FAJR).minusSeconds(settings.safeImsakMinutes * 60L)
        assertMoment(nextPrayer(requestedAt, shownAt = maghrib), "Imsak", since = maghrib, target = imsak)
    }

    @Test
    fun `jour de jeune - Fajr apres l'imsak, Iftar toute la journee, puis Imsak`() {
        val fajr = prayer(firstFast, PrayerKind.FAJR)
        val imsak = fajr.minusSeconds(settings.safeImsakMinutes * 60L)
        val iftar = prayer(firstFast, PrayerKind.MAGHRIB)
        val nextImsak = prayer(firstFast.plusDays(1), PrayerKind.FAJR).minusSeconds(settings.safeImsakMinutes * 60L)
        val requestedAt = at(firstFast, 0, 30)
        assertMoment(nextPrayer(requestedAt, shownAt = imsak), "Fajr", since = imsak, target = fajr)
        assertMoment(nextPrayer(requestedAt, shownAt = fajr), "Iftar", since = imsak, target = iftar)
        assertMoment(nextPrayer(requestedAt, shownAt = at(firstFast, 14)), "Iftar", since = imsak, target = iftar)
        assertMoment(nextPrayer(requestedAt, shownAt = iftar), "Imsak", since = iftar, target = nextImsak)
    }

    // --- Prochaine prière des cadrans, Dhohr et Asr gardés pendant le Ramadan ---

    private fun facePrayer(shownAt: Instant): RangedValueComplicationData =
        shown(FacePrayerService::class.java, ComplicationType.RANGED_VALUE, shownAt) as RangedValueComplicationData

    /** Numéro lu par le cadran : la partie entière du minimum divisé par 100 000. */
    private fun RangedValueComplicationData.prayerNumber(): Float = min / 100_000f

    @Test
    fun `cadrans - numero de la priere dans le minimum, duree totale dans l'ecart`() {
        val sunrise = prayer(thursday, PrayerKind.SUNRISE)
        val dhuhr = prayer(thursday, PrayerKind.DHUHR)
        val data = facePrayer(sunrise)
        assertEquals("Dhohr" to clock(dhuhr), data.title.shown() to data.text.shown())
        assertEquals(3f, data.prayerNumber())
        assertEquals(Duration.between(sunrise, dhuhr).seconds.toFloat(), data.max - data.min)
        assertEquals("la montre avance la valeur seule", 600f, data.max - data.valueAt(dhuhr.minusSeconds(600)))
        assertNotNull("toucher ouvre Seli", data.tapAction)
    }

    @Test
    fun `cadrans - jour de jeune, Dhohr et Asr restent affiches et le Maghrib porte aussi le mot Iftar`() {
        val expected = listOf(
            Triple(PrayerKind.SUNRISE, "Dhohr", 3f),
            Triple(PrayerKind.DHUHR, "Asr", 4f),
            Triple(PrayerKind.ASR, "Maghrib (Iftar)", 5f),
            Triple(PrayerKind.MAGHRIB, "Icha", 6f),
            Triple(PrayerKind.ISHA, "Fajr", 1f),
        )
        for ((previous, name, number) in expected) {
            val data = facePrayer(prayer(firstFast, previous).plusSeconds(60))
            assertEquals(name to number, data.title.shown() to data.prayerNumber())
        }
    }

    @Test
    fun `cadrans, avant le premier reglage - meme message que la prochaine priere`() {
        val data = shown(FacePrayerService::class.java, ComplicationType.RANGED_VALUE, at(thursday, 10), settings = SeliSettings())
            as RangedValueComplicationData
        assertEquals("Seli" to "Régler", data.title.shown() to data.text.shown())
        assertEquals(listOf(0f, 0f, 1f), listOf(data.value, data.min, data.max))
    }

    // --- Ligne « Iqama et iftar » ---

    @Test
    fun `ligne - valeur de 0 a 4 selon le sujet, titre absent pendant le compte a rebours`() {
        val withIqama = settings.copy(iqama = mapOf(PrayerKind.ASR to 12))
        val asr = prayer(thursday, PrayerKind.ASR)
        fun line(shownAt: Instant, settings: SeliSettings = this.settings): Triple<Float, String?, String?> {
            val data = shown(FaceLineService::class.java, ComplicationType.RANGED_VALUE, shownAt, settings = settings) as RangedValueComplicationData
            assertEquals(0f to 4f, data.min to data.max)
            return Triple(data.value, data.title.shown(), data.text.shown())
        }
        assertEquals("rien à dire", Triple(0f, null, ""), line(asr.minusSeconds(60)))
        assertEquals("heure de l'iqama", Triple(1f, "Iqama", clock(asr.plusSeconds(12 * 60))), line(asr.minusSeconds(60), withIqama))
        assertEquals("iqama toute proche", 2f to null, line(asr.plusSeconds(60), withIqama).let { it.first to it.second })
        assertEquals("iftar", 3f to "Iftar", line(at(firstFast, 11)).let { it.first to it.second })
        assertEquals("imsak", 4f to "Imsak", line(at(firstFast, 22)).let { it.first to it.second })
    }

    // --- Date hégirienne ---

    @Test
    fun `date hegirienne - change au Maghrib, pas a minuit`() {
        val eve = firstFast.minusDays(1)
        val maghrib = prayer(eve, PrayerKind.MAGHRIB)
        val requestedAt = maghrib.minusSeconds(60)
        val before = hijriDate(requestedAt)!!
        assertTrue(before, Regex("""(29|30) \S+ 1448""").matches(before))
        assertEquals("1 Ramadan 1448", hijriDate(requestedAt, shownAt = maghrib))
        assertEquals("1 Ramadan 1448", hijriDate(requestedAt, shownAt = at(firstFast, 0)))
    }

    @Test
    fun `date hegirienne - titre court seulement pour une date longue`() {
        fun title(hijriMonth: Int): String? {
            val day = LocalDate.from(HijrahDate.of(1448, hijriMonth, 12))
            val data = shown(HijriDateService::class.java, ComplicationType.LONG_TEXT, at(day, 10)) as LongTextComplicationData
            return data.title.shown()
        }
        val rajab = 7
        val dhuAlHijja = 12
        assertEquals(null, title(rajab))
        val short = title(dhuAlHijja)!!
        assertTrue(short, short.startsWith("12 ") && short.endsWith(" 1448"))
    }

    // --- Sans donnée ---

    @Test
    fun `avant le premier reglage - 0 sur 1, titre Seli et texte Regler`() {
        val notConfigured = SeliSettings()
        val now = at(thursday, 10)
        val prayer = shown(NextPrayerService::class.java, ComplicationType.RANGED_VALUE, now, settings = notConfigured) as RangedValueComplicationData
        assertEquals(listOf(0f, 0f, 1f), listOf(prayer.value, prayer.min, prayer.max))
        assertEquals("Seli" to "Régler", prayer.title.shown() to prayer.text.shown())
        assertNotNull("toucher ouvre Seli", prayer.tapAction)
        // Le même message arrive à la place de la date hégirienne : le cadran le reconnaît au titre « Seli ».
        val hijri = shown(HijriDateService::class.java, ComplicationType.LONG_TEXT, now, settings = notConfigured) as LongTextComplicationData
        assertEquals("Seli" to "Régler", hijri.title.shown() to hijri.text.shown())
    }

    @Test
    fun `36 h sans recalcul - plus de donnee, jamais une priere passee`() {
        val requestedAt = at(thursday, 10)
        val limit = requestedAt.plus(Duration.ofHours(36))
        val services = mapOf(
            NextPrayerService::class.java to ComplicationType.RANGED_VALUE,
            HijriDateService::class.java to ComplicationType.LONG_TEXT,
        )
        for ((service, type) in services) {
            assertEquals("juste avant 36 h", type, shown(service, type, requestedAt, limit.minusSeconds(1)).type)
            assertTrue("à 36 h", shown(service, type, requestedAt, limit) is NoDataComplicationData)
            assertTrue("une semaine après", shown(service, type, requestedAt, limit.plus(Duration.ofDays(7))) is NoDataComplicationData)
        }
    }
}
