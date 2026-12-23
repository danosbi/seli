package tech.bagaly.seli.ui

import android.app.LocaleManager
import android.os.LocaleList
import android.provider.Settings
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.R
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriDate
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.SpecialDay
import tech.bagaly.seli.core.text.Digits
import tech.bagaly.seli.digits
import tech.bagaly.seli.ui.onboarding.OnboardingViewModel
import tech.bagaly.seli.withAppLocale
import java.time.Duration
import java.time.LocalTime

/** Arabe, turc, ourdou (chantier du 23/12) : langue, sens de lecture et chiffres choisis dans l'appli. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class NewLanguagesTest {

    private val app get() = RuntimeEnvironment.getApplication()

    private fun labels(language: String, digits: Digits = Digits.AUTO): Labels {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
        app.digits = digits
        return Labels(app.withAppLocale())
    }

    @Test
    fun `arabe - chiffres orientaux ou occidentaux partout`() {
        val east = labels("ar", Digits.EASTERN)
        assertEquals("الفجر", east.prayer(PrayerKind.FAJR))
        assertEquals("١٢:٣٠", east.clock(LocalTime.of(12, 30)))
        assertEquals("١ رمضان ١٤٤٨", east.hijri(HijriDate(1448, 9, 1)))
        assertEquals("١ س ٠٥ د", east.duration(Duration.ofMinutes(65)))
        val west = labels("ar", Digits.WESTERN)
        assertEquals("12:30", west.clock(LocalTime.of(12, 30)))
        assertEquals("1 رمضان 1448", west.hijri(HijriDate(1448, 9, 1)))
    }

    /** « 7 jours », « nuit 27 » : nombres écrits dans la traduction. */
    @Test
    fun `nombres des traductions - chiffres choisis`() {
        assertEquals("٧ أيام", labels("ar", Digits.EASTERN).withDigits(R.string.week_title))
        assertEquals("7 أيام", labels("ar", Digits.WESTERN).withDigits(R.string.week_title))
        assertEquals("فرنسا ١٥°", labels("ar", Digits.EASTERN).methodName(Method.FR15))
        assertEquals("7 jours", labels("fr", Digits.EASTERN).withDigits(R.string.week_title))
    }

    /** Pastille du cadran : deux morceaux sur une même ligne y seraient dans le désordre. */
    @Test
    fun `pastille du cadran - en arabe et en ourdou, une ligne liee ou deux lignes sures`() {
        for (lang in listOf("ar", "ur")) for (day in SpecialDay.entries) {
            val badge = Badge.Tomorrow(day)
            val l = labels(lang)
            val shown = l.badgeForFace(badge)
            assertEquals("$lang $day", l.badge(badge, short = true).replace(' ', '\u00A0'), shown.replace(' ', '\u00A0').trim('\u00A0').replace(Regex("\u00A0{2,}"), "\u00A0"))
            val pieces = shown.split(' ')
            assertEquals("$lang $day", if (l.badge(badge, short = true).length < 28) 1 else 2, pieces.size)
            if (pieces.size == 2) for (p in pieces) {
                assertEquals("$lang $day : centré", p.length - p.trimStart('\u00A0').length, p.length - p.trimEnd('\u00A0').length)
            }
        }
        assertTrue(labels("fr").badgeForFace(Badge.Tomorrow(SpecialDay.MAWLID)).contains(' '))
    }

    /** L'ourdou écrit 4, 5 et 6 autrement que l'arabe (۴۵۶). */
    @Test
    fun `ourdou - ses propres chiffres`() {
        assertEquals("۰۴:۵۶", labels("ur", Digits.EASTERN).clock(LocalTime.of(4, 56)))
        assertEquals("04:56", labels("ur", Digits.WESTERN).clock(LocalTime.of(4, 56)))
    }

    @Test
    fun `turc - le choix des chiffres ne change rien`() {
        val l = labels("tr", Digits.EASTERN)
        assertEquals("04:56", l.clock(LocalTime.of(4, 56)))
        assertEquals("1 Ramazan 1448", l.hijri(HijriDate(1448, 9, 1)))
    }

    @Test
    fun `sens de lecture - de droite a gauche en arabe et en ourdou seulement`() {
        for ((lang, rtl) in listOf("ar" to true, "ur" to true, "tr" to false, "fr" to false, "en" to false)) {
            labels(lang)
            val direction = app.withAppLocale().resources.configuration.layoutDirection
            assertEquals(lang, if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR, direction)
        }
    }

    /** Page « Méthode » : les heures d'exemple suivent le réglage « Chiffres », même changé après l'ouverture. */
    @Test
    fun `methode - heures d'exemple avec les chiffres choisis`() {
        labels("ur", Digits.WESTERN)
        val vm = OnboardingViewModel(app)
        val paris = SeliSettings(place = Place(48.8566, 2.3522, java.time.ZoneId.of("Europe/Paris"), "Paris", "FR"))
        assertTrue(vm.fajrIsha(paris, Method.FR15)!!.first.any { it in '0'..'9' })
        labels("ur", Digits.EASTERN)
        val (fajr, isha) = vm.fajrIsha(paris, Method.FR15)!!
        assertFalse("$fajr $isha", (fajr + isha).any { it in '0'..'9' })
    }

    /** « 18:19 » seul sous « Iftar » : rangé du côté du titre, sans rien changer dans les autres langues. */
    @Test
    fun `rappel - heure seule du cote du titre`() {
        assertEquals("\u200F\u2066١٨:١٩\u2069", labels("ar", Digits.EASTERN).aloneInNotification("١٨:١٩"))
        assertEquals("\u200F\u206618:19\u2069", labels("ur").aloneInNotification("18:19"))
        for (lang in listOf("fr", "en", "tr")) assertEquals("18:19", labels(lang).aloneInNotification("18:19"))
    }

    /** Chaque texte s'écrit avec ses paramètres : aucun « %1$s » visible, aucune erreur de format. */
    @Test
    fun `tous les textes de la montre - parametres remplis`() {
        val model = Regex("%(?:(\\d+)\\$)?0?\\d*([ds])")
        for (lang in listOf("ar", "tr", "ur")) {
            labels(lang, Digits.EASTERN)
            val res = app.withAppLocale().resources
            for (field in R.string::class.java.fields.filter { !it.name.startsWith("m3c_") }) {
                val id = field.getInt(null)
                if (res.getResourcePackageName(id) != app.packageName) continue
                val raw = res.getString(id)
                val found = model.findAll(raw).toList()
                if (found.isEmpty()) continue
                val args = arrayOfNulls<Any>(found.size)
                found.forEachIndexed { i, m -> args[(m.groupValues[1].toIntOrNull() ?: (i + 1)) - 1] = if (m.groupValues[2] == "d") 7 else "X" }
                val shown = res.getString(id, *args)
                assertFalse("$lang ${field.name} : $shown", shown.contains('%'))
                assertTrue("$lang ${field.name}", shown.isNotBlank())
            }
        }
    }
}
