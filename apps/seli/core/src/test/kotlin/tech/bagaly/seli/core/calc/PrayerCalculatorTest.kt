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

    /**
     * Fin de l'été, premières nuits où l'angle de l'Icha redevient atteignable (revue du 01/12, BC1). Références :
     * calcul précis indépendant (NOAA/Meeus, hauteur du soleil à l'instant, dichotomie à la seconde) de l'expert
     * en astronomie de la revue ; Adhan seul s'en écartait de 6 à 24 min, parfois trop tôt.
     */
    @Test
    fun `angle de l'Icha tout juste atteint - heure precise a la minute pres`() {
        val cases = listOf(
            Triple(paris, Method.GMP18, listOf("2027-06-30" to "01:49:09", "2027-07-01" to "01:39:41", "2027-07-02" to "01:33:54", "2027-07-03" to "01:29:06")),
            Triple(oslo, Method.MWL, listOf("2027-08-18" to "00:56:47", "2027-08-19" to "00:38:56", "2027-08-20" to "00:26:26", "2027-08-21" to "00:16:09", "2027-08-22" to "00:07:09")),
        )
        for ((place, method, days) in cases) {
            for ((date, expected) in days) {
                val day = PrayerCalculator.compute(LocalDate.parse(date), place, CalcSettings(method = method))!!
                val isha = day[PrayerKind.ISHA]
                val reference = LocalDate.parse(date).plusDays(1).atTime(LocalTime.parse(expected)).atZone(place.zoneId).toInstant()
                val gap = Duration.between(reference, isha.instant).abs()
                assertTrue(gap <= Duration.ofSeconds(60), "${place.name} $date : ${local(day, PrayerKind.ISHA)} au lieu de $expected")
                assertFalse(isha.approximate, "${place.name} $date : l'angle existe, heure exacte")
            }
        }
    }

    @Test
    fun `Icha precise - les ajustements s'appliquent toujours`() {
        val date = LocalDate.of(2027, 7, 1)
        val plain = PrayerCalculator.compute(date, paris, CalcSettings(method = Method.GMP18))!![PrayerKind.ISHA].instant
        val adjusted = PrayerCalculator.compute(
            date, paris, CalcSettings(method = Method.GMP18, adjustments = mapOf(PrayerKind.ISHA to 5)),
        )!![PrayerKind.ISHA].instant
        assertEquals(Duration.ofMinutes(5), Duration.between(plain, adjusted))
    }

    /** Revue du 01/12, BC2 : Asr après le Maghrib (janvier) ou avant le Chourouq (novembre) à Tromsø. */
    @Test
    fun `pres de la nuit polaire - jamais d'Asr hors de la journee`() {
        val tromso = Place(69.6492, 18.9553, ZoneId.of("Europe/Oslo"), "Tromsø", "NO")
        var day = LocalDate.of(2027, 1, 1)
        var withTimes = 0
        while (day.isBefore(LocalDate.of(2028, 1, 1))) {
            val d = PrayerCalculator.compute(day, tromso, CalcSettings(method = Method.MWL))
            if (d != null) {
                withTimes++
                val order = listOf(PrayerKind.SUNRISE, PrayerKind.DHUHR, PrayerKind.ASR, PrayerKind.MAGHRIB).map { d[it].instant }
                assertEquals(order.sorted(), order, "Tromsø $day : Chourouq < Dhohr < Asr < Maghrib")
            }
            day = day.plusDays(1)
        }
        assertTrue(withTimes > 200, "la plupart des jours ont des horaires ($withTimes)")
    }

    /**
     * Décision du 01/12 (BC29) : quand la formule de l'ombre donne un Asr hors de la journée, la journée garde ses
     * horaires et l'Asr est estimé « ≈ » (même place dans l'après-midi qu'à la latitude la plus proche où la
     * formule vaut) ; le texte des hautes latitudes s'affiche parce qu'une heure est « ≈ ».
     */
    @Test
    fun `pres de la nuit polaire - Asr estime plutot qu'aucun horaire (BC29)`() {
        val tromso = Place(69.6492, 18.9553, ZoneId.of("Europe/Oslo"), "Tromsø", "NO")
        val day = PrayerCalculator.compute(LocalDate.of(2027, 1, 19), tromso, CalcSettings(method = Method.MWL))
        assertNotNull(day, "le 19 janvier 2027 à Tromsø a des horaires")
        val asr = day[PrayerKind.ASR]
        assertTrue(asr.approximate, "Asr marqué ≈")
        val dhuhr = day[PrayerKind.DHUHR].instant
        val maghrib = day[PrayerKind.MAGHRIB].instant
        assertTrue(asr.instant.isAfter(dhuhr) && asr.instant.isBefore(maghrib), "Dhohr < Asr ≈ < Maghrib")
        val share = Duration.between(dhuhr, asr.instant).seconds.toDouble() / Duration.between(dhuhr, maghrib).seconds
        assertTrue(share in 0.3..0.8, "place de l'Asr dans l'après-midi : $share")
        // Revue du 02/12 : fin novembre, la formule donne un Asr à la même minute que le Dhohr (11:30 / 11:30).
        for (d in listOf(LocalDate.of(2027, 11, 20), LocalDate.of(2027, 11, 21))) {
            val nov = PrayerCalculator.compute(d, tromso, CalcSettings(method = Method.MF12))
            if (nov != null) {
                assertTrue(nov[PrayerKind.ASR].instant.isAfter(nov[PrayerKind.DHUHR].instant), "$d : Asr après le Dhohr")
                assertTrue(nov[PrayerKind.ASR].approximate, "$d : Asr estimé ≈")
            }
        }
        // Un jour où la formule vaut, l'Asr n'est pas estimé.
        assertFalse(PrayerCalculator.compute(LocalDate.of(2027, 3, 1), tromso, CalcSettings(method = Method.MWL))!![PrayerKind.ASR].approximate)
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
        assertEquals(listOf(Method.ALGERIE, Method.TUNISIE), Method.entries.filter { !it.verified })
    }

    /**
     * Revue du 02/12 : Fajr le jour où l'angle de l'aube redevient atteignable. Références : calcul solaire NOAA
     * indépendant (hauteur du soleil par dichotomie, script de la revue), Adhan donnait 02:44, 02:37 et 02:41.
     */
    @Test
    fun `Fajr a la bascule de l'angle - recalcule precisement, sans derive`() {
        data class Case(val place: Place, val date: LocalDate, val method: Method, val expected: String)
        val cases = listOf(
            Case(Place(49.2827, -123.1207, ZoneId.of("America/Vancouver"), "Vancouver"), LocalDate.of(2030, 7, 17), Method.EGYPT, "01:31:49"),
            Case(Place(55.03, 82.92, ZoneId.of("Asia/Novosibirsk"), "Novosibirsk"), LocalDate.of(2027, 5, 8), Method.MWL, "01:38:54"),
            Case(Place(64.8378, -147.7164, ZoneId.of("America/Anchorage"), "Fairbanks"), LocalDate.of(2029, 9, 4), Method.MWL, "02:16:28"),
        )
        for (c in cases) {
            val fajr = PrayerCalculator.compute(c.date, c.place, CalcSettings(method = c.method))!![PrayerKind.FAJR]
            val shown = fajr.instant.atZone(c.place.zoneId).toLocalTime()
            val exact = LocalTime.parse(c.expected)
            // Minute inférieure (Q11) : 01:31:49 → 01:31.
            assertEquals(exact.withSecond(0), shown, "${c.place.name} ${c.date} ${c.method}")
            assertFalse(fajr.approximate, "${c.place.name} : heure exacte, pas estimée")
        }
    }

    /** Décision du 02/12 (Q8) : des ajustements permis qui inverseraient Maghrib et Icha ne vident pas la journée. */
    @Test
    fun `ajustements extremes - ordre garde, journee jamais vide`() {
        val oslo = Place(59.9139, 10.7522, ZoneId.of("Europe/Oslo"), "Oslo")
        val s = CalcSettings(method = Method.MWL, adjustments = mapOf(PrayerKind.MAGHRIB to 25, PrayerKind.ISHA to -25))
        val day = PrayerCalculator.compute(LocalDate.of(2027, 6, 21), oslo, s)
        assertNotNull(day, "journée gardée")
        val t = PrayerKind.entries.map { day[it].instant }
        assertEquals(t.sorted(), t)
        assertEquals(t.size, t.toSet().size)
    }

    /** Décision du 02/12 (Q7) : Umm al-Qura, Icha à 90 min (120 en Ramadan) du Maghrib affiché, ajusté. */
    @Test
    fun `Umm al-Qura - Icha depuis le Maghrib affiche`() {
        val makkah = Place(21.3891, 39.8579, ZoneId.of("Asia/Riyadh"), "Makkah")
        val s = CalcSettings(method = Method.UMM_AL_QURA, adjustments = mapOf(PrayerKind.MAGHRIB to 5))
        val normal = PrayerCalculator.compute(LocalDate.of(2027, 1, 10), makkah, s)!!
        assertEquals(Duration.ofMinutes(90), Duration.between(normal[PrayerKind.MAGHRIB].instant, normal[PrayerKind.ISHA].instant))
        val ramadan = PrayerCalculator.compute(LocalDate.of(2027, 2, 20), makkah, s, ramadanNight = true)!!
        assertEquals(Duration.ofMinutes(120), Duration.between(ramadan[PrayerKind.MAGHRIB].instant, ramadan[PrayerKind.ISHA].instant))
        // Un ajustement de l'Icha s'ajoute à l'intervalle.
        val plus = PrayerCalculator.compute(LocalDate.of(2027, 1, 10), makkah, s.copy(adjustments = mapOf(PrayerKind.ISHA to 3)))!!
        assertEquals(Duration.ofMinutes(93), Duration.between(plus[PrayerKind.MAGHRIB].instant, plus[PrayerKind.ISHA].instant))
    }
}
