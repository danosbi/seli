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
    fun `jour special - rien les jours ordinaires, ni texte ni description (BC100)`() {
        // Le premier jour sans pastille de décembre 2026, à midi. Avant le 09/12 : la date hégirienne (recette du
        // 04/12, point 9), que TalkBack lisait sur la pastille vide du cadran Seli.
        val now = (1..31).map { at(LocalDate.of(2026, 12, it), 12) }.first { SeliDay.snapshot(it, settings)!!.badge == null }
        val short = current(SpecialDayService::class.java, ComplicationType.SHORT_TEXT, now) as ShortTextComplicationData
        assertEquals("", short.text.str())
        assertEquals("", short.contentDescription!!.str())
        val long = current(SpecialDayService::class.java, ComplicationType.LONG_TEXT, now) as LongTextComplicationData
        assertEquals("", long.text.str())
        assertEquals("", long.contentDescription!!.str())
    }

    @Test
    fun `TalkBack - prochaine priere, compte a rebours et priere d'apres lus en clair (BC100)`() {
        // 10 h le 7 décembre 2026 à Paris : prochaine Dhohr (vers 12 h 45), d'après Asr. Durée jamais en « 2:45 »
        // (lu comme une heure) : « 2 h 45 min ». Valeur de repli (Robolectric n'évalue pas la valeur dynamique).
        val now = at(LocalDate.of(2026, 12, 7), 10)
        val duration = Regex("""(\d+ h \d+ min|\d+ h|\d+ min)""")
        val next = (current(NextPrayerService::class.java, ComplicationType.RANGED_VALUE, now) as androidx.wear.watchface.complications.data.RangedValueComplicationData).contentDescription.str()!!
        // Le cadre de la prochaine prière couvre les deux colonnes du cadran : il lit aussi la prière d'après (BC102).
        assertTrue(next, Regex("""Dhohr à \d{2}:\d{2}, dans ${duration.pattern}, puis Asr à \d{2}:\d{2}""").matches(next))
        val countdown = (current(CountdownService::class.java, ComplicationType.SHORT_TEXT, now) as ShortTextComplicationData).contentDescription.str()!!
        assertTrue(countdown, Regex("""Dhohr dans ${duration.pattern}""").matches(countdown))
        val following = (current(FollowingPrayerService::class.java, ComplicationType.SHORT_TEXT, now) as ShortTextComplicationData).contentDescription.str()!!
        assertTrue(following, Regex("""Asr à \d{2}:\d{2}""").matches(following))
    }

    @Test
    fun `TalkBack - la ligne des dates se lit d'un seul cadre, date du jour puis date hegirienne (BC102)`() {
        // Lundi 7 décembre 2026 à 10 h, Paris.
        val long = current(HijriDateService::class.java, ComplicationType.LONG_TEXT, at(LocalDate.of(2026, 12, 7), 10)) as LongTextComplicationData
        val spoken = long.contentDescription.str()!!
        assertTrue(spoken, Regex("""lundi 7 décembre, \d{1,2} \S.* 1448""").matches(spoken))
        // Le texte affiché ne change pas : la date hégirienne seule (le cadran dessine la date du jour à côté).
        assertTrue(long.text.str()!!, !long.text.str()!!.contains("décembre"))
        // Le créneau qui commence à minuit lit le nouveau jour, sans attendre le Fajr.
        val midnight = LocalDate.of(2026, 12, 8).atStartOfDay(paris.zoneId).toInstant()
        val entry = service(HijriDateService::class.java).timeline(ComplicationType.LONG_TEXT, at(LocalDate.of(2026, 12, 7), 22), settings)
            .timelineEntries!!.single { it.validity.start == midnight }
        val night = (entry.complicationData as LongTextComplicationData).contentDescription.str()!!
        assertTrue(night, night.startsWith("mardi 8 décembre, "))
    }

    @Test
    fun `TalkBack - le decor n'est pas lu (BC100)`() {
        val decor = current(DecorService::class.java, ComplicationType.SMALL_IMAGE, at(LocalDate.of(2026, 12, 7), 10)) as androidx.wear.watchface.complications.data.SmallImageComplicationData
        assertEquals("", decor.contentDescription.str())
        // Sans action au toucher : sinon la montre le propose à TalkBack, « Sans libellé » (BC101, Pixel Watch 3).
        assertEquals(null, decor.tapAction)
    }
}
