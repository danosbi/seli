package tech.bagaly.seli.core.day

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Ce que reçoivent Galet et Aiguilles : prière numérotée, iqama, iftar et imsak (décision du 24/12/2026). */
class FaceDayTest {

    private val bamako = References.aladhanCity("bamako")
    private val noIqama = SeliSettings(place = bamako)
    private val withIqama = noIqama.copy(iqama = PrayerKind.entries.filter { it.isPrayer }.associateWith { 12 })

    /** Un mercredi ordinaire, un vendredi, et un samedi de Ramadan. */
    private val wednesday = LocalDate.of(2026, 12, 2)
    private val friday = LocalDate.of(2026, 12, 4)
    private val fastDay = LocalDate.of(2027, 2, 20)

    private fun at(iso: String): Instant = LocalDateTime.parse(iso).atZone(bamako.zoneId).toInstant()

    private fun snapshot(now: Instant, settings: SeliSettings) = SeliDay.snapshot(now, settings)!!

    private fun times(date: LocalDate): PrayerDay = SeliDay.times(date, bamako, noIqama)!!

    private fun line(now: Instant, settings: SeliSettings): FaceLine? = FaceLine.of(snapshot(now, settings), settings, now)

    private fun prayer(now: Instant, settings: SeliSettings = noIqama) = FacePrayer.of(snapshot(now, settings))

    @Test
    fun `chaque priere a son numero, la Joumou'a celui du Dhohr`() {
        for (date in listOf(wednesday, friday)) {
            val numbers = PrayerKind.entries.map { kind -> prayer(times(date)[kind].instant.minusSeconds(60)).number }
            assertEquals(listOf(1, 2, 3, 4, 5, 6), numbers)
        }
    }

    @Test
    fun `Ramadan - Dhohr et Asr restent affiches, Maghrib devient l'iftar avec le meme numero`() {
        val day = times(fastDay)
        val before = { kind: PrayerKind -> prayer(day[kind].instant.minusSeconds(60)) }
        assertEquals(PrayerKind.DHUHR, assertIs<Moment.Prayer>(before(PrayerKind.DHUHR).moment).event.kind)
        assertEquals(PrayerKind.ASR, assertIs<Moment.Prayer>(before(PrayerKind.ASR).moment).event.kind)
        val iftar = before(PrayerKind.MAGHRIB)
        assertEquals(Moment.Iftar(day[PrayerKind.MAGHRIB].instant), iftar.moment)
        assertEquals(5, iftar.number)
        assertEquals(day[PrayerKind.ASR].instant, iftar.since)
        // Après l'iftar, la prière qui vient est l'Icha ; l'imsak est sur la ligne du bas.
        assertEquals(PrayerKind.ISHA, assertIs<Moment.Prayer>(before(PrayerKind.ISHA).moment).event.kind)
    }

    @Test
    fun `hors Ramadan ou mode Ramadan coupe, Maghrib reste Maghrib`() {
        assertIs<Moment.Prayer>(prayer(times(wednesday)[PrayerKind.MAGHRIB].instant.minusSeconds(60)).moment)
        val off = noIqama.copy(ramadanMode = RamadanMode.OFF)
        val maghrib = times(fastDay)[PrayerKind.MAGHRIB].instant
        assertIs<Moment.Prayer>(prayer(maghrib.minusSeconds(60), off).moment)
        assertNull(line(maghrib.minusSeconds(60), off))
    }

    @Test
    fun `de l'adhan a l'iqama - celle de la priere en cours, puis celle de la prochaine`() {
        val day = times(wednesday)
        val asr = day[PrayerKind.ASR].instant
        val iqama = asr.plusSeconds(12 * 60)
        assertEquals(iqama, assertIs<FaceLine.IqamaAt>(line(asr.minusSeconds(60), withIqama)).iqama.instant)
        assertEquals(iqama, assertIs<FaceLine.IqamaSoon>(line(asr, withIqama)).iqama.instant)
        assertEquals(iqama, assertIs<FaceLine.IqamaSoon>(line(iqama.minusSeconds(1), withIqama)).iqama.instant)
        val next = assertIs<FaceLine.IqamaAt>(line(iqama, withIqama)).iqama.instant
        assertEquals(day[PrayerKind.MAGHRIB].instant.plusSeconds(12 * 60), next)
        assertEquals(listOf(iqama), FaceLine.changes(snapshot(asr, withIqama), withIqama))
    }

    @Test
    fun `sans iqama reglee, avant le Chourouq et avant la Joumou'a - aucune ligne`() {
        assertNull(line(at("2026-12-02T14:00"), noIqama))
        assertNull(line(times(wednesday)[PrayerKind.SUNRISE].instant.minusSeconds(60), withIqama))
        assertNull(line(times(friday)[PrayerKind.DHUHR].instant.minusSeconds(60), withIqama))
        assertNull(line(times(friday)[PrayerKind.DHUHR].instant.plusSeconds(60), noIqama))
    }

    @Test
    fun `Ramadan - iftar le jour, iqama quand la pastille montre l'iftar, imsak apres l'iftar`() {
        val day = times(fastDay)
        val maghrib = day[PrayerKind.MAGHRIB].instant
        assertEquals(FaceLine.Fasting(Moment.Iftar(maghrib)), line(day[PrayerKind.DHUHR].instant.minusSeconds(60), noIqama))
        assertIs<FaceLine.IqamaAt>(line(maghrib.minusSeconds(60), withIqama))
        assertNull(line(maghrib.minusSeconds(60), noIqama))
        // L'iqama en cours passe avant le jeûne, puis l'imsak du lendemain.
        assertIs<FaceLine.IqamaSoon>(line(maghrib.plusSeconds(60), withIqama))
        val imsak = assertIs<Moment.Imsak>(assertIs<FaceLine.Fasting>(line(maghrib.plusSeconds(13 * 60), withIqama)).moment)
        assertEquals(times(fastDay.plusDays(1))[PrayerKind.FAJR].instant.minusSeconds(600), imsak.instant)
    }

    @Test
    fun `Ramadan - de l'imsak au Fajr, jamais l'heure passee de l'imsak`() {
        val fajr = times(fastDay)[PrayerKind.FAJR].instant
        assertIs<FaceLine.Fasting>(line(fajr.minusSeconds(601), noIqama))
        assertNull(line(fajr.minusSeconds(300), noIqama))
        assertEquals(fajr.plusSeconds(12 * 60), assertIs<FaceLine.IqamaAt>(line(fajr.minusSeconds(300), withIqama)).iqama.instant)
        assertEquals(1, prayer(fajr.minusSeconds(300)).number)
    }
}
