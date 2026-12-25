package tech.bagaly.seli.ui.settings

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tech.bagaly.seli.core.faces.OurFace
import tech.bagaly.seli.ui.theme.SeliTheme

/** L'écran « Cadrans » de la montre : qui y figure, ce que dit chaque ligne et ce qu'ouvre un toucher. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class FacesScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val packages get() = shadowOf(app.packageManager)

    private val wearOs4 = 33
    private val wearOs5 = 34

    private fun show(watchSdk: Int = wearOs5) = compose.setContent { SeliTheme { FacesScreen(watchSdk) } }

    private fun touch(faceName: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(faceName))
        compose.onNodeWithText(faceName).performClick()
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `cadran a installer - sa fiche s'ouvre dans le Play Store de la montre`() {
        show()
        touch("Neige immaculée")
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(OurFace.PRISTINE_SNOW.playPage, opened.dataString)
        assertEquals(OurFace.PLAY_STORE, opened.`package`)
    }

    @Test
    fun `cadran deja installe - marque, et le toucher ouvre la liste des cadrans`() {
        packages.installPackage(PackageInfo().apply { packageName = OurFace.SELI.packageName })
        addFaceList()
        show()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Seli Prière"))
        assertTrue(shown("Installé"))
        touch("Seli Prière")
        assertEquals(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun `montre Wear OS 4 - aucun cadran qu'elle ne peut pas installer`() {
        show(watchSdk = wearOs4)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Aiguilles"))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("complète sans les cadrans payants", substring = true))
        assertEquals(false, shown("Galet"))
    }

    private fun addFaceList() {
        val list = ComponentName("com.google.android.wearable.sysui", "ListeDesCadrans")
        packages.addActivityIfNotPresent(list)
        val filter = IntentFilter(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).apply { addCategory(Intent.CATEGORY_DEFAULT) }
        packages.addIntentFilterForActivity(list, filter)
    }
}
