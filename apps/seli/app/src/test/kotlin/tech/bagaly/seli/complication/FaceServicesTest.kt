package tech.bagaly.seli.complication

import android.content.Context
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Les deux complications de Galet et Aiguilles (24/12/2026) ; les règles elles-mêmes : FaceDayTest, dans core/. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class FaceServicesTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val noIqama = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)
    private val withIqama = noIqama.copy(iqama = mapOf(PrayerKind.ASR to 12))
    private val monday = LocalDate.of(2026, 12, 7)

    private fun ComplicationText?.str(): String? = this?.getTextAt(context.resources, Instant.now())?.toString()

    private fun asr(): Instant = SeliDay.times(monday, paris, noIqama)!![PrayerKind.ASR].instant

    private fun timeline(cls: Class<out SeliComplicationService>, type: ComplicationType, now: Instant, settings: SeliSettings) =
        Robolectric.buildService(cls).create().get().timeline(type, now, settings)

    private fun line(now: Instant, settings: SeliSettings): ShortTextComplicationData =
        timeline(FaceLineService::class.java, ComplicationType.SHORT_TEXT, now, settings).defaultComplicationData as ShortTextComplicationData

    @Test
    fun `la priere porte son numero dans les bornes de la jauge`() {
        val now = asr().minusSeconds(33 * 60)
        val data = timeline(FacePrayerService::class.java, ComplicationType.RANGED_VALUE, now, noIqama).defaultComplicationData as RangedValueComplicationData
        assertEquals("Asr", data.title.str())
        assertEquals(4f, data.min / FacePrayerService.NUMBER_STEP, 0f)
        assertEquals(33 * 60f, data.max - data.value, 1f)
        assertTrue(data.contentDescription.str()!!, Regex("""Asr à \d{2}:\d{2}, dans 33 min""").matches(data.contentDescription.str()!!))
    }

    @Test
    fun `avant l'adhan, l'heure de l'iqama - apres, le compte a rebours, puis plus rien`() {
        val before = line(asr().minusSeconds(60), withIqama)
        assertEquals("Iqama", before.title.str())
        assertTrue(before.text.str()!!, Regex("""\d{2}:\d{2}""").matches(before.text.str()!!))
        assertEquals(R.drawable.ic_minaret, before.monochromaticImage!!.image.resId)
        val during = line(asr().plusSeconds(4 * 60), withIqama)
        assertNull(during.title.str())
        assertEquals("Iqama dans 8 min", during.text.str())
        assertEquals("Iqama dans 8 min", during.contentDescription.str())
        // Aucune iqama réglée pour le Maghrib : texte vide, que TalkBack ne lit pas.
        val after = line(asr().plusSeconds(12 * 60), withIqama)
        assertEquals("", after.text.str())
        assertEquals("", after.contentDescription.str())
    }

    @Test
    fun `la montre change de ligne toute seule a l'iqama`() {
        val entries = timeline(FaceLineService::class.java, ComplicationType.SHORT_TEXT, asr().minusSeconds(60), withIqama).timelineEntries!!
        val iqama = asr().plusSeconds(12 * 60)
        val countdown = entries.single { it.validity.start == asr() }
        assertEquals(iqama, countdown.validity.end)
        assertEquals("Iqama dans 12 min", (countdown.complicationData as ShortTextComplicationData).text.str())
        assertEquals("", (entries.single { it.validity.start == iqama }.complicationData as ShortTextComplicationData).text.str())
    }

    @Test
    fun `Ramadan - iftar avec le soleil couchant`() {
        val noon = LocalDate.of(2027, 2, 20).atTime(11, 0).atZone(paris.zoneId).toInstant()
        val data = line(noon, noIqama)
        assertEquals("Iftar", data.title.str())
        assertEquals(R.drawable.ic_sunset, data.monochromaticImage!!.image.resId)
    }

    @Test
    fun `la valeur dit au cadran de quoi parle la ligne`() {
        fun code(now: Instant, settings: SeliSettings): Float =
            (timeline(FaceLineService::class.java, ComplicationType.RANGED_VALUE, now, settings).defaultComplicationData as RangedValueComplicationData).value
        val ramadan = LocalDate.of(2027, 2, 20)
        assertEquals(0f, code(asr(), noIqama), 0f)
        assertEquals(1f, code(asr().minusSeconds(60), withIqama), 0f)
        assertEquals(2f, code(asr().plusSeconds(60), withIqama), 0f)
        assertEquals(3f, code(ramadan.atTime(11, 0).atZone(paris.zoneId).toInstant(), noIqama), 0f)
        assertEquals(4f, code(ramadan.atTime(22, 0).atZone(paris.zoneId).toInstant(), noIqama), 0f)
    }

    @Test
    fun `date hegirienne - forme courte en titre pour les mois longs seulement`() {
        fun date(day: LocalDate): LongTextComplicationData {
            val noon = day.atTime(12, 0).atZone(paris.zoneId).toInstant()
            val data: ComplicationData = timeline(HijriDateService::class.java, ComplicationType.LONG_TEXT, noon, noIqama).defaultComplicationData
            return data as LongTextComplicationData
        }
        assertNull(date(monday).title.str())
        val long = date(LocalDate.of(2027, 5, 5))
        assertTrue(long.text.str()!!, long.text.str()!!.length > 18)
        assertTrue(long.title.str()!!, long.title.str()!!.contains("Dhul-qi."))
    }
}
