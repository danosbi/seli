package tech.bagaly.seli.surfaces

import android.Manifest
import android.app.AlarmManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.seli
import java.time.ZoneId

/**
 * Recalcul des surfaces (démarrage, minuit, changement d'heure ou de fuseau, mise à jour de l'appli) : les réveils
 * de minuit et des rappels sont programmés **quoi qu'il arrive à l'affichage** (revue du 01/12, BC9). Sous
 * Robolectric, les demandes de mise à jour des complications et de la tuile n'ont pas de système en face : le
 * recalcul doit continuer quand même.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SurfaceRefreshTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))

    @Before
    fun configured(): Unit = runBlocking {
        app.seli.settings.update {
            it.copy(
                onboardingDone = true,
                locationMode = LocationMode.CITY,
                place = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR"),
                remindersEnabled = true,
            )
        }
    }

    @Test
    fun `notifications autorisees - reveil de minuit et rappel programmes`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { SurfaceUpdater.refreshNow(app) }
        val actions = alarms.scheduledAlarms.map { it.operation?.let { op -> shadowOf(op).savedIntent.action } }
        assertTrue("réveil de minuit : $actions", SurfaceUpdater.ACTION_REFRESH in actions)
        assertTrue("prochain rappel : $actions", "tech.bagaly.seli.action.REMIND" in actions)
    }

    @Test
    fun `notifications refusees - reveil de minuit, aucun rappel`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { SurfaceUpdater.refreshNow(app) }
        val actions = alarms.scheduledAlarms.map { it.operation?.let { op -> shadowOf(op).savedIntent.action } }
        assertTrue(SurfaceUpdater.ACTION_REFRESH in actions)
        assertEquals(0, actions.count { it == "tech.bagaly.seli.action.REMIND" })
    }

    /** Notifications coupées puis rétablies dans les paramètres, sans rouvrir Seli (revue du 11/12). */
    @Test
    fun `notifications retablies - les rappels repartent`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { SurfaceUpdater.refreshNow(app) }
        // Le recalcul demandé par les réglages de [configured] (500 ms après) poserait le rappel à la place de l'annonce.
        repeat(60) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        fun actions() = alarms.scheduledAlarms.map { it.operation?.let { op -> shadowOf(op).savedIntent.action } }
        assertTrue("trop tôt : ${actions()}", "tech.bagaly.seli.action.REMIND" !in actions())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.sendBroadcast(android.content.Intent(android.app.NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED).setPackage(app.packageName))
        repeat(100) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if ("tech.bagaly.seli.action.REMIND" in actions()) return
            Thread.sleep(20)
        }
        assertTrue("prochain rappel : ${actions()}", "tech.bagaly.seli.action.REMIND" in actions())
    }

    /**
     * Essai demandé par Daouda le 01/12 : une erreur de l'affichage (complications, tuile) n'empêche ni le
     * réveil de minuit ni le prochain rappel, et chaque surface est quand même tentée.
     */
    @Test
    fun `erreur de l'affichage - reveils programmes quand meme`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val tried = mutableListOf<String>()
        val failing = object : SurfaceUpdater.Display {
            override fun complications(context: android.content.Context) {
                tried += "complications"; throw IllegalStateException("complications indisponibles")
            }
            override fun tile(context: android.content.Context) {
                tried += "tuile"; throw IllegalArgumentException("mise en page refusée")
            }
        }
        runBlocking { SurfaceUpdater.refreshNow(app, failing) }
        val actions = alarms.scheduledAlarms.map { it.operation?.let { op -> shadowOf(op).savedIntent.action } }
        assertTrue("réveil de minuit : $actions", SurfaceUpdater.ACTION_REFRESH in actions)
        assertTrue("prochain rappel : $actions", "tech.bagaly.seli.action.REMIND" in actions)
        assertEquals(listOf("complications", "tuile"), tried)
    }
}
