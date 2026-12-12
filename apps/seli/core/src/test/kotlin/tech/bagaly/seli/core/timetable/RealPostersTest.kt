package tech.bagaly.seli.core.timetable

import org.junit.jupiter.api.Test
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Vraies photos d'un calendrier de mosquée (12/12) : calendrier 2027 de l'ACMDS (Niort), photographié au téléphone par
 * Daouda, lu par ML Kit sur l'émulateur de téléphone (`PageReader`, un morceau par mot). Les photos ne sont pas gardées
 * dans le dépôt, seulement les morceaux lus (fichiers `.tsv` de `affiches/niort-acmds-2027` : texte, gauche, haut, droite, bas) et
 * les heures de l'affiche recopiées à la main (`heures-2027-MM.txt` : jour, Icha, Maghrib, Asr, Dohr, Chourouq, Fajr,
 * dans l'ordre de l'affiche), vérifiées contre la lecture de ML Kit.
 */
class RealPostersTest {

    private val niort = Place(46.3237, -0.4588, ZoneId.of("Europe/Paris"), "Niort", "FR")

    private fun boxes(name: String): List<TextBox> =
        javaClass.getResource("/affiches/niort-acmds-2027/$name.tsv")!!.readText().lines().filter { it.isNotBlank() }.map { l ->
            val p = l.split('\t')
            TextBox(p[0], p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt())
        }

    private fun truth(month: YearMonth): Map<Int, Map<PrayerKind, LocalTime>> {
        val order = listOf(PrayerKind.ISHA, PrayerKind.MAGHRIB, PrayerKind.ASR, PrayerKind.DHUHR, PrayerKind.SUNRISE, PrayerKind.FAJR)
        return javaClass.getResource("/affiches/niort-acmds-2027/heures-%d-%02d.txt".format(month.year, month.monthValue))!!.readText()
            .lines().filter { it.isNotBlank() }.associate { l ->
                val p = l.split(' ')
                p[0].toInt() to order.withIndex().associate { (i, k) -> k to p[i + 1].split('h').let { (h, m) -> LocalTime.of(h.toInt(), m.toInt()) } }
            }
    }

    /** Ce que l'utilisateur obtient : chaque case lue est juste ou à vérifier ; renvoie (justes, à vérifier, mois lus). */
    private fun check(name: String, month: YearMonth, calc: CalcSettings): Triple<Int, Int, List<YearMonth>> {
        val scans = TimetableReader.readAll(boxes(name), month, niort, calc)
        val expected = truth(month)
        var right = 0
        for (scan in scans) for ((d, t) in scan.days) for ((k, v) in t) {
            val want = if (scan.month == month) expected[d]?.get(k) else null
            if (want == v) right++ else assertTrue((d to k) in scan.doubtful, "$name, ${scan.month}-$d $k lu $v, attendu $want, sans doute")
        }
        return Triple(right, scans.sumOf { it.doubtful.size }, scans.map { it.month })
    }

    private val calcs = listOf("MWL" to CalcSettings(method = Method.MWL), "France 12°" to CalcSettings(method = Method.MF12))

    @Test
    fun `photos nettes d'un mois - toutes les cases lues par ML Kit sont justes, aucune a verifier`() {
        // Cases attendues : toutes, moins celles que ML Kit n'a pas lues sur la photo (reflet, flou : 17h55 du 22 janvier
        // sur la page entière, 21h00 et 21h09 en avril, huit Maghrib et deux Chourouq en juin).
        for ((name, month, cells) in listOf(
            Triple("janvier", YearMonth.of(2027, 1), 186), Triple("janvier-page-entiere", YearMonth.of(2027, 1), 185),
            Triple("fevrier", YearMonth.of(2027, 2), 168), Triple("avril", YearMonth.of(2027, 4), 178), Triple("juin", YearMonth.of(2027, 6), 170),
        )) {
            assertEquals(month.month, TimetableReader.monthHint(boxes(name)), "$name : mois écrit en titre")
            for ((c, calc) in calcs) {
                val (right, doubts, months) = check(name, month, calc)
                assertEquals(listOf(month), months, "$name ($c)")
                assertEquals(cells, right, "$name ($c) : cases justes")
                assertEquals(0, doubts, "$name ($c) : cases à vérifier")
            }
        }
    }

    @Test
    fun `photo coupee, trois colonnes seulement - rien lu plutot que deviner`() {
        for (name in listOf("janvier-cote-gauche", "janvier-cote-droit")) for ((c, calc) in calcs) {
            assertEquals(Triple(0, 0, emptyList<YearMonth>()), check(name, YearMonth.of(2027, 1), calc), "$name ($c)")
        }
    }
}
