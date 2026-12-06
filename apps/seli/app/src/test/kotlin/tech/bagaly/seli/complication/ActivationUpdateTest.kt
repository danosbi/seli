package tech.bagaly.seli.complication

import android.content.ComponentName
import androidx.wear.watchface.complications.data.ComplicationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Wear OS 6 (essai du 06/12 sur emulator-5566, BC90) : un emplacement où l'on vient de choisir Seli dans l'éditeur
 * restait « sans donnée » jusqu'à l'ouverture de l'appli. À l'activation, Seli demande la mise à jour de cet
 * emplacement (et seulement de lui) au système.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActivationUpdateTest {

    @Test
    fun `l'activation demande la donnee de l'emplacement`() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).clearBroadcastIntents()
        val service = Robolectric.buildService(NextPrayerService::class.java).create().get()

        service.onComplicationActivated(42, ComplicationType.RANGED_VALUE)

        val requests = shadowOf(app).broadcastIntents.filter { it.action == ACTION_REQUEST_UPDATE }
        assertEquals(1, requests.size)
        val request = requests.single()
        assertEquals(ComponentName(app, NextPrayerService::class.java),
            request.getParcelableExtra(EXTRA_PROVIDER_COMPONENT, ComponentName::class.java))
        assertTrue(request.getIntArrayExtra(EXTRA_COMPLICATION_IDS)!!.contentEquals(intArrayOf(42)))
    }

    private companion object {
        // Constantes de androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester.
        const val ACTION_REQUEST_UPDATE = "android.support.wearable.complications.ACTION_REQUEST_UPDATE"
        const val EXTRA_PROVIDER_COMPONENT = "android.support.wearable.complications.EXTRA_PROVIDER_COMPONENT"
        const val EXTRA_COMPLICATION_IDS = "android.support.wearable.complications.EXTRA_COMPLICATION_IDS"
    }
}
