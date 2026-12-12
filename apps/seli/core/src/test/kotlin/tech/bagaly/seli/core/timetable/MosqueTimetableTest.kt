package tech.bagaly.seli.core.timetable

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Calendrier de la mosquée importé par l'appli compagnon (12/12) : suivi tel quel, jamais d'heure inventée. */
class MosqueTimetableTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")
    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val jan1 = LocalDate.of(2027, 1, 1)

    private fun t(s: String) = LocalTime.parse(s)
    private val full = mapOf(
        PrayerKind.FAJR to t("06:58"), PrayerKind.SUNRISE to t("08:44"), PrayerKind.DHUHR to t("13:03"),
        PrayerKind.ASR to t("15:04"), PrayerKind.MAGHRIB to t("17:22"), PrayerKind.ISHA to t("18:54"),
    )
    private fun table(days: Map<LocalDate, Map<PrayerKind, LocalTime>>) = MosqueTimetable("Mosquée de Niort", niort.latitude, niort.longitude, days)
    private fun calculated(date: LocalDate, place: Place = niort) = PrayerCalculator.compute(date, place, CalcSettings())!!
    private fun local(day: tech.bagaly.seli.core.calc.PrayerDay, kind: PrayerKind, place: Place = niort) = day[kind].instant.atZone(place.zoneId).toLocalTime()

    @Test
    fun `jour complet - heures du calendrier`() {
        val day = table(mapOf(jan1 to full)).applyTo(calculated(jan1), niort)
        PrayerKind.entries.forEach { assertEquals(full[it], local(day, it), "$it") }
    }

    @Test
    fun `Chourouq absent de l'affiche - calcule, les cinq prieres du calendrier`() {
        val day = table(mapOf(jan1 to full - PrayerKind.SUNRISE)).applyTo(calculated(jan1), niort)
        assertEquals(local(calculated(jan1), PrayerKind.SUNRISE), local(day, PrayerKind.SUNRISE))
        assertEquals(t("13:03"), local(day, PrayerKind.DHUHR))
    }

    @Test
    fun `jour incomplet, autre jour, autre ville, desordre - calcul`() {
        val calc = calculated(jan1)
        assertEquals(calc, table(mapOf(jan1 to full - PrayerKind.ASR)).applyTo(calc, niort))
        assertEquals(calc, table(mapOf(jan1.plusDays(1) to full)).applyTo(calc, niort))
        val calcParis = calculated(jan1, paris)
        assertEquals(calcParis, table(mapOf(jan1 to full)).applyTo(calcParis, paris))
        val swapped = full + (PrayerKind.ASR to t("12:00"))
        assertEquals(calc, table(mapOf(jan1 to swapped)).applyTo(calc, niort))
    }

    @Test
    fun `changement d'heure - l'heure locale affichee reste celle de l'affiche`() {
        val march28 = LocalDate.of(2027, 3, 28) // passage à l'heure d'été à Paris
        val times = mapOf(PrayerKind.FAJR to t("06:10"), PrayerKind.DHUHR to t("14:04"), PrayerKind.ASR to t("17:30"), PrayerKind.MAGHRIB to t("20:30"), PrayerKind.ISHA to t("22:00"))
        val day = table(mapOf(march28 to times)).applyTo(calculated(march28), niort)
        assertEquals(t("14:04"), local(day, PrayerKind.DHUHR))
    }

    @Test
    fun `aller-retour du texte enregistre, lignes illisibles ignorees`() {
        val original = table(mapOf(jan1 to full, jan1.plusDays(1) to full - PrayerKind.SUNRISE))
        assertEquals(original, MosqueTimetable.decode(original.encode()))
        val damaged = original.encode() + "\n2027-13-01;06:00;;;;;\nn'importe quoi"
        assertEquals(original, MosqueTimetable.decode(damaged))
        assertNull(MosqueTimetable.decode("autre;1;2"))
        assertNull(MosqueTimetable.decode(""))
        // Le point-virgule d'un nom ne casse pas l'en-tête.
        assertEquals("Mosquée, Niort", MosqueTimetable.decode(original.copy(name = "Mosquée; Niort").encode())!!.name)
    }

    @Test
    fun `un an tient en peu de place`() {
        val year = (0 until 365).associate { jan1.plusDays(it.toLong()) to full }
        assertTrue(table(year).encode().length < 20_000)
    }

    @Test
    fun `SeliDay suit le calendrier, puis la Joumou'a reglee`() {
        val friday = LocalDate.of(2027, 1, 8)
        val settings = SeliSettings(place = niort, timetable = table(mapOf(friday to full)),
            jumuah = tech.bagaly.seli.core.jumuah.JumuahTime(t("13:30"), niort))
        val day = SeliDay.times(friday, niort, settings)!!
        assertEquals(t("06:58"), local(day, PrayerKind.FAJR))
        assertEquals(t("13:30"), local(day, PrayerKind.DHUHR))
        assertEquals(t("13:03"), day.fridayDhuhr!!.instant.atZone(niort.zoneId).toLocalTime())
        // Jour suivant hors calendrier : calcul.
        val saturday = SeliDay.times(friday.plusDays(1), niort, settings)!!
        assertEquals(SeliDay.times(friday.plusDays(1), niort, settings.copy(timetable = null)), saturday)
    }

    @Test
    fun `Icha apres minuit - placee la nuit qui suit, et le jour reste couvert`() {
        val june21 = LocalDate.of(2027, 6, 21)
        val times = mapOf(PrayerKind.FAJR to t("03:40"), PrayerKind.DHUHR to t("14:05"), PrayerKind.ASR to t("18:10"), PrayerKind.MAGHRIB to t("22:14"), PrayerKind.ISHA to t("00:20"))
        val table = table(mapOf(june21 to times))
        val day = table.applyTo(calculated(june21), niort)
        assertEquals(june21.plusDays(1).atTime(0, 20).atZone(niort.zoneId).toInstant(), day[PrayerKind.ISHA].instant)
        assertTrue(table.covers(june21, niort))
        // Une Icha « avant le Maghrib » en pleine journée reste une erreur : jour ignoré, des deux côtés.
        val wrong = table(mapOf(june21 to times + (PrayerKind.ISHA to t("09:30"))))
        assertEquals(calculated(june21), wrong.applyTo(calculated(june21), niort))
        assertTrue(!wrong.covers(june21, niort))
    }

    @Test
    fun `calendrier trop long - borne a la lecture`() {
        val many = (0L until 1000L).associate { jan1.plusDays(it) to full }
        assertEquals(MosqueTimetable.MAX_DAYS, MosqueTimetable.decode(table(many).encode())!!.days.size)
    }

    @Test
    fun `jours ecrits mais aucun lisible - refuse, pour ne pas effacer le calendrier de la montre`() {
        val head = table(mapOf(jan1 to full)).encode().lines().first()
        assertNull(MosqueTimetable.decode("$head\n2027-01-01;06:58;08:44;13:03;15:04;17:22;18:54;extra"))
        assertEquals(0, MosqueTimetable.decode(head)!!.days.size, "en-tête seul : calendrier vide, lisible")
    }
}
