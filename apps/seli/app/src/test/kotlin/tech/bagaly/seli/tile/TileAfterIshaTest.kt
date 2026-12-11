package tech.bagaly.seli.tile

import android.content.Context
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.materialScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
import tech.bagaly.seli.ui.Labels
import java.time.LocalDate
import java.time.ZoneId

/**
 * Décision du 01/12 (Q3) : après l'Icha, la tuile montre les horaires du lendemain, avec le titre « Demain » à la
 * place de la ville.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class TileAfterIshaTest {

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(onboardingDone = true, methodConfirmed = true, place = paris)
    private val device = DeviceParametersBuilders.DeviceParameters.Builder()
        .setScreenWidthDp(227).setScreenHeightDp(227).setScreenDensity(2f)
        .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
        .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
        .build()

    private fun tileText(at: java.time.Instant, fontScale: Float = 1f, travelPending: Boolean = false, screenDp: Int = 227, settings: SeliSettings = this.settings): String {
        val context: Context = RuntimeEnvironment.getApplication()
        val tile = Robolectric.buildService(SeliTileService::class.java).create().get()
        val snapshot = SeliDay.snapshot(at, settings)!!
        val params = DeviceParametersBuilders.DeviceParameters.Builder()
            .setScreenWidthDp(screenDp).setScreenHeightDp(screenDp).setScreenDensity(2f).setFontScale(fontScale)
            .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
            .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
            .build()
        val root = materialScope(context, if (fontScale == 1f && screenDp == 227) device else params, false, ColorScheme()) { with(tile) { day(snapshot, Labels(context), travelPending) } }
        val bytes = androidx.wear.protolayout.LayoutElementBuilders.Layout.Builder().setRoot(root).build().toByteArray()
        return String(bytes, Charsets.UTF_8)
    }

    private fun hhmm(t: java.time.Instant) = t.atZone(paris.zoneId).toLocalTime().toString()

    @Test
    fun `apres l'Icha - titre Demain et horaires du lendemain`() {
        val today = SeliDay.snapshot(LocalDate.of(2026, 12, 1).atTime(12, 0).atZone(paris.zoneId).toInstant(), settings)!!
        val isha = today.today[PrayerKind.ISHA].instant
        val fajrToday = hhmm(today.today[PrayerKind.FAJR].instant)
        val fajrTomorrow = hhmm(today.tomorrow[PrayerKind.FAJR].instant)
        val dhuhrToday = hhmm(today.today[PrayerKind.DHUHR].instant)
        val dhuhrTomorrow = hhmm(today.tomorrow[PrayerKind.DHUHR].instant)

        val evening = tileText(isha.minusSeconds(60))
        assertTrue("avant l'Icha : la ville", evening.contains("Paris"))
        assertFalse("avant l'Icha : pas de « Demain »", evening.contains("Demain"))

        val night = tileText(isha.plusSeconds(60))
        assertTrue("après l'Icha : titre « Demain »", night.contains("Demain"))
        assertFalse("après l'Icha : plus la ville en titre", night.contains("Paris"))
        if (fajrToday != fajrTomorrow) assertFalse(night.contains(fajrToday))
        assertTrue("Fajr de demain : $fajrTomorrow", night.contains(fajrTomorrow))
        if (dhuhrToday != dhuhrTomorrow) assertTrue(night.contains(dhuhrTomorrow))
    }

    @Test
    fun `a l'heure exacte - Dhohr maintenant et non Dhohr dans 0 min (BC96)`() {
        val dhuhr = SeliDay.snapshot(LocalDate.of(2026, 12, 1).atTime(8, 0).atZone(paris.zoneId).toInstant(), settings)!!.today[PrayerKind.DHUHR].instant
        // Date passée pour l'horloge du test : le texte de repli est celui de l'heure atteinte.
        val text = tileText(dhuhr.minusSeconds(60))
        assertTrue(text.contains("Dhohr maintenant"))
        assertFalse(text.contains("Dhohr dans 0 min"))
    }

    /** BC103 : la grille est bâtie en colonnes, pour que TalkBack lise les prières dans l'ordre de la journée. */
    @Test
    fun `TalkBack - les prieres dans l'ordre de la journee`() {
        val text = tileText(LocalDate.of(2026, 12, 1).atTime(8, 0).atZone(paris.zoneId).toInstant())
        val order = listOf("Fajr", "Chourouq", "Dhohr", "Asr", "Maghrib", "Icha").map { text.indexOf("$it, ") }
        assertTrue("$order", order.all { it >= 0 })
        assertEquals(order.sorted(), order)
    }

    /**
     * Texte agrandi (1,3, essai du 01/12 : la 3e rangée était coupée) : quatre lignes à partir du prochain moment,
     * sans l'en-tête ; en taille normale, les six horaires.
     */
    @Test
    fun `texte agrandi - quatre lignes a partir du prochain moment`() {
        val noon = LocalDate.of(2026, 12, 1).atTime(13, 0).atZone(paris.zoneId).toInstant()
        val day = SeliDay.snapshot(noon, settings)!!
        val times = PrayerKind.entries.map { hhmm(day.today[it].instant) }
        val normal = tileText(noon)
        times.forEach { assertTrue("taille normale : $it", normal.contains(it)) }
        val large = tileText(noon, fontScale = 1.3f)
        // À 13:00 à Paris, le prochain moment est l'Asr : Dhohr (passé), Asr, Maghrib, Icha.
        assertFalse("pas le Fajr", large.contains(times[0]))
        assertFalse("pas le Chourouq", large.contains(times[1]))
        times.drop(2).forEach { assertTrue("texte agrandi : $it", large.contains(it)) }

        val tile = Robolectric.buildService(SeliTileService::class.java).create().get()
        val list = (1..6).toList()
        assertEquals(listOf(1, 2, 3, 4), tile.largeLines(list, ramadan = false) { it >= 1 })
        assertEquals(listOf(2, 3, 4, 5), tile.largeLines(list, ramadan = false) { it >= 2 })
        assertEquals(listOf(3, 4, 5, 6), tile.largeLines(list, ramadan = false) { it >= 6 })
        assertEquals(listOf(3, 4, 5, 6), tile.largeLines(list, ramadan = false) { false })
        // Ramadan : Imsak et Iftar toujours, puis les deux prochaines prières.
        assertEquals(listOf(1, 2, 3, 4), tile.largeLines(list, ramadan = true) { it >= 3 })
        assertEquals(listOf(1, 2, 5, 6), tile.largeLines(list, ramadan = true) { it >= 6 })
        // En voyage sur petit écran : trois lignes.
        assertEquals(listOf(2, 3, 4), tile.largeLines(list, ramadan = false, lines = 3) { it >= 2 })
        assertEquals(listOf(1, 2, 6), tile.largeLines(list, ramadan = true, lines = 3) { it >= 6 })
    }

    /** Recette finale du 11/12 : à midi en Ramadan, l'Imsak du matin restait clair à côté d'un Fajr atténué. */
    @Test
    fun `Ramadan - Imsak et Iftar passes attenues comme les prieres`() {
        val dim = tech.bagaly.seli.ui.theme.SeliColors.Dim
        assertEquals(dim, ramadanColor(isNext = false, past = true))
        assertEquals(tech.bagaly.seli.ui.theme.SeliColors.Sand, ramadanColor(isNext = false, past = false))
        assertEquals(tech.bagaly.seli.ui.theme.SeliColors.GoldLight, ramadanColor(isNext = true, past = false))
        // À midi le 20 février 2027 : l'Imsak (passé) et le Fajr (passé) ont la même couleur dans la tuile.
        val noon = LocalDate.of(2027, 2, 20).atTime(12, 0).atZone(paris.zoneId).toInstant()
        val day = SeliDay.snapshot(noon, settings)!!
        assertTrue(day.ramadan!!.imsak < noon && day.ramadan!!.iftar > noon)
    }

    /** Revue du 02/12 : en Ramadan, un seul repère « › » sur la tuile (avant : « › Iftar » et « › Dhohr »). */
    @Test
    fun `Ramadan - un seul repere prochain`() {
        val noon = LocalDate.of(2027, 2, 20).atTime(12, 0).atZone(paris.zoneId).toInstant()
        val text = tileText(noon)
        assertEquals("un seul « › »", 1, text.count { it == '›' })
    }

    /**
     * Décision du 02/12 (Q10) : position pas encore relue après un voyage → « Horaires de Paris (UTC+1) » ; décision du
     * 03/12 : sur la dernière ligne, après les horaires, le titre restant la ville ou « Demain ».
     */
    @Test
    fun `voyage - Horaires de la ville sur la derniere ligne`() {
        val noon = LocalDate.of(2026, 12, 1).atTime(12, 0).atZone(paris.zoneId).toInstant()
        val day = SeliDay.snapshot(noon, settings)!!
        val travel = tileText(noon, travelPending = true)
        assertTrue(travel.contains("Horaires de Paris (UTC+1)"))
        assertTrue("après le dernier horaire", travel.indexOf("Horaires de") > travel.lastIndexOf(hhmm(day.today[PrayerKind.ISHA].instant)))
        assertFalse(tileText(noon).contains("Horaires de"))
        // Essai du 03/12 sur 5554 : sous la grille, la note sortait de l'écran ; elle prend la place de la date hégirienne.
        val hijri = Labels(RuntimeEnvironment.getApplication()).hijriCompact(day.hijri!!)
        assertTrue("sans voyage : $hijri", tileText(noon).contains(hijri))
        assertFalse("en voyage : plus la date hégirienne", travel.contains(hijri))
        // En voyage, la liste passe en lignes à partir du prochain moment (Dhohr à midi) : plus le Fajr ni le Chourouq.
        val times = PrayerKind.entries.map { hhmm(day.today[it].instant) }
        assertFalse(travel.contains(times[0]))
        times.drop(2).forEach { assertTrue("voyage, 227 dp : $it", travel.contains(it)) }
        // Petit écran (192 dp) et texte agrandi : la ligne reste là, la liste passe à trois lignes (essai du 03/12 :
        // la 2e ligne de la note était coupée).
        val small = tileText(noon, travelPending = true, screenDp = 192)
        assertTrue(small.contains("Horaires de Paris (UTC+1)"))
        times.slice(2..4).forEach { assertTrue("voyage, 192 dp : $it", small.contains(it)) }
        assertFalse("voyage, 192 dp : trois lignes", small.contains(times[5]))
        assertTrue(tileText(noon, travelPending = true, fontScale = 1.3f).contains("Horaires de Paris (UTC+1)"))
    }

    /** Décision du 03/12 : en voyage la veille d'un jour spécial, « Demain » reste en titre, la note passe en bas. */
    @Test
    fun `voyage la veille d'un jour special - Demain reste prioritaire`() {
        // Première veille d'un jour spécial de l'hiver (Icha bien avant minuit) : veille du Ramadan, 7 février 2027.
        // Après l'Icha : titre « Demain », horaires du lendemain.
        val eve = (0L..90L).map { LocalDate.of(2026, 12, 1).plusDays(it) }.first { d ->
            val s = SeliDay.snapshot(d.atTime(12, 0).atZone(paris.zoneId).toInstant(), settings)!!
            s.badge is tech.bagaly.seli.core.special.Badge.Tomorrow
        }
        val isha = SeliDay.snapshot(eve.atTime(12, 0).atZone(paris.zoneId).toInstant(), settings)!!.today[PrayerKind.ISHA].instant
        for (screen in listOf(227, 192)) {
            val night = tileText(isha.plusSeconds(60), travelPending = true, screenDp = screen)
            assertTrue("$screen dp : titre « Demain »", night.contains("Demain"))
            assertTrue("$screen dp : note de voyage", night.contains("Horaires de Paris (UTC+1)"))
            assertTrue("$screen dp : « Demain » avant la note", night.indexOf("Demain") < night.indexOf("Horaires de"))
        }

        // Ramadan, veille de Badr (16 Ramadan 1448, jours spéciaux « tous ») : l'en-tête « J16 · demain : Badr »
        // reste, la note en bas.
        val all = settings.copy(specialDays = tech.bagaly.seli.core.special.SpecialDaysSetting.ALL)
        val day16 = (0L..60L).map { LocalDate.of(2027, 2, 1).plusDays(it) }.first { d ->
            SeliDay.snapshot(d.atTime(12, 0).atZone(paris.zoneId).toInstant(), all)!!.badge == tech.bagaly.seli.core.special.Badge.Ramadan(16, null)
        }
        // Le soir du 16, du Maghrib à minuit : « demain : Badr ».
        val evening = SeliDay.snapshot(day16.atTime(12, 0).atZone(paris.zoneId).toInstant(), all)!!.today[PrayerKind.MAGHRIB].instant.plusSeconds(600)
        assertEquals(tech.bagaly.seli.core.special.Badge.Ramadan(16, tech.bagaly.seli.core.special.RamadanNote.BadrTomorrow), SeliDay.snapshot(evening, all)!!.badge)
        val ramadan = tileText(evening, travelPending = true, settings = all)
        assertTrue("en-tête : $ramadan", ramadan.contains("J16 · demain\u00A0: Badr"))
        assertTrue(ramadan.indexOf("J16") < ramadan.indexOf("Horaires de Paris (UTC+1)"))
        // En Ramadan, la liste passe en quatre lignes pour garder l'en-tête et la note : Imsak, Iftar et deux prières.
        val listed = SeliDay.snapshot(evening, all)!!.listed
        val shown = listOf(PrayerKind.FAJR, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.ISHA).count { ramadan.contains(hhmm(listed[it].instant)) }
        assertTrue("deux prières sur quatre : $shown", shown <= 3)
    }

    /** Essai du 03/12 sur un petit écran rond (192 dp) : la 3e rangée était coupée ; quatre lignes comme en texte agrandi. */
    @Test
    fun `petit ecran - quatre lignes`() {
        val noon = LocalDate.of(2026, 12, 1).atTime(13, 0).atZone(paris.zoneId).toInstant()
        val day = SeliDay.snapshot(noon, settings)!!
        val times = PrayerKind.entries.map { hhmm(day.today[it].instant) }
        val small = tileText(noon, screenDp = 192)
        assertFalse("pas le Fajr", small.contains(times[0]))
        times.drop(2).forEach { assertTrue("petit écran : $it", small.contains(it)) }
    }
}
