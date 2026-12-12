package tech.bagaly.seli.phone.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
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
import kotlin.math.sqrt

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

    /**
     * Au plus 8 millions de pixels par image (32 Mo en mémoire) : une page très haute ou une photo de 50 Mpx
     * est réduite d'autant, au lieu de faire manquer de mémoire (revue du 12/12).
     */
    private const val MAX_PIXELS = 8_000_000L

    /** Au plus 200 Ko lus d'un fichier texte. */
    private const val MAX_TEXT = 200_000

    class Unsupported : Exception()

    suspend fun read(context: Context, uri: Uri): List<List<TextBox>> {
        val type = context.contentResolver.getType(uri).orEmpty()
        val name = uri.lastPathSegment.orEmpty().lowercase()
        return try {
            when {
                type == "application/pdf" || name.endsWith(".pdf") -> pdf(context, uri)
                type.startsWith("image/") -> listOf(image(photo(context, uri)))
                type.startsWith("text/") || name.endsWith(".csv") || name.endsWith(".txt") -> listOf(text(context, uri))
                else -> throw Unsupported()
            }
        } catch (e: OutOfMemoryError) {
            throw java.io.IOException("image trop grande", e)
        }
    }

    private suspend fun text(context: Context, uri: Uri): List<TextBox> = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(MAX_TEXT)
            var n = 0
            while (n < MAX_TEXT) {
                val r = input.read(buffer, n, MAX_TEXT - n)
                if (r < 0) break
                n += r
            }
            buffer.copyOf(n)
        } ?: ByteArray(0)
        TimetableReader.boxesFromText(decode(bytes))
    }

    /**
     * Texte en UTF-8 (marque d'ordre des octets retirée), sinon en Windows-1252 : un CSV enregistré par Excel en
     * français (« Février », « Août ») n'est pas en UTF-8 (revue du 12/12).
     */
    internal fun decode(bytes: ByteArray): String {
        val utf8 = Charsets.UTF_8.newDecoder()
        val text = try {
            utf8.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            String(bytes, charset("windows-1252"))
        }
        return text.removePrefix("\uFEFF")
    }

    /** Photo réduite pour tenir dans [MAX_PIXELS], tournée selon son EXIF. */
    private suspend fun photo(context: Context, uri: Uri): InputImage = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw Unsupported()
        var sample = 1
        while (bounds.outWidth.toLong() / sample * (bounds.outHeight.toLong() / sample) > MAX_PIXELS) sample *= 2
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw Unsupported()
        val rotation = try {
            when (resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
        InputImage.fromBitmap(bitmap, rotation)
    }

    /** Une page à la fois : rendue, lue, puis libérée. */
    private suspend fun pdf(context: Context, uri: Uri): List<List<TextBox>> {
        val fd = withContext(Dispatchers.IO) { context.contentResolver.openFileDescriptor(uri, "r") } ?: return emptyList()
        return fd.use {
            val renderer = withContext(Dispatchers.IO) { PdfRenderer(it) }
            renderer.use { r ->
                (0 until minOf(r.pageCount, MAX_PAGES)).map { i ->
                    val bitmap = withContext(Dispatchers.IO) {
                        r.openPage(i).use { page ->
                            val w = page.width.coerceAtLeast(1)
                            val h = page.height.coerceAtLeast(1)
                            val scale = minOf(PDF_WIDTH.toFloat() / w, sqrt(MAX_PIXELS.toDouble() / (w.toLong() * h)).toFloat())
                            val bitmap = Bitmap.createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    }
                    try {
                        image(InputImage.fromBitmap(bitmap, 0))
                    } finally {
                        bitmap.recycle()
                    }
                }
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
