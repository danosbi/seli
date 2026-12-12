package tech.bagaly.seli.phone

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.bagaly.seli.phone.scan.PageReader
import java.io.File

/**
 * Vraie lecture d'une image par ML Kit, sur l'appareil, sans Internet ni état du réseau (revue du 12/12) : la lecture
 * marche, et l'appli ne s'arrête pas ensuite (statistiques d'usage de ML Kit, qui ne doivent rien planifier).
 */
@RunWith(AndroidJUnit4::class)
class PageReaderDeviceTest {

    @Test
    fun image_lue_sur_le_telephone_sans_reseau() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = Bitmap.createBitmap(1800, 300, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            val paint = Paint().apply { color = Color.BLACK; textSize = 56f; isAntiAlias = true }
            drawText("1   06:47   08:31   13:02   15:20   17:35   19:10", 20f, 120f, paint)
            drawText("2   06:48   08:32   13:02   15:21   17:36   19:11", 20f, 240f, paint)
        }
        val file = File(File(context.cacheDir, "photos").apply { mkdirs() }, "essai.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".photos", file)
        val pages = PageReader.read(context, uri)
        val words = pages.flatten().map { it.text }
        assertTrue("$words", words.any { "06:47" in it } && words.any { "19:11" in it })
        // Laisse aux statistiques de ML Kit le temps de tenter un envoi : sans l'état du réseau, ML Kit journalise
        // « Error scheduling event » et continue (essai du 12/12 sur Android 16) ; l'appli doit tenir.
        Thread.sleep(15_000)
    }
}
