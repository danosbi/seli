package tech.bagaly.seli.surfaces

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.IntentFilter
import android.content.pm.PackageInfo
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.ui.theme.SeliTheme
import tech.bagaly.seli.ui.today.FaceHelpScreen

/** Cadran Seli installé avant l'appli (16/12) : le dire, et ouvrir la liste « Ajouter » des cadrans. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class FaceLinkTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val pm get() = shadowOf(app.packageManager)

    private fun install(face: Long, seli: Long) {
        pm.installPackage(PackageInfo().apply { packageName = FaceLink.FACE_PACKAGES.first(); firstInstallTime = face })
        pm.getInternalMutablePackageInfo(app.packageName).firstInstallTime = seli
    }

    private fun picker() {
        val list = ComponentName("com.google.android.wearable.sysui", "ListeDesCadrans")
        pm.addActivityIfNotPresent(list)
        pm.addIntentFilterForActivity(list, IntentFilter(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).apply { addCategory(android.content.Intent.CATEGORY_DEFAULT) })
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `cadran d'abord - repere, jusqu'a ce qu'une information de Seli soit sur un cadran`() {
        assertFalse(FaceLink.faceBeforeApp(app))
        install(face = 1_000, seli = 2_000)
        assertTrue(FaceLink.faceBeforeApp(app))
        FaceLink.activated(app, 12)
        assertFalse(FaceLink.faceBeforeApp(app))
        FaceLink.deactivated(app, 12)
        install(face = 3_000, seli = 2_000)
        assertFalse(FaceLink.faceBeforeApp(app))
        assertTrue(FaceLink.needsHelp(app))
    }

    @Test
    fun `aide - le message et le bouton qui ouvre la liste des cadrans`() {
        install(face = 1_000, seli = 2_000)
        picker()
        compose.setContent { SeliTheme { FaceHelpScreen() } }
        assertTrue(shown("Votre cadran Seli a été ajouté avant l'appli"))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Ouvrir la liste des cadrans"))
        compose.onNodeWithText("Ouvrir la liste des cadrans").performClick()
        assertEquals(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun `montre sans cette liste - la consigne seule, sans bouton`() {
        install(face = 3_000, seli = 2_000)
        compose.setContent { SeliTheme { FaceHelpScreen() } }
        assertTrue(shown("Le plus simple"))
        assertFalse(shown("Ouvrir la liste des cadrans"))
    }
}
