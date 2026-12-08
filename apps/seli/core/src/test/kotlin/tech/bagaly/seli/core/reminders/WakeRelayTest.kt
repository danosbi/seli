package tech.bagaly.seli.core.reminders

import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * BC97 (décision du 08/12/2026) : sans l'heure exacte, des réveils relais livrés même en veille profonde. Règle
 * d'Android simulée par [WakeRelay.delivery] : livraison entre l'heure demandée et + 0,75 × délai (plafond 1 h), et
 * une seule toutes les 9 minutes en veille profonde. Sources : AOSP `AlarmManagerService` (`maxTriggerTime`,
 * `allow_while_idle_compat_quota=1`, `allow_while_idle_compat_window=+9m`), relues sur l'émulateur avec `dumpsys alarm`.
 */
class WakeRelayTest {

    private val target = Instant.parse("2026-12-09T06:19:00Z") // Fajr de Niort, 07:19 à Paris

    /** Déroule la chaîne ; [pick] choisit l'arrivée dans la plage d'Android. Renvoie (retard final, nombre de réveils). */
    private fun chain(lead: Duration, pick: (ClosedRange<Instant>) -> Instant): Pair<Duration, Int> {
        var now = target.minus(lead)
        var last: Instant? = null
        var wakes = 0
        while (true) {
            val ask = WakeRelay.next(now, target)
            val got = pick(WakeRelay.delivery(now, ask, last))
            wakes++
            assertTrue(wakes < 40, "chaîne sans fin depuis $lead")
            if (ask == target || got >= target) return Duration.between(target, got) to wakes
            now = got
            last = got
        }
    }

    private val leads = listOf(10, 12, 19, 20, 25, 30, 45, 61, 62, 90, 120, 360, 720, 1440).map { Duration.ofMinutes(it.toLong()) }

    @Test
    fun `reveils livres a l'heure demandee - le rappel arrive a l'heure, en peu de reveils`() {
        for (lead in leads) {
            val (late, wakes) = chain(lead) { it.start }
            assertEquals(Duration.ZERO, late, "depuis $lead")
            assertTrue(wakes <= 8, "$wakes réveils depuis $lead")
        }
    }

    @Test
    fun `reveils livres au plus tard - moins de 15 min de retard, jamais jete (20 min)`() {
        for (lead in leads) {
            val (late, _) = chain(lead) { it.endInclusive }
            assertTrue(late < Duration.ofMinutes(15), "retard $late depuis $lead")
        }
    }

    @Test
    fun `reveils livres au hasard dans la plage d'Android`() {
        val random = Random(97)
        repeat(1000) {
            val lead = Duration.ofSeconds(random.nextLong(9 * 60, 26 * 3600))
            val (late, _) = chain(lead) { r ->
                r.start.plusMillis(random.nextLong(0, Duration.between(r.start, r.endInclusive).toMillis() + 1))
            }
            assertTrue(late < Duration.ofMinutes(15), "retard $late depuis $lead")
        }
    }

    @Test
    fun `dernier relais dix minutes avant, pour que la limite des 9 minutes ne retienne pas le rappel`() {
        assertEquals(target.minus(WakeRelay.LAST_RELAY), WakeRelay.next(target.minus(Duration.ofMinutes(20)), target))
        assertEquals(target, WakeRelay.next(target.minus(Duration.ofMinutes(19)), target))
        assertEquals(target, WakeRelay.next(target.plusSeconds(30), target))
    }

    @Test
    fun `six heures avant - un premier relais cinq heures plus tard, pas une heure de retard`() {
        val now = target.minus(Duration.ofHours(6))
        val first = WakeRelay.next(now, target)
        assertEquals(Duration.ofMinutes(299), Duration.between(now, first))
        assertTrue(WakeRelay.delivery(now, first, null).endInclusive < target)
    }
}
