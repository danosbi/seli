package tech.bagaly.seli.diag

import android.content.Context
import android.util.Log
import tech.bagaly.seli.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Journal de la boussole, pour le test interne (demande de Daouda, 20/12) : la calibration reste parfois longtemps à
 * « faible », et le journal de la montre s'efface en quelques minutes. Écrit dans un fichier de la montre, jamais envoyé :
 * précision, champ mesuré, correction du système, inclinaison. Ni position, ni ville, ni champ attendu (qui dépend du lieu).
 *
 * Lecture : `adb -s <montre> pull /sdcard/Android/data/tech.bagaly.seli/files/boussole.txt`.
 * Coupé avant la production (`COMPASS_JOURNAL`, app/build.gradle.kts) : le fichier est alors effacé.
 */
internal class CompassJournal private constructor(private val file: File) {

    private val lines = StringBuilder()
    private var lastSample = 0L

    /** Un moment de l'écran : ouverture, précision qui change, calibrée, « Continuer quand même »… */
    fun note(text: String) = add("# ${LocalDateTime.now().withNano(0)} $text")

    /** Une mesure brute ([raw] : champ puis correction du système, en microteslas), cinq par seconde au plus. */
    fun sample(elapsedMs: Long, accuracy: Int?, raw: FloatArray, up: FloatArray?) {
        if (elapsedMs - lastSample < SAMPLE_MS) return
        lastSample = elapsedMs
        val values = raw.take(6) + (up?.toList() ?: emptyList())
        add("$elapsedMs;${accuracy ?: "-"};" + values.joinToString(";") { String.format(Locale.ROOT, "%.2f", it) })
    }

    private fun add(line: String) {
        lines.append(line).append('\n')
        if (lines.length > BUFFER) flush()
    }

    fun flush() {
        if (lines.isEmpty()) return
        val text = lines.toString()
        lines.clear()
        writer.execute {
            runCatching {
                // Trop gros : on garde la moitié la plus récente.
                if (file.length() > MAX_BYTES) file.writeText(file.readText().takeLast((MAX_BYTES / 2).toInt()).substringAfter('\n'))
                file.appendText(text)
            }.onFailure { Log.w("Seli", "journal de la boussole", it) }
        }
    }

    companion object {
        private const val SAMPLE_MS = 200L
        private const val BUFFER = 4_000
        internal const val MAX_BYTES = 1_000_000L
        private val writer = Executors.newSingleThreadExecutor { Thread(it, "boussole-journal").apply { isDaemon = true } }

        /** Null hors du test interne : rien n'est écrit, et un ancien fichier est effacé. */
        fun open(context: Context, enabled: Boolean = BuildConfig.COMPASS_JOURNAL): CompassJournal? {
            val app = context.applicationContext
            if (!enabled) {
                writer.execute { runCatching { app.getExternalFilesDir(null)?.let { File(it, NAME).delete() } } }
                return null
            }
            val dir = app.getExternalFilesDir(null) ?: return null
            return CompassJournal(File(dir, NAME))
        }

        internal const val NAME = "boussole.txt"
    }
}
