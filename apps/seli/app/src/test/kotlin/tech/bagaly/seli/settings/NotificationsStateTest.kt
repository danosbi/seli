package tech.bagaly.seli.settings

import android.Manifest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.R
import tech.bagaly.seli.ui.settings.notificationsAllowed

/**
 * Notifications refusées (revue du 01/12, BC14) : l'écran Réglages › Rappels doit le savoir pour le dire, au lieu
 * de couper rappels et question de la veille en silence ; le message existe en français et en anglais.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationsStateTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun `permission refusee - signalee`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(notificationsAllowed(app))
    }

    @Test
    fun `permission accordee - rien a signaler`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(notificationsAllowed(app))
    }

    @Test
    @Config(qualifiers = "fr")
    fun `message en francais`() {
        assertTrue(app.getString(R.string.notifications_denied).startsWith("Notifications refusées"))
    }

    @Test
    @Config(qualifiers = "en")
    fun `message en anglais`() {
        assertTrue(app.getString(R.string.notifications_denied).startsWith("Notifications are off"))
    }
}
