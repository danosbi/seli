package tech.bagaly.seli.surfaces

import android.app.AlarmManager
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.widget.WidgetUpdater

/**
 * Widget Wear OS 7 (revue du 01/12, BC10) : un rendu qui échoue est retenté 1, 5 puis 15 min plus tard ; après la
 * 3e relance, le compteur repart de zéro ; un rendu réussi le remet à zéro. L'échec ne se provoque pas sur
 * l'émulateur : il est simulé ici.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetRetryTest {

    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val failures get() = app.getSharedPreferences("seli_widget", Context.MODE_PRIVATE).getInt("failures", 0)

    private fun failOnce(): Long {
        val before = System.currentTimeMillis()
        runBlocking { WidgetUpdater.update(app) { throw IllegalStateException("hôte du widget indisponible") } }
        val alarm = alarms.scheduledAlarms.maxByOrNull { it.triggerAtTime }!!
        return (alarm.triggerAtTime - before + 30_000) / 60_000
    }

    @Test
    fun `rendu impossible - relance a 1, 5 puis 15 min, puis remise a zero`() {
        assertEquals(1L, failOnce())
        assertEquals(1, failures)
        assertEquals(5L, failOnce())
        assertEquals(15L, failOnce())
        assertEquals(3, failures)
        runBlocking { WidgetUpdater.update(app) { throw IllegalStateException("toujours impossible") } }
        assertEquals("après la 3e relance, on attend le créneau suivant", 0, failures)
    }

    @Test
    fun `rendu reussi - compteur remis a zero`() {
        failOnce()
        var rendered = false
        runBlocking { WidgetUpdater.update(app) { rendered = true } }
        assertTrue(rendered)
        assertEquals(0, failures)
    }
}
