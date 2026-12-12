package tech.bagaly.seli.phone.scan

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.timetable.MosqueTimetable
import tech.bagaly.seli.core.timetable.TextBox
import tech.bagaly.seli.core.timetable.TimetableReader
import tech.bagaly.seli.phone.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth

/** Un mois lu, à vérifier : le texte de la page est gardé pour relire si l'utilisateur corrige le mois. */
data class MonthPage(
    val boxes: List<TextBox>,
    val month: YearMonth,
    val days: Map<Int, Map<PrayerKind, LocalTime>>,
    val doubtful: Set<Pair<Int, PrayerKind>>,
    val verified: Boolean = false,
    /** Rang du mois sur la page : 0, ou 1 pour le second mois d'une affiche à cheval sur deux mois. */
    val part: Int = 0,
)

/**
 * Import du calendrier de la mosquée (décision du 12/12) : lecture des pages, vérification mois par mois par
 * l'utilisateur, puis calendrier prêt à envoyer à la montre. Rien n'est inventé : une case illisible reste vide.
 */
class ScanViewModel(app: Application) : AndroidViewModel(app) {

    var pages by mutableStateOf<List<MonthPage>>(emptyList())
        private set

    /** Page affichée. */
    var current by mutableStateOf(0)
        private set

    var reading by mutableStateOf(false)
        private set

    /** Message à montrer après une lecture (ressource et nombre de pages), null sinon. */
    var message by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    fun dismissMessage() {
        message = null
    }

    /** Photo prise par l'appli (dossier privé « photos ») : effacée dès qu'elle est lue (revue du 12/12). */
    private fun forgetPhoto(uri: Uri) {
        val app = getApplication<android.app.Application>()
        if (uri.authority == app.packageName + ".photos") runCatching { app.contentResolver.delete(uri, null, null) }
    }

    /** Lit un fichier ou une photo et ajoute ses mois. */
    fun add(uri: Uri, settings: SeliSettings, today: LocalDate) {
        val place = settings.place ?: return
        reading = true
        viewModelScope.launch {
            val read = try {
                PageReader.read(getApplication(), uri)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: PageReader.Unsupported) {
                message = R.string.scan_unsupported to 0
                reading = false
                return@launch
            } catch (e: Exception) {
                message = R.string.scan_failed to 0
                reading = false
                forgetPhoto(uri)
                return@launch
            }
            forgetPhoto(uri)
            var last = pages.lastOrNull()?.month
            var skipped = 0
            val added = withContext(Dispatchers.Default) {
                read.flatMap { boxes ->
                    val month = guessMonth(TimetableReader.monthHint(boxes), last, today)
                    val found = scan(boxes, month, place, settings)
                    if (found.isEmpty()) skipped++ else last = found.last().month
                    found
                }
            }
            if (added.isNotEmpty()) {
                current = pages.size
                pages = pages + added
            }
            message = when {
                added.isEmpty() -> R.string.scan_nothing to 0
                skipped > 0 -> R.plurals.scan_skipped_pages to skipped
                else -> null
            }
            reading = false
        }
    }

    /** Le mois de la page est corrigé : relecture avec les heures calculées de ce mois. */
    fun changeMonth(index: Int, month: YearMonth, settings: SeliSettings) {
        val page = pages.getOrNull(index) ?: return
        val place = settings.place ?: return
        viewModelScope.launch {
            // Second mois d'une affiche : la page est relue à partir du mois d'avant.
            val again = withContext(Dispatchers.Default) { scan(page.boxes, month.minusMonths(page.part.toLong()), place, settings) }
                .firstOrNull { it.part == page.part }?.takeIf { it.month == month }
                ?: page.copy(month = month, days = page.days.filterKeys { it <= month.lengthOfMonth() }, verified = false)
            pages = pages.toMutableList().also { it[index] = again }
        }
    }

    fun show(index: Int) {
        if (index in pages.indices) current = index
    }

    /** Case corrigée par l'utilisateur : elle n'est plus douteuse. */
    fun set(day: Int, kind: PrayerKind, time: LocalTime) {
        val page = pages.getOrNull(current) ?: return
        val times = (page.days[day] ?: emptyMap()) + (kind to time)
        pages = pages.toMutableList().also {
            it[current] = page.copy(days = page.days + (day to times), doubtful = page.doubtful - (day to kind))
        }
    }

    /** Case vidée : la montre calculera ce jour-là. */
    fun clear(day: Int, kind: PrayerKind) {
        val page = pages.getOrNull(current) ?: return
        val times = (page.days[day] ?: emptyMap()) - kind
        pages = pages.toMutableList().also {
            it[current] = page.copy(days = if (times.isEmpty()) page.days - day else page.days + (day to times), doubtful = page.doubtful - (day to kind))
        }
    }

    fun markVerified() {
        val page = pages.getOrNull(current) ?: return
        pages = pages.toMutableList().also { it[current] = page.copy(verified = true) }
        pages.indexOfFirst { !it.verified }.takeIf { it >= 0 }?.let { current = it }
    }

    fun removeCurrent() {
        if (current !in pages.indices) return
        pages = pages.filterIndexed { i, _ -> i != current }
        current = current.coerceAtMost(pages.lastIndex).coerceAtLeast(0)
    }

    /** Lieu des pages lues : un autre lieu les remet à zéro (heures comparées au calcul de ce lieu, revue du 12/12). */
    private var place: Place? = null

    fun placeIs(place: Place) {
        if (this.place != null && this.place != place) reset()
        this.place = place
    }

    fun reset() {
        pages = emptyList()
        current = 0
        message = null
    }

    val allVerified: Boolean get() = pages.isNotEmpty() && pages.all { it.verified }

    /**
     * Le calendrier à envoyer : tous les mois vérifiés ; un mois lu deux fois garde sa seule dernière lecture (sans
     * mélange des deux), et au plus [MosqueTimetable.MAX_DAYS] jours, les premiers.
     */
    fun build(name: String?, place: Place): MosqueTimetable = MosqueTimetable(
        name = name?.trim()?.takeIf { it.isNotEmpty() },
        latitude = place.latitude,
        longitude = place.longitude,
        days = pages.associateBy { it.month }.values
            .flatMap { p -> p.days.mapNotNull { (d, t) -> if (d <= p.month.lengthOfMonth()) p.month.atDay(d) to t else null } }
            .sortedBy { it.first }.take(MosqueTimetable.MAX_DAYS).toMap(),
    )

    companion object {
        /** Les mois lus sur une page (deux pour une affiche à cheval sur deux mois), vides écartés. */
        internal fun scan(boxes: List<TextBox>, month: YearMonth, place: Place, settings: SeliSettings): List<MonthPage> =
            TimetableReader.readAll(boxes, month, place, settings.calc).withIndex()
                .filter { it.value.days.isNotEmpty() }
                .map { (i, scan) -> MonthPage(boxes, scan.month, scan.days, scan.doubtful, part = i) }

        /**
         * Mois d'une page : celui écrit sur la page, dans l'année qui va de deux mois en arrière à dix mois en avant ;
         * sinon le mois qui suit la page d'avant ; sinon le mois en cours. Toujours modifiable par l'utilisateur.
         */
        internal fun guessMonth(hint: Month?, previous: YearMonth?, today: LocalDate): YearMonth {
            val now = YearMonth.from(today)
            if (hint != null) {
                val after = previous ?: now.minusMonths(2)
                var candidate = YearMonth.of(after.year, hint)
                if (candidate.isBefore(after)) candidate = candidate.plusYears(1)
                return candidate
            }
            return previous?.plusMonths(1) ?: now
        }
    }
}
