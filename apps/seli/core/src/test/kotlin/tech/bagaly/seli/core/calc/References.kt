package tech.bagaly.seli.core.calc

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.geo.Place
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * Lecture des tables de référence de `src/test/resources/reference/`, récupérées par
 * `tools/seli/fetch_references.py` (sources citées dans chaque fichier et dans ce script).
 */
object References {
    private val json = Json { ignoreUnknownKeys = true }

    fun read(name: String): JsonObject {
        val text = References::class.java.getResource("/reference/$name")!!.readText()
        return json.parseToJsonElement(text).jsonObject
    }

    val aladhan: JsonObject by lazy { read("aladhan-2026.json") }

    fun aladhanCity(city: String): Place {
        val c = aladhan["cities"]!!.jsonObject[city]!!.jsonObject
        return Place(
            c.double("latitude"), c.double("longitude"), ZoneId.of(c.string("timezone")), city,
        )
    }

    /** Entrées Aladhan : ville, date, méthode, madhab, six horaires « HH:mm ». */
    data class Entry(
        val city: String,
        val date: LocalDate,
        val method: Method,
        val asr: AsrSchool,
        val times: Map<PrayerKind, LocalTime>,
        val url: String,
    )

    fun aladhanEntries(): List<Entry> = aladhan["timings"]!!.jsonArray.map { e ->
        val o = e.jsonObject
        Entry(
            city = o.string("city"),
            date = LocalDate.parse(o.string("date")),
            method = Method.fromId(o.string("method"))!!,
            asr = if (o.string("madhab") == "hanafi") AsrSchool.HANAFI else AsrSchool.STANDARD,
            times = PrayerKind.entries.associateWith { LocalTime.parse(o.string(it.jsonKey)) },
            url = o.string("url"),
        )
    }

    /** Fichiers officiels repris d'Adhan (Shared/Times, licence MIT). */
    data class Fixture(
        val place: Place,
        val method: Method,
        val asr: AsrSchool,
        val source: String,
        val days: List<Pair<LocalDate, Map<PrayerKind, LocalTime>>>,
    )

    private val twelveHour = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun fixture(name: String): Fixture {
        val root = read(name)
        val p = root["params"]!!.jsonObject
        val method = when (val m = p.string("method")) {
            "UmmAlQura" -> Method.UMM_AL_QURA
            "MoonsightingCommittee" -> Method.MOONSIGHTING
            "Turkey" -> Method.TURKEY
            "Qatar" -> Method.QATAR
            "Dubai" -> Method.DUBAI
            "Kuwait" -> Method.KUWAIT
            "Singapore" -> Method.SINGAPORE
            else -> error("méthode inconnue : $m")
        }
        val days = root["times"]!!.jsonArray.map { d ->
            val o = d.jsonObject
            LocalDate.parse(o.string("date")) to PrayerKind.entries.associateWith {
                LocalTime.parse(o.string(it.jsonKey).uppercase(Locale.US), twelveHour)
            }
        }
        return Fixture(
            place = Place(p.double("latitude"), p.double("longitude"), ZoneId.of(p.string("timezone"))),
            method = method,
            asr = if (p.string("madhab") == "Hanafi") AsrSchool.HANAFI else AsrSchool.STANDARD,
            source = root["source"]!!.let { src ->
                if (src is kotlinx.serialization.json.JsonArray) src.first().jsonPrimitive.content
                else src.jsonPrimitive.content
            },
            days = days,
        )
    }

    /** Écart en minutes entre deux heures de la journée, en tenant compte du passage de minuit. */
    fun minutesApart(a: LocalTime, b: LocalTime): Int {
        val d = abs(a.toSecondOfDay() - b.toSecondOfDay()) / 60
        return min(d, 24 * 60 - d)
    }

    private val PrayerKind.jsonKey get() = name.lowercase(Locale.ROOT)
    private fun JsonObject.string(key: String) = this[key]!!.jsonPrimitive.content
    private fun JsonObject.double(key: String) = this[key]!!.jsonPrimitive.content.toDouble()
}
