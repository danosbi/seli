package tech.bagaly.seli.phone.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import tech.bagaly.seli.core.timetable.TextBox
import tech.bagaly.seli.core.timetable.TimetableReader

/**
 * Texte placé des pages d'un calendrier : photo ou image (ML Kit, modèle embarqué : rien ne part sur Internet), PDF
 * (chaque page rendue en image, puis lue de même), CSV ou texte (lu tel quel). Une liste de morceaux par page.
 *
 * ML Kit ne lit que l'alphabet latin et les chiffres occidentaux (0-9) : une affiche en chiffres arabes orientaux
 * (٠١٢…) n'est pas lue (limite connue, 12/12).
 */
object PageReader {

    /** Au plus 24 pages : un calendrier de l'année tient en 12 ou 13. */
    private const val MAX_PAGES = 24

    /** Largeur de rendu d'une page de PDF, en pixels : assez pour des chiffres de 8 pt. */
    private const val PDF_WIDTH = 2400

    class Unsupported : Exception()

    suspend fun read(context: Context, uri: Uri): List<List<TextBox>> {
        val type = context.contentResolver.getType(uri).orEmpty()
        val name = uri.lastPathSegment.orEmpty().lowercase()
        return when {
            type == "application/pdf" || name.endsWith(".pdf") -> pdf(context, uri)
            type.startsWith("image/") -> listOf(image(InputImage.fromFilePath(context, uri)))
            type.startsWith("text/") || name.endsWith(".csv") || name.endsWith(".txt") -> listOf(text(context, uri))
            else -> throw Unsupported()
        }
    }

    private suspend fun text(context: Context, uri: Uri): List<TextBox> = withContext(Dispatchers.IO) {
        val content = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
        TimetableReader.boxesFromText(content.take(200_000))
    }

    private suspend fun pdf(context: Context, uri: Uri): List<List<TextBox>> {
        val bitmaps = withContext(Dispatchers.IO) {
            val fd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext emptyList()
            fd.use {
                PdfRenderer(it).use { renderer ->
                    (0 until minOf(renderer.pageCount, MAX_PAGES)).map { i ->
                        renderer.openPage(i).use { page ->
                            val scale = PDF_WIDTH.toFloat() / page.width
                            val bitmap = Bitmap.createBitmap(PDF_WIDTH, (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    }
                }
            }
        }
        return bitmaps.map { bitmap ->
            try {
                image(InputImage.fromBitmap(bitmap, 0))
            } finally {
                bitmap.recycle()
            }
        }
    }

    private suspend fun image(input: InputImage): List<TextBox> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            boxes(recognizer.process(input).await())
        } finally {
            recognizer.close()
        }
    }

    /** Un morceau par mot lu (« 06:47 », « Fajr ») : la position de chaque case compte, pas les lignes de ML Kit. */
    private fun boxes(text: Text): List<TextBox> = text.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { e ->
        val r = e.boundingBox ?: return@mapNotNull null
        TextBox(e.text, r.left, r.top, r.right, r.bottom)
    }
}
