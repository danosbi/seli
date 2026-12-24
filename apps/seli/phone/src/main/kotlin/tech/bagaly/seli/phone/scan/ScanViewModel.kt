package tech.bagaly.seli.phone.scan

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.debounce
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
    /** Imsak de l'affiche, en minutes avant le Fajr ([tech.bagaly.seli.core.timetable.TimetableScan.imsak]). */
    val imsak: Int? = null,
    /** Iqamas sûres de l'affiche ([tech.bagaly.seli.core.timetable.TimetableScan.iqamas]). */
    val iqamas: Map<Int, Map<PrayerKind, LocalTime>> = emptyMap(),
)

/**
 * Import du calendrier de la mosquée (décision du 12/12) : lecture des pages, vérification mois par mois par
 * l'utilisateur, puis calendrier prêt à envoyer à la montre. Rien n'est inventé : une case illisible reste vide.
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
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

    /**
     * Pages lues gardées dans un fichier privé (non sauvegardé) : Android peut arrêter l'appli pendant que l'appareil
     * photo est ouvert, et des mois vérifiés ne doivent pas se perdre (revue du 12/12).
     */
    // Écrit d'un bloc (fichier temporaire puis renommage) : une appli tuée pendant l'écriture ne laisse pas un mois
    // vérifié à moitié (3e tour).
    private val saved = android.util.AtomicFile(java.io.File(app.noBackupFilesDir, "calendrier-en-cours.txt"))

    /** Nom de la mosquée du calendrier envoyé, pour le dire après l'envoi (gardé en tournant l'écran). */
    var sentName by mutableStateOf<String?>(null)
        private set

    private var restoring = true
    @Volatile private var unreadable = false
    @Volatile private var lastSaved: Pair<List<MonthPage>, Place?>? = null

    init {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    saved.readFully().toString(Charsets.UTF_8)
                } catch (e: java.io.FileNotFoundException) {
                    null
                } catch (e: java.io.IOException) {
                    unreadable = true
                    null
                }
            }
            val restored = text?.let { runCatching { PagesFile.read(it) }.getOrNull() }.orEmpty()
            val restoredPlace = text?.let(PagesFile::place)
            // Pages gardées avec leur lieu : lues pour un autre lieu, elles sont oubliées (heures comparées au calcul
            // de ce lieu, 4e tour). Une page lue pendant la restauration s'y ajoute (3e tour).
            // Pages gardées pour une autre ville que celle de la montre : c'est la ville choisie pour ce calendrier
            // (13/12), elles restent.
            if (restored.isNotEmpty() && restoredPlace != null && (pages.isEmpty() || place == restoredPlace)) {
                place = restoredPlace
                pages = restored + pages
            }
            restoring = false
            snapshotFlow { pages to place }.debounce(300).collect { (list, at) ->
                withContext(Dispatchers.IO) { save(list, at) }
            }
        }
    }

    /** Modèle effacé (protégé par le verrou) : une écriture différée en retard ne remet pas un état plus ancien (6e tour). */
    private var closed = false

    @Synchronized
    private fun save(list: List<MonthPage>, at: Place?) {
        if (closed) return
        if (lastSaved == (list to at)) return
        // Fichier illisible pour l'instant (erreur passagère) : pas effacé tant qu'il n'y a rien à écrire.
        if (list.isEmpty() && unreadable) return
        runCatching {
            if (list.isEmpty()) saved.delete() else {
                val out = saved.startWrite()
                try {
                    out.write(PagesFile.write(list, at).toByteArray())
                    saved.finishWrite(out)
                    unreadable = false
                } catch (e: Exception) {
                    saved.failWrite(out)
                    return
                }
            }
            lastSaved = list to at
        }
    }

    /** Appli quittée moins de 300 ms après un changement : écrit tout de suite (5e tour). */
    override fun onCleared() {
        synchronized(this) {
            if (!restoring) save(pages, place)
            closed = true
        }
    }

    /**
     * Calendrier pris par la montre : les pages sont effacées, le nom gardé pour le message. Pages changées pendant
     * l'attente (page ajoutée, case corrigée) : gardées, elles n'ont pas été envoyées (4e tour).
     */
    fun sent(name: String, snapshot: List<MonthPage>) {
        sentName = name
        if (pages === snapshot) {
            reset()
            // Calendrier suivant : la ville de la montre par défaut (la carte « Sur la montre » dit déjà la ville
            // envoyée, essai du 13/12 sur le téléphone de Daouda).
            chosen = null
        }
    }

    /** Lit un fichier ou une photo et ajoute ses mois. */
    fun add(uri: Uri, settings: SeliSettings, today: LocalDate) {
        val place = settings.place ?: run {
            forgetPhoto(uri)
            return
        }
        reading = true
        viewModelScope.launch {
            val read = try {
                PageReader.read(getApplication(), uri)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: PageReader.Unsupported) {
                // Photo vide (appli Appareil photo qui n'a rien écrit) : pas un « type de fichier non lu ».
                message = (if (uri.authority == getApplication<android.app.Application>().packageName + ".photos") R.string.scan_photo_failed else R.string.scan_unsupported) to 0
                reading = false
                forgetPhoto(uri)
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
            // Lieu changé pendant la lecture : heures comparées au mauvais calcul, rien n'est gardé.
            if (this@ScanViewModel.place != null && this@ScanViewModel.place != place) {
                reading = false
                return@launch
            }
            val added = withContext(Dispatchers.Default) {
                read.flatMap { boxes ->
                    val month = guessMonth(TimetableReader.monthHint(boxes), last, today)
                    val found = scan(boxes, month, place, settings)
                    if (found.isEmpty()) skipped++ else last = found.last().month
                    found
                }
            }
            if (added.isNotEmpty()) {
                sentName = null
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
            // Mois choisi par l'utilisateur : le lecteur n'essaie pas les mois voisins.
            val read = withContext(Dispatchers.Default) { scan(page.boxes, month.minusMonths(page.part.toLong()), place, settings, nearby = false) }
            // Page retrouvée par identité : la liste a pu changer pendant la relecture (revue du 12/12).
            val at = pages.indexOfFirst { it === page }
            if (at < 0) return@launch
            val list = pages.toMutableList()
            if (read.firstOrNull { it.part == page.part }?.month != month) {
                list[at] = page.copy(
                    month = month,
                    days = page.days.filterKeys { it <= month.lengthOfMonth() },
                    iqamas = page.iqamas.filterKeys { it <= month.lengthOfMonth() },
                    verified = false,
                )
            } else {
                // Les autres mois de la même affiche sont relus avec elle : corriger janvier en février recale aussi
                // la seconde partie (revue du 12/12).
                // Les sœurs se suivent, de la même lecture, parties croissantes (la même photo lue deux fois n'en
                // fait pas partie, 4e tour).
                var lo = at
                while (lo > 0 && list[lo - 1].boxes == page.boxes && list[lo - 1].part < list[lo].part) lo--
                var hi = at
                while (hi < list.lastIndex && list[hi + 1].boxes == page.boxes && list[hi + 1].part > list[hi].part) hi++
                val same = (lo..hi).toList()
                val first = same.first()
                same.reversed().forEach { list.removeAt(it) }
                list.addAll(first, read)
                // Page affichée : la page relue si c'était une sœur, sinon la même page, décalée si besoin (3e tour).
                current = when {
                    current in same -> first + read.indexOfFirst { it.part == page.part }
                    current > first -> current + read.size - same.size
                    else -> current
                }.coerceIn(0, maxOf(0, list.lastIndex))
            }
            pages = list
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
    var place by mutableStateOf<Place?>(null)
        private set

    /** Ville choisie pour le calendrier à la place de celle de la montre (décision de Daouda du 13/12), null sinon. */
    var chosen by mutableStateOf<Place?>(null)
        private set

    /**
     * Ville du calendrier : celle des pages déjà lues, sinon la ville choisie, sinon [watchPlace] (la ville réglée sur
     * la montre). Les pages lues gardent leur ville, même si la montre change de lieu entre-temps.
     */
    fun cityFor(watchPlace: Place): Place = place?.takeIf { pages.isNotEmpty() } ?: chosen ?: watchPlace

    /** Autre ville pour le calendrier : les mois lus sont effacés (heures vérifiées avec le calcul de la ville). */
    fun choose(city: Place) {
        reset()
        chosen = city
    }

    fun forgetCancelledPhoto(uri: Uri) = forgetPhoto(uri)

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

    /** Imsak des affiches lues (14/12) : le plus fréquent, null si aucune n'en donne un sûr. */
    val imsak: Int? get() = pages.mapNotNull { it.imsak }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    /**
     * Le calendrier à envoyer : tous les mois vérifiés ; un jour lu deux fois garde sa dernière lecture (l'affiche du
     * Ramadan ne retire pas le reste de mars lu sur l'affiche de mars, revue du 12/12), et au plus
     * [MosqueTimetable.MAX_DAYS] jours, les premiers.
     */
    fun build(name: String?, place: Place): MosqueTimetable = MosqueTimetable(
        name = name?.trim()?.takeIf { it.isNotEmpty() },
        latitude = place.latitude,
        longitude = place.longitude,
        days = days(pages),
        iqamas = iqamas(pages),
    )

    companion object {
        /** Jours des pages, la dernière lecture d'un jour l'emportant ; au plus [MosqueTimetable.MAX_DAYS], les premiers. */
        internal fun days(pages: List<MonthPage>): Map<LocalDate, Map<PrayerKind, LocalTime>> =
            pageOfEachDay(pages).mapValues { (date, page) -> page.days.getValue(date.dayOfMonth) }

        /** Iqamas des mêmes affiches que [days] : l'adhan d'une affiche n'est jamais mêlé à l'iqama d'une autre. */
        internal fun iqamas(pages: List<MonthPage>): Map<LocalDate, Map<PrayerKind, LocalTime>> =
            pageOfEachDay(pages).mapNotNull { (date, page) -> page.iqamas[date.dayOfMonth]?.let { date to it } }.toMap()

        private fun pageOfEachDay(pages: List<MonthPage>): Map<LocalDate, MonthPage> {
            // Jour lu sur plusieurs affiches : la dernière lecture complète (cinq prières) ; un jour incomplet sur la
            // seconde affiche ne remplace pas un jour complet de la première (3e tour). Pas de mélange de deux
            // affiches dans un même jour, ni de case vidée exprès remplie par l'autre affiche (4e tour).
            val reads = java.util.TreeMap<LocalDate, MutableList<MonthPage>>()
            for (page in pages) for (day in page.days.keys) {
                if (day in 1..page.month.lengthOfMonth()) reads.getOrPut(page.month.atDay(day)) { mutableListOf() } += page
            }
            fun MonthPage.isComplete(date: LocalDate) = PrayerKind.entries.filter { it.isPrayer }.all { it in days.getValue(date.dayOfMonth) }
            return reads.entries.take(MosqueTimetable.MAX_DAYS)
                .associate { (date, list) -> date to (list.lastOrNull { it.isComplete(date) } ?: list.last()) }
        }

        /** Les mois lus sur une page (deux pour une affiche à cheval sur deux mois), vides écartés. */
        internal fun scan(boxes: List<TextBox>, month: YearMonth, place: Place, settings: SeliSettings, nearby: Boolean = true): List<MonthPage> =
            TimetableReader.readAll(boxes, month, place, settings.calc, nearby).withIndex()
                .filter { it.value.days.isNotEmpty() }
                .map { (i, scan) -> MonthPage(boxes, scan.month, scan.days, scan.doubtful, part = i, imsak = scan.imsak, iqamas = scan.iqamas) }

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

/** Forme enregistrée des pages en cours de vérification (une ligne par élément, champs séparés par des tabulations). */
internal object PagesFile {
    fun write(pages: List<MonthPage>, place: Place? = null): String = buildString {
        place?.let {
            append("L\t").append(it.latitude).append('\t').append(it.longitude).append('\t').append(it.zoneId.id)
            append('\t').append(it.name.orEmpty().replace('\t', ' ').replace('\n', ' ')).append('\t').append(it.countryCode.orEmpty()).append('\n')
        }
        for (p in pages) {
            append("P\t").append(p.month).append('\t').append(if (p.verified) 1 else 0).append('\t').append(p.part)
            p.imsak?.let { append('\t').append(it) }
            append('\n')
            for ((day, times) in p.days) append(dayLine("D", day, times))
            for ((day, times) in p.iqamas) append(dayLine("I", day, times))
            for ((d, k) in p.doubtful) append("Q\t").append(d).append('\t').append(k.ordinal).append('\n')
            for (b in p.boxes) {
                append("B\t").append(b.left).append('\t').append(b.top).append('\t').append(b.right).append('\t').append(b.bottom)
                append('\t').append(b.text.replace('\t', ' ').replace('\n', ' ')).append('\n')
            }
        }
    }

    private fun dayLine(letter: String, day: Int, times: Map<PrayerKind, LocalTime>): String =
        times.entries.joinToString("", prefix = "$letter\t$day", postfix = "\n") { (kind, time) -> "\t${kind.ordinal}=$time" }

    private fun timesOf(cells: List<String>): Map<PrayerKind, LocalTime> = cells.associate { cell ->
        val (kind, time) = cell.split('=')
        PrayerKind.entries[kind.toInt()] to LocalTime.parse(time)
    }

    /** Lieu des pages enregistrées ; null s'il manque ou ne se lit pas. */
    fun place(text: String): Place? = text.lineSequence().firstOrNull { it.startsWith("L\t") }?.split('\t')?.let { f ->
        runCatching {
            Place(f[1].toDouble(), f[2].toDouble(), java.time.ZoneId.of(f[3]), f.getOrNull(4)?.ifEmpty { null }, f.getOrNull(5)?.ifEmpty { null })
        }.getOrNull()
    }

    fun read(text: String): List<MonthPage> {
        val out = mutableListOf<MonthPage>()
        var page: MonthPage? = null
        val boxes = mutableListOf<TextBox>()
        fun flush() {
            page?.let { out += it.copy(boxes = boxes.toList()) }
            boxes.clear()
        }
        for (line in text.lines()) {
            val f = line.split('\t')
            when (f[0]) {
                "P" -> {
                    flush()
                    // Imsak en 5e champ, absent des fichiers d'avant le 14/12.
                    page = MonthPage(emptyList(), YearMonth.parse(f[1]), emptyMap(), emptySet(), f[2] == "1", f[3].toInt(), f.getOrNull(4)?.toIntOrNull())
                }
                "D" -> page = page?.let { p ->
                    // Jour hors du mois (fichier abîmé) : écarté, il ferait planter l'affichage à chaque lancement.
                    if (f[1].toInt() !in 1..p.month.lengthOfMonth()) return@let p
                    p.copy(days = p.days + (f[1].toInt() to timesOf(f.drop(2))))
                }
                "I" -> page = page?.let { p ->
                    if (f[1].toInt() !in 1..p.month.lengthOfMonth()) p else p.copy(iqamas = p.iqamas + (f[1].toInt() to timesOf(f.drop(2))))
                }
                "Q" -> page = page?.let { p -> if (f[1].toInt() !in 1..p.month.lengthOfMonth()) p else p.copy(doubtful = p.doubtful + (f[1].toInt() to PrayerKind.entries[f[2].toInt()])) }
                "B" -> boxes += TextBox(f[5], f[1].toInt(), f[2].toInt(), f[3].toInt(), f[4].toInt())
            }
        }
        flush()
        return out
    }
}
