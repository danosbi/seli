package tech.bagaly.seli.phone

import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.bagaly.seli.phone.scan.PageReader
import java.io.File

/**
 * Outil (pas un test) : lit par ML Kit de vraies photos d'affiches et écrit les morceaux lus, pour en faire des tests du
 * lecteur (`core/src/test/resources/affiches`, `RealPostersTest`). Sans photo, il ne fait rien.
 *
 * Sur l'émulateur de téléphone (appli et APK de test installés) :
 * ```
 * adb -s emulator-5572 push photos/. /data/local/tmp/affiches/
 * adb -s emulator-5572 shell 'run-as tech.bagaly.seli mkdir -p files/affiches; cd /data/local/tmp/affiches; for f in $(ls); do run-as tech.bagaly.seli cp /data/local/tmp/affiches/$f files/affiches/; done'
 * adb -s emulator-5572 shell am instrument -w -e class tech.bagaly.seli.phone.PosterDumpTool tech.bagaly.seli.test/androidx.test.runner.AndroidJUnitRunner
 * adb -s emulator-5572 exec-out run-as tech.bagaly.seli cat files/affiches/photo1.tsv > photo1.tsv
 * ```
 * Chaque ligne du `.tsv` : texte, gauche, haut, droite, bas (un morceau par mot, comme dans l'appli).
 */
@RunWith(AndroidJUnit4::class)
class PosterDumpTool {
    @Test
    fun lire_les_photos() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photos = File(context.filesDir, "affiches").listFiles { f -> f.name.endsWith(".jpg") }?.sorted().orEmpty()
        assumeTrue("aucune photo dans files/affiches", photos.isNotEmpty())
        val cache = File(context.cacheDir, "photos").apply { mkdirs() }
        for (src in photos) {
            val copy = File(cache, src.name)
            src.copyTo(copy, overwrite = true)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".photos", copy)
            val boxes = PageReader.read(context, uri).single()
            File(src.parentFile, src.name.removeSuffix(".jpg") + ".tsv").writeText(
                boxes.joinToString("\n") { "${it.text.replace('\t', ' ')}\t${it.left}\t${it.top}\t${it.right}\t${it.bottom}" } + "\n",
            )
            copy.delete()
        }
    }
}
