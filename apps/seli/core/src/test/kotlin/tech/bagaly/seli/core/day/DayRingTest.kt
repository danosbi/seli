package tech.bagaly.seli.core.day

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerDay
import tech.bagaly.seli.core.calc.References
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Anneau de 24 h : les six heures passent sans perte dans les trois nombres d'une complication. */
class DayRingTest {
    private val reykjavik = Place(64.1466, -21.9426, ZoneId.of("Atlantic/Reykjavik"), "Reykjavik", "IS")

    private fun read(p: DayRing.Packed) = listOf(p.min, p.value, p.max).flatMap { DayRing.unpack(it).toList() }
    private fun expected(day: PrayerDay, zone: ZoneId) =
        PrayerKind.entries.map { k -> day[k].instant.atZone(zone).toLocalTime().let { it.hour * 60 + it.minute } }

    @Test
    fun `aller-retour exact toute l'annee, ordre exige par Wear OS`() {
        val places = listOf(References.aladhanCity("paris"), References.aladhanCity("bamako"), reykjavik)
        // Montre à l'heure du lieu, ou loin de lui (voyage).
        for (place in places) for (zone in listOf(place.zoneId, ZoneId.of("Asia/Tokyo"), ZoneId.of("America/Los_Angeles"))) {
            for (d in 0L until 365L step 3) {
                val date = LocalDate.of(2027, 1, 1).plusDays(d)
                val day = SeliDay.times(date, place, SeliSettings(place = place)) ?: continue
                val p = DayRing.of(day, zone)
                assertEquals(expected(day, zone), read(p), "${place.name} $date $zone")
                assertTrue(p.min < p.value && p.value < p.max)
            }
        }
    }
}
