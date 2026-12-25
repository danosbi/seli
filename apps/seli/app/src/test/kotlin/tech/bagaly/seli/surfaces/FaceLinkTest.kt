package tech.bagaly.seli.surfaces

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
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
import org.junit.Assert.assertNull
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
import tech.bagaly.seli.ui.today.FaceHelpScreen
import java.io.File

/** Cadran installé avant l'appli (16/12) : le dire, en nommant le bon cadran, et ouvrir la liste « Ajouter » des cadrans. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr")
class FaceLinkTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val packages get() = shadowOf(app.packageManager)

    private fun installSeli(at: Long) {
        packages.getInternalMutablePackageInfo(app.packageName).firstInstallTime = at
    }

    private fun installFace(id: String, name: String, at: Long) {
        val face = "tech.bagaly.watchface.$id"
        packages.installPackage(
            PackageInfo().apply {
                packageName = face
                firstInstallTime = at
                applicationInfo = ApplicationInfo().apply {
                    packageName = face
                    nonLocalizedLabel = name
                }
            },
        )
    }

    private fun addFaceList() {
        val list = ComponentName("com.google.android.wearable.sysui", "ListeDesCadrans")
        packages.addActivityIfNotPresent(list)
        val filter = IntentFilter(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).apply { addCategory(Intent.CATEGORY_DEFAULT) }
        packages.addIntentFilterForActivity(list, filter)
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Robolectric ne cache aucun paquet : la déclaration se vérifie dans le manifeste lui-même. */
    @Test
    fun `manifeste - chaque cadran est declare, sinon Android le cache a l'appli`() {
        val declared = Regex("""<package android:name="tech\.bagaly\.watchface\.(\w+)" />""")
            .findAll(File("src/main/AndroidManifest.xml").readText()).map { it.groupValues[1] }.toList()
        // L'Anneau 24 h n'est pas publié : déclaré pour nos essais, absent de l'écran « Cadrans ».
        val expected = OurFace.entries.map { it.packageName.removePrefix(OurFace.PACKAGE_PREFIX) } + "seli24"
        assertEquals(expected.toSet(), declared.toSet())
        assertEquals("aucun doublon", declared.size, declared.toSet().size)
    }

    @Test
    fun `cadran d'abord - repere et nomme, jusqu'a ce qu'une information de Seli soit sur un cadran`() {
        installSeli(at = 2_000)
        assertNull(FaceLink.faceToLink(app))
        installFace("neige", "Neige", at = 1_000)
        assertEquals(FaceToLink("Neige", addedBeforeApp = true), FaceLink.faceToLink(app))
        FaceLink.activated(app, 12)
        assertNull(FaceLink.faceToLink(app))
        FaceLink.deactivated(app, 12)
        assertEquals(FaceToLink("Neige", addedBeforeApp = true), FaceLink.faceToLink(app))
    }

    @Test
    fun `cadran apres l'appli - a relier, sans dire qu'il etait la avant`() {
        installSeli(at = 2_000)
        installFace("galet", "Galet", at = 3_000)
        assertEquals(FaceToLink("Galet", addedBeforeApp = false), FaceLink.faceToLink(app))
    }

    @Test
    fun `plusieurs cadrans - le dernier installe avant l'appli`() {
        installSeli(at = 2_000)
        installFace("seli", "Seli Prière", at = 1_000)
        installFace("sable", "Sable", at = 1_500)
        installFace("eau", "Eau", at = 3_000)
        assertEquals(FaceToLink("Sable", addedBeforeApp = true), FaceLink.faceToLink(app))
    }

    @Test
    fun `autre cadran - pas l'un des notres, rien a relier`() {
        installSeli(at = 2_000)
        packages.installPackage(PackageInfo().apply { packageName = "com.example.watchface"; firstInstallTime = 1_000 })
        assertNull(FaceLink.faceToLink(app))
    }

    @Test
    fun `aide - le message nomme le cadran et le bouton ouvre la liste des cadrans`() {
        installSeli(at = 2_000)
        installFace("neige", "Neige", at = 1_000)
        addFaceList()
        compose.setContent { SeliTheme { FaceHelpScreen() } }
        assertTrue(shown("Votre cadran Neige a été ajouté avant l'appli"))
        assertTrue(shown("rajoutez Neige avec +"))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Ouvrir la liste des cadrans"))
        compose.onNodeWithText("Ouvrir la liste des cadrans").performClick()
        assertEquals(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun `montre sans cette liste - la consigne seule, sans bouton`() {
        installSeli(at = 2_000)
        installFace("seli", "Seli Prière", at = 3_000)
        compose.setContent { SeliTheme { FaceHelpScreen() } }
        assertTrue(shown("puis choisissez Seli Prière"))
        assertFalse(shown("Ouvrir la liste des cadrans"))
    }

    @Test
    fun `cadran relie pendant que l'aide est ouverte - consigne generale`() {
        compose.setContent { SeliTheme { FaceHelpScreen() } }
        assertTrue(shown("puis choisissez Seli."))
    }
}
