package tech.bagaly.seli.core.calc

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrayerCalculatorTest {

    private val paris = References.aladhanCity("paris")
    private val oslo = References.aladhanCity("oslo")
    private val makkah = References.aladhanCity("makkah")
    private val bamako = References.aladhanCity("bamako")
    private val solstice = LocalDate.of(2026, 6, 21)
    private val winter = LocalDate.of(2026, 12, 21)

    private fun local(day: PrayerDay, kind: PrayerKind): LocalTime =
        LocalTime.ofInstant(day[kind].instant, day.zoneId)

    // --- Hautes latitudes (cahier 4.4, 18.8) ---

    @Test
    fun `Paris au solstice - le Fajr a 18 degres n'existe pas, heure approchee`() {
        // Le soleil ne descend qu'à environ −17,7° à Paris le 21 juin.
        assertFalse(HighLatitude.angleReachable(48.8566, 2.3522, solstice.minusDays(1), 18.0))
        val day = PrayerCalculator.compute(solstice, paris, CalcSettings(method = Method.GMP18))!!
        assertTrue(day[PrayerKind.FAJR].approximate)
        assertTrue(day[PrayerKind.ISHA].approximate)
        // Repli « septième de la nuit » (Paris > 48°) : même valeur qu'Aladhan avec cette règle (04:40).
        assertTrue(References.minutesApart(local(day, PrayerKind.FAJR), LocalTime.of(4, 40)) <= 2)
        assertTrue(References.minutesApart(local(day, PrayerKind.ISHA), LocalTime.of(23, 5)) <= 2)
    }

    @Test
    fun `Paris au solstice - 12 et 15 degres existent et ne sont pas bornes en Automatique`() {
        for (method in listOf(Method.MF12, Method.FR15)) {
            val auto = PrayerCalculator.compute(solstice, paris, CalcSettings(method = method))!!
            val seventh = PrayerCalculator.compute(
                solstice, paris, CalcSettings(method = method, highLatitude = HighLatitudeMode.SEVENTH_OF_NIGHT),
            )!!
            assertFalse(auto[PrayerKind.FAJR].approximate, "$method : Fajr exact attendu")
            assertTrue(auto[PrayerKind.FAJR].instant < seventh[PrayerKind.FAJR].instant,
                "$method : l'angle donne un Fajr plus tôt que le septième de la nuit")
            // Avec la règle explicite « septième », l'heure est bornée, donc marquée approchée.
            assertTrue(seventh[PrayerKind.FAJR].approximate)
        }
    }

    @Test
    fun `Paris en hiver - aucune heure approchee`() {
        for (method in listOf(Method.MF12, Method.FR15, Method.GMP18, Method.MWL)) {
            val day = PrayerCalculator.compute(winter, paris, CalcSettings(method = method))!!
            assertFalse(day.times.values.any { it.approximate }, "$method")
        }
    }

    @Test
    fun `Oslo au solstice - Fajr inexistant, heures approchees`() {
        val day = PrayerCalculator.compute(solstice, oslo, CalcSettings(method = Method.MWL))!!
        assertTrue(day[PrayerKind.FAJR].approximate)
        assertTrue(day[PrayerKind.ISHA].approximate)
        assertTrue(References.minutesApart(local(day, PrayerKind.FAJR), LocalTime.of(3, 10)) <= 2)
    }

    @Test
    fun `Oslo au solstice - Icha apres minuit avec la regle du milieu de la nuit`() {
        val day = PrayerCalculator.compute(
            solstice, oslo, CalcSettings(method = Method.MWL, highLatitude = HighLatitudeMode.MIDDLE_OF_NIGHT),
        )!!
        val isha = day[PrayerKind.ISHA].instant.atZone(oslo.zoneId)
        assertEquals(solstice.plusDays(1), isha.toLocalDate(), "Icha le lendemain, après minuit")
        assertTrue(day[PrayerKind.ISHA].instant > day[PrayerKind.MAGHRIB].instant)
    }

    @Test
    fun `Bamako - jamais d'heure approchee, toute l'annee`() {
        var d = LocalDate.of(2026, 1, 1)
        while (d.year == 2026) {
            val day = PrayerCalculator.compute(d, bamako, CalcSettings(method = Method.EGYPT))!!
            assertFalse(day.times.values.any { it.approximate }, "$d")
            d = d.plusDays(1)
        }
    }

    @Test
    fun `regle recommandee - septieme au-dela de 48 degres, dans les deux hemispheres`() {
        val seventh = com.batoulapps.adhan2.HighLatitudeRule.SEVENTH_OF_THE_NIGHT
        val middle = com.batoulapps.adhan2.HighLatitudeRule.MIDDLE_OF_THE_NIGHT
        assertEquals(seventh, HighLatitude.recommendedFor(48.86))
        assertEquals(seventh, HighLatitude.recommendedFor(-54.8)) // Ushuaïa
        assertEquals(middle, HighLatitude.recommendedFor(12.64))
        assertEquals(middle, HighLatitude.recommendedFor(-33.9))
    }

    @Test
    fun `cercle polaire - pas de coucher du soleil, aucun horaire`() {
        val tromso = Place(69.6496, 18.9560, ZoneId.of("Europe/Oslo"))
        assertNull(PrayerCalculator.compute(solstice, tromso, CalcSettings()))
    }

    // --- Umm al-Qura en Ramadan (cahier 18.3) ---

    @Test
    fun `Umm al-Qura - Icha 90 min apres le Maghrib, 120 min les nuits de Ramadan`() {
        val date = LocalDate.of(2027, 2, 20) // 13 Ramadan 1448 (Umm al-Qura)
        val settings = CalcSettings(method = Method.UMM_AL_QURA)
        val normal = PrayerCalculator.compute(date, makkah, settings, ramadanNight = false)!!
        val ramadan = PrayerCalculator.compute(date, makkah, settings, ramadanNight = true)!!
        assertEquals(Duration.ofMinutes(90),
            Duration.between(normal[PrayerKind.MAGHRIB].instant, normal[PrayerKind.ISHA].instant))
        assertEquals(Duration.ofMinutes(120),
            Duration.between(ramadan[PrayerKind.MAGHRIB].instant, ramadan[PrayerKind.ISHA].instant))
        assertFalse(ramadan[PrayerKind.ISHA].approximate)
    }

    @Test
    fun `autres methodes - le Ramadan ne change pas l'Icha`() {
        val date = LocalDate.of(2027, 2, 20)
        val a = PrayerCalculator.compute(date, paris, CalcSettings(method = Method.MWL), ramadanNight = false)!!
        val b = PrayerCalculator.compute(date, paris, CalcSettings(method = Method.MWL), ramadanNight = true)!!
        assertEquals(a, b)
    }

    // --- Réglages ---

    @Test
    fun `ajustements en minutes, bornes a plus ou moins 30`() {
        val base = PrayerCalculator.compute(winter, paris, CalcSettings())!!
        val adjusted = PrayerCalculator.compute(
            winter, paris,
            CalcSettings(adjustments = mapOf(PrayerKind.DHUHR to 5, PrayerKind.ISHA to 45, PrayerKind.FAJR to -40)),
        )!!
        fun shift(k: PrayerKind) = Duration.between(base[k].instant, adjusted[k].instant).toMinutes()
        assertEquals(5, shift(PrayerKind.DHUHR))
        assertEquals(30, shift(PrayerKind.ISHA))
        assertEquals(-30, shift(PrayerKind.FAJR))
        assertEquals(0, shift(PrayerKind.ASR))
    }

    @Test
    fun `Asr hanafite plus tard que l'Asr standard`() {
        val std = PrayerCalculator.compute(winter, bamako, CalcSettings())!!
        val hanafi = PrayerCalculator.compute(winter, bamako, CalcSettings(asr = AsrSchool.HANAFI))!!
        assertTrue(hanafi[PrayerKind.ASR].instant > std[PrayerKind.ASR].instant.plusSeconds(30 * 60))
        assertEquals(std[PrayerKind.DHUHR], hanafi[PrayerKind.DHUHR])
    }

    @Test
    fun `methode personnalisee - angles saisis, bornes de 10 a 22 degres`() {
        val custom = PrayerCalculator.compute(
            winter, paris, CalcSettings(method = Method.CUSTOM, customFajrAngle = 15.0, customIshaAngle = 15.0),
        )!!
        val fr15 = PrayerCalculator.compute(winter, paris, CalcSettings(method = Method.FR15))!!
        assertEquals(fr15, custom)
        val clamped = PrayerCalculator.compute(
            winter, paris, CalcSettings(method = Method.CUSTOM, customFajrAngle = 40.0, customIshaAngle = 22.0),
        )!!
        val max = PrayerCalculator.compute(
            winter, paris, CalcSettings(method = Method.CUSTOM, customFajrAngle = 22.0, customIshaAngle = 22.0),
        )!!
        assertEquals(max, clamped)
    }

    @Test
    fun `chaque methode donne des horaires dans l'ordre`() {
        for (method in Method.entries) for (asr in AsrSchool.entries) {
            val day = PrayerCalculator.compute(winter, paris, CalcSettings(method = method, asr = asr))
            assertNotNull(day, "$method")
            val instants = PrayerKind.entries.map { day[it].instant }
            assertEquals(instants.sorted(), instants, "$method/$asr")
        }
    }

    // --- Changement d'heure en France (dernier dimanche de mars et d'octobre) ---

    @Test
    fun `changement d'heure - le Dhohr saute d'environ une heure`() {
        fun dhuhr(d: LocalDate) = local(PrayerCalculator.compute(d, paris, CalcSettings())!!, PrayerKind.DHUHR)
        val beforeSpring = dhuhr(LocalDate.of(2026, 3, 28))
        val afterSpring = dhuhr(LocalDate.of(2026, 3, 29))
        assertTrue(Duration.between(beforeSpring, afterSpring).toMinutes() in 59L..60L)
        val beforeAutumn = dhuhr(LocalDate.of(2026, 10, 24))
        val afterAutumn = dhuhr(LocalDate.of(2026, 10, 25))
        assertTrue(Duration.between(afterAutumn, beforeAutumn).toMinutes() in 60L..61L)
    }

    @Test
    fun `identifiants de methode stables`() {
        assertEquals(
            listOf(
                "mf12", "fr15", "gmp18", "mwl", "ummalqura", "egypt", "karachi", "isna", "moonsighting",
                "maroc", "algerie", "tunisie", "dubai", "qatar", "kuwait", "singapore", "turkey", "custom",
            ),
            Method.entries.map { it.id },
        )
        assertEquals(listOf(Method.MAROC, Method.ALGERIE, Method.TUNISIE), Method.entries.filter { !it.verified })
    }
}
