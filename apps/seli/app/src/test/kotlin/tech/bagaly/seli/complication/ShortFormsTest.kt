package tech.bagaly.seli.complication

import android.content.Context
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.R
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.ui.Labels
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.chrono.HijrahDate

/**
 * Recette du 04/12 au soir, points 7 à 10 : complications dans les emplacements courts des autres cadrans (Bogolan,
 * Classica, Numérique, Utilita).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class ShortFormsTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)

    private fun ComplicationText?.str(): String? = this?.getTextAt(context.resources, Instant.now())?.toString()

    private fun <T : SeliComplicationService> service(cls: Class<T>): T = Robolectric.buildService(cls).create().get()

    private fun current(cls: Class<out SeliComplicationService>, type: ComplicationType, at: Instant): ComplicationData =
        service(cls).timeline(type, at, settings).defaultComplicationData

    private fun at(date: LocalDate, hour: Int): Instant = date.atTime(LocalTime.of(hour, 0)).atZone(paris.zoneId).toInstant()

    @Test
    fun `point 10 - chaque apercu court tient dans un emplacement rond`() {
        for (cls in listOf(NextPrayerService::class.java, FollowingPrayerService::class.java, CountdownService::class.java,
            SpecialDayService::class.java, HijriDateService::class.java)) {
            val data = service(cls).getPreviewData(ComplicationType.SHORT_TEXT) as ShortTextComplicationData
            val text = data.text.str()!!
            assertTrue("${cls.simpleName} : « $text » (7 caractères au plus)", text.length <= 7)
            data.title.str()?.let { assertTrue("${cls.simpleName} : titre « $it »", it.length <= 9) }
        }
        val special = service(SpecialDayService::class.java).getPreviewData(ComplicationType.SHORT_TEXT) as ShortTextComplicationData
        assertEquals("Blanc", special.text.str())
        assertEquals("Jour", special.title.str())
    }

    @Test
    fun `point 7 - priere d'apres avec son nom en titre et un soleil le jour, un croissant le soir`() {
        val day = LocalDate.of(2026, 12, 7)
        // 10 h : prochaine Dhohr, d'après Asr (soleil) ; 17 h 30 : prochaine Icha, d'après Fajr (croissant).
        val morning = current(FollowingPrayerService::class.java, ComplicationType.SHORT_TEXT, at(day, 10)) as ShortTextComplicationData
        assertEquals("Asr", morning.title.str())
        assertEquals(R.drawable.ic_sun, morning.monochromaticImage!!.image.resId)
        val evening = current(FollowingPrayerService::class.java, ComplicationType.SHORT_TEXT, at(day, 17).plusSeconds(1800)) as ShortTextComplicationData
        assertEquals("Fajr", evening.title.str())
        assertEquals(R.drawable.ic_complication, evening.monochromaticImage!!.image.resId)
    }

    @Test
    fun `point 8 - date hegirienne courte avec croissant, mois dans le texte s'il tient en 7 caracteres`() {
        val labels = Labels(context)
        // Le 5 Safar et le 25 Joumada II 1448 (midi : la date ne change qu'au Maghrib).
        for ((month, dayOfMonth) in listOf(2 to 5, 6 to 25)) {
            val date = LocalDate.from(HijrahDate.of(1448, month, dayOfMonth))
            val now = at(date, 12)
            val h = SeliDay.snapshot(now, settings)!!.hijri!!
            val data = current(HijriDateService::class.java, ComplicationType.SHORT_TEXT, now) as ShortTextComplicationData
            val tiny = labels.hijriMonthTiny(h)
            val both = "${h.day} $tiny"
            assertEquals(if (both.length <= 7) both else h.day.toString(), data.text.str())
            assertEquals(tiny, data.title.str())
            assertEquals(R.drawable.ic_complication, data.monochromaticImage!!.image.resId)
        }
        val safar = SeliDay.snapshot(at(LocalDate.from(HijrahDate.of(1448, 2, 5)), 12), settings)!!.hijri!!
        if (safar.day < 10) {
            val data = current(HijriDateService::class.java, ComplicationType.SHORT_TEXT, at(LocalDate.from(HijrahDate.of(1448, 2, 5)), 12))
            assertEquals("${safar.day} Safar", (data as ShortTextComplicationData).text.str())
        }
    }

    @Test
    fun `point 9 - jour special jamais vide, la date hegirienne les jours ordinaires`() {
        val labels = Labels(context)
        // Le premier jour sans pastille de décembre 2026, à midi.
        val now = (1..31).map { at(LocalDate.of(2026, 12, it), 12) }.first { SeliDay.snapshot(it, settings)!!.badge == null }
        val h = SeliDay.snapshot(now, settings)!!.hijri!!
        val short = current(SpecialDayService::class.java, ComplicationType.SHORT_TEXT, now) as ShortTextComplicationData
        assertEquals(labels.hijriMonthTiny(h), short.title.str())
        assertNotNull(short.monochromaticImage)
        val long = current(SpecialDayService::class.java, ComplicationType.LONG_TEXT, now) as LongTextComplicationData
        assertEquals(labels.hijriCompact(h), long.text.str())
        // Le cadran Seli ne dessine pas de pastille pour un titre de quatre espaces sans chasse.
        assertEquals("​".repeat(4), long.title.str())
    }
}
