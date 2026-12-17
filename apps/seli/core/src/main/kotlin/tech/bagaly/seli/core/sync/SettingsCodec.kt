package tech.bagaly.seli.core.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.AsrSchool
import tech.bagaly.seli.core.calc.CalcSettings
import tech.bagaly.seli.core.calc.HighLatitudeMode
import tech.bagaly.seli.core.calc.Method
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.hijri.HijriCalendar
import tech.bagaly.seli.core.iqama.Iqama
import tech.bagaly.seli.core.jumuah.Jumuah
import tech.bagaly.seli.core.jumuah.JumuahTime
import tech.bagaly.seli.core.mosque.MosqueDay
import tech.bagaly.seli.core.mosque.MosqueEntry
import tech.bagaly.seli.core.settings.LocationMode
import tech.bagaly.seli.core.settings.RamadanMode
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.SpecialDaysSetting
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Échange des réglages entre la montre et l'appli compagnon (décision du 12/12) : la montre garde les réglages et
 * publie leur état ([encode]) ; le téléphone envoie seulement ce qui change ([patch]), que la montre applique
 * ([applyPatch]). Un champ inconnu ou illisible est ignoré : une version plus récente de l'une des deux applis ne
 * casse jamais l'autre.
 *
 * Ce qui reste propre à la montre n'est pas échangé : question de la veille déjà répondue, débuts de mois observés,
 * dernière lecture de la position, fuseau gardé. Le calendrier de la mosquée passe à part (gros), son résumé suffit.
 */
object SettingsCodec {
    /** Version du format, à augmenter seulement si un champ change de sens (jamais pour un ajout). */
    const val VERSION = 1

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(s: SeliSettings): String = JsonObject(fields(s)).toString()

    /** Réglages lus du texte publié par la montre ; null si le texte est illisible. */
    fun decode(text: String): SeliSettings? {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        return applyPatch(SeliSettings(), JsonObject(obj))
    }

    /** Les champs de [after] qui diffèrent de [before], prêts à envoyer à la montre (« {} » : rien à envoyer). */
    fun patch(before: SeliSettings, after: SeliSettings): String {
        val a = fields(before)
        return JsonObject(fields(after).filter { (k, v) -> a[k] != v }).toString()
    }

    /**
     * Champs de [text] que la montre ne prendrait pas : inconnus, ou de valeur illisible (méthode, prière ou fuseau
     * d'une version plus récente, lieu invalide). La montre refuse alors tout l'envoi : appliquer le reste (ajustements
     * calculés pour une méthode qu'elle ignore) donnerait des heures fausses en silence (revue du 12/12, 3e tour).
     * Null si le texte est illisible.
     */
    fun rejectedKeys(text: String): Set<String>? {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val bad = HashSet(obj.keys - fields(SeliSettings()).keys)
        applyPatch(SeliSettings(), obj, bad)
        return bad
    }

    /** [current] avec les champs présents dans [text] ; [current] tel quel si le texte est illisible. */
    fun applyPatch(current: SeliSettings, text: String): SeliSettings {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return current
        return applyPatch(current, obj)
    }

    private fun fields(s: SeliSettings): Map<String, JsonElement> = buildMap {
        put("v", JsonPrimitive(VERSION))
        put("onboarding_done", JsonPrimitive(s.onboardingDone))
        put("location_mode", JsonPrimitive(s.locationMode.name))
        put("place", s.place?.let { p ->
            JsonObject(buildMap {
                put("lat", JsonPrimitive(p.latitude)); put("lon", JsonPrimitive(p.longitude)); put("zone", JsonPrimitive(p.zoneId.id))
                p.name?.let { put("name", JsonPrimitive(it)) }; p.countryCode?.let { put("country", JsonPrimitive(it)) }
            })
        } ?: JsonNull)
        put("method_confirmed", JsonPrimitive(s.methodConfirmed))
        put("method", JsonPrimitive(s.calc.method.id))
        put("asr", JsonPrimitive(s.calc.asr.name))
        put("high_latitude", JsonPrimitive(s.calc.highLatitude.name))
        put("adjustments", JsonObject(s.calc.adjustments.filterValues { it != 0 }.toSortedMap().map { (k, v) -> k.name to JsonPrimitive(v) }.toMap()))
        put("custom_fajr_angle", JsonPrimitive(s.calc.customFajrAngle))
        put("custom_isha_angle", JsonPrimitive(s.calc.customIshaAngle))
        put("fajr_before_sunrise", s.calc.fajrBeforeSunrise?.let(::JsonPrimitive) ?: JsonNull)
        put("isha_after_maghrib", s.calc.ishaAfterMaghrib?.let(::JsonPrimitive) ?: JsonNull)
        put("hijri_offset", JsonPrimitive(s.hijriOffset))
        put("arafat_follows_mecca", JsonPrimitive(s.arafatFollowsMecca))
        put("ramadan_mode", JsonPrimitive(s.ramadanMode.name))
        put("imsak_minutes", JsonPrimitive(s.imsakMinutes))
        put("special_days", JsonPrimitive(s.specialDays.name))
        put("monday_thursday_fast", JsonPrimitive(s.mondayThursdayFast))
        put("reminders_enabled", JsonPrimitive(s.remindersEnabled))
        put("reminder_kinds", JsonArray(PrayerKind.entries.filter { it in s.reminderKinds }.map { JsonPrimitive(it.name) }))
        put("imsak_reminder", JsonPrimitive(s.imsakReminder))
        put("strong_vibration", JsonPrimitive(s.strongVibration))
        put("reminder_advance", JsonPrimitive(s.reminderAdvance))
        put("adhan_sound", JsonPrimitive(s.adhanSound))
        put("iqama", JsonObject(s.iqama.filterValues { it != 0 }.toSortedMap().map { (k, v) -> k.name to JsonPrimitive(v) }.toMap()))
        put("eve_question", JsonPrimitive(s.eveQuestion))
        put("jumuah", s.jumuah?.let { j ->
            JsonObject(mapOf("time" to JsonPrimitive(j.time.toString()), "lat" to JsonPrimitive(j.latitude), "lon" to JsonPrimitive(j.longitude)))
        } ?: JsonNull)
        put("jumuah_advance", JsonPrimitive(s.jumuahAdvance))
        put("mosque_kept", s.mosqueKept?.let { JsonPrimitive(encodeKept(it)) } ?: JsonNull)
        put("mosque_remind_on", s.mosqueRemindOn?.let { JsonPrimitive(it.toString()) } ?: JsonNull)
    }

    /** Applique les champs lisibles de [o] ; les champs présents mais illisibles vont dans [bad]. */
    private fun applyPatch(current: SeliSettings, o: JsonObject, bad: MutableSet<String> = HashSet()): SeliSettings {
        var s = current
        var c = s.calc
        /** [v] lu pour le champ [k] ; noté illisible s'il est présent sans valeur lue (null admis si [nullable]). */
        fun <T> ok(k: String, v: T?, nullable: Boolean = false): T? {
            if (k in o && v == null && !(nullable && o[k] is JsonNull)) bad += k
            return v
        }
        fun prim(k: String): JsonPrimitive? = (o[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }
        fun bool(k: String) = ok(k, prim(k)?.booleanOrNull)
        fun int(k: String, nullable: Boolean = false) = ok(k, prim(k)?.intOrNull, nullable)
        // « NaN » ou « Infinity » écrits en texte passeraient les bornes (coerceIn garde NaN) : écartés (revue du 12/12).
        fun dbl(k: String) = ok(k, prim(k)?.doubleOrNull?.takeIf { it.isFinite() })
        fun str(k: String) = prim(k)?.takeIf { it.isString }?.content
        fun has(k: String) = k in o
        bool("onboarding_done")?.let { s = s.copy(onboardingDone = it) }
        ok("location_mode", enumOf<LocationMode>(str("location_mode")))?.let { s = s.copy(locationMode = it) }
        if (has("place")) s = s.copy(place = ok("place", (o["place"] as? JsonObject)?.let(::placeOf), nullable = true) ?: if (o["place"] is JsonNull) null else s.place)
        bool("method_confirmed")?.let { s = s.copy(methodConfirmed = it) }
        ok("method", Method.fromId(str("method")))?.let { c = c.copy(method = it) }
        ok("asr", enumOf<AsrSchool>(str("asr")))?.let { c = c.copy(asr = it) }
        ok("high_latitude", enumOf<HighLatitudeMode>(str("high_latitude")))?.let { c = c.copy(highLatitude = it) }
        // Une valeur illisible fait ignorer toute la table (elle remettait cet ajustement à 0, revue du 12/12).
        if (has("adjustments") && o["adjustments"] !is JsonObject) bad += "adjustments"
        (o["adjustments"] as? JsonObject)?.let { adj ->
            val read = adj.mapNotNull { (k, v) ->
                val kind = enumOf<PrayerKind>(k) ?: run { bad += "adjustments"; return@mapNotNull null }
                kind to (v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull
            }
            if (read.all { it.second != null }) c = c.copy(adjustments = read.mapNotNull { (kind, m) ->
                m!!.coerceIn(CalcSettings.MIN_ADJUSTMENT, CalcSettings.MAX_ADJUSTMENT).takeIf { it != 0 }?.let { kind to it }
            }.toMap()) else bad += "adjustments"
        }
        dbl("custom_fajr_angle")?.let { c = c.copy(customFajrAngle = it.coerceIn(CalcSettings.CUSTOM_ANGLE_RANGE)) }
        dbl("custom_isha_angle")?.let { c = c.copy(customIshaAngle = it.coerceIn(CalcSettings.CUSTOM_ANGLE_RANGE)) }
        // null efface l'intervalle ; une valeur illisible ne change rien (elle l'effaçait, revue du 12/12).
        if (o["fajr_before_sunrise"] is JsonNull) c = c.copy(fajrBeforeSunrise = null)
        int("fajr_before_sunrise", nullable = true)?.let { c = c.copy(fajrBeforeSunrise = it.coerceIn(CalcSettings.INTERVAL_RANGE)) }
        if (o["isha_after_maghrib"] is JsonNull) c = c.copy(ishaAfterMaghrib = null)
        int("isha_after_maghrib", nullable = true)?.let { c = c.copy(ishaAfterMaghrib = it.coerceIn(CalcSettings.INTERVAL_RANGE)) }
        s = s.copy(calc = c)
        int("hijri_offset")?.let { s = s.copy(hijriOffset = it.coerceIn(HijriCalendar.OFFSET_RANGE)) }
        bool("arafat_follows_mecca")?.let { s = s.copy(arafatFollowsMecca = it) }
        ok("ramadan_mode", enumOf<RamadanMode>(str("ramadan_mode")))?.let { s = s.copy(ramadanMode = it) }
        int("imsak_minutes")?.let { s = s.copy(imsakMinutes = it.coerceIn(SeliSettings.IMSAK_RANGE)) }
        ok("special_days", enumOf<SpecialDaysSetting>(str("special_days")))?.let { s = s.copy(specialDays = it) }
        bool("monday_thursday_fast")?.let { s = s.copy(mondayThursdayFast = it) }
        bool("reminders_enabled")?.let { s = s.copy(remindersEnabled = it) }
        if (has("reminder_kinds") && o["reminder_kinds"] !is JsonArray) bad += "reminder_kinds"
        (o["reminder_kinds"] as? JsonArray)?.let { arr ->
            val kinds = arr.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.let { n -> enumOf<PrayerKind>(n) } }
            if (null in kinds) bad += "reminder_kinds"
            s = s.copy(reminderKinds = kinds.filterNotNull().toSet())
        }
        bool("imsak_reminder")?.let { s = s.copy(imsakReminder = it) }
        bool("strong_vibration")?.let { s = s.copy(strongVibration = it) }
        ok("reminder_advance", int("reminder_advance")?.takeIf { it in SeliSettings.REMINDER_ADVANCES })?.let { s = s.copy(reminderAdvance = it) }
        bool("adhan_sound")?.let { s = s.copy(adhanSound = it) }
        if (has("iqama")) ok("iqama", (o["iqama"] as? JsonObject)?.let(::iqamaOf))?.let { s = s.copy(iqama = it) }
        bool("eve_question")?.let { s = s.copy(eveQuestion = it) }
        if (has("jumuah")) s = s.copy(jumuah = ok("jumuah", (o["jumuah"] as? JsonObject)?.let(::jumuahOf), nullable = true) ?: if (o["jumuah"] is JsonNull) null else s.jumuah)
        ok("jumuah_advance", int("jumuah_advance")?.takeIf { it in Jumuah.ADVANCES })?.let { s = s.copy(jumuahAdvance = it) }
        if (has("mosque_kept")) s = s.copy(mosqueKept = ok("mosque_kept", str("mosque_kept")?.let(::decodeKept), nullable = true) ?: if (o["mosque_kept"] is JsonNull) null else s.mosqueKept)
        if (has("mosque_remind_on")) {
            val on = str("mosque_remind_on")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            s = s.copy(mosqueRemindOn = ok("mosque_remind_on", on, nullable = true) ?: if (o["mosque_remind_on"] is JsonNull) null else s.mosqueRemindOn)
        }
        return s
    }

    /** Délais de l'iqama ; null si une seule valeur est illisible : toute la table est alors ignorée. */
    private fun iqamaOf(o: JsonObject): Map<PrayerKind, Int>? {
        val read = o.map { (k, v) ->
            val kind = enumOf<PrayerKind>(k)?.takeIf { it in Iqama.KINDS } ?: return null
            kind to ((v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull ?: return null).coerceIn(Iqama.RANGE)
        }
        return read.toMap().filterValues { it != 0 }
    }

    private fun placeOf(o: JsonObject): Place? {
        val lat = coordinate(o["lat"], 90.0) ?: return null
        val lon = coordinate(o["lon"], 180.0) ?: return null
        val zone = (o["zone"] as? JsonPrimitive)?.content?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: return null
        val name = (o["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(MAX_NAME)
        val country = (o["country"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(3)
        return runCatching { Place(lat, lon, zone, name, country) }.getOrNull()
    }

    private fun jumuahOf(o: JsonObject): JumuahTime? {
        val time = (o["time"] as? JsonPrimitive)?.content?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
        val lat = coordinate(o["lat"], 90.0) ?: return null
        val lon = coordinate(o["lon"], 180.0) ?: return null
        return JumuahTime(time, lat, lon)
    }

    /**
     * Journée gardée, en un texte (échange et DataStore) : « 2026-12-16|46.3237|-0.4588|FAJR=07:02;SUNRISE=08:41;… ».
     */
    fun encodeKept(e: MosqueEntry): String = listOf(
        e.day.date, e.latitude, e.longitude,
        PrayerKind.entries.mapNotNull { k -> e.day.times[k]?.let { "${k.name}=$it" } }.joinToString(";"),
    ).joinToString("|")

    /** Null si le texte est illisible ou incomplet (il manque une prière). */
    fun decodeKept(text: String): MosqueEntry? = runCatching {
        val (date, lat, lon, times) = text.split("|").also { require(it.size == 4) }
        val read = times.split(";").associate { entry ->
            val (k, t) = entry.split("=")
            PrayerKind.valueOf(k) to LocalTime.parse(t)
        }
        require(read.size == PrayerKind.entries.size)
        MosqueEntry(
            MosqueDay(LocalDate.parse(date), read),
            lat.toDouble().also { require(it in -90.0..90.0) },
            lon.toDouble().also { require(it in -180.0..180.0) },
        )
    }.getOrNull()

    /** Latitude ou longitude lisible, finie et dans ses bornes ; null sinon. */
    private fun coordinate(e: JsonElement?, max: Double): Double? =
        (e as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull?.takeIf { it.isFinite() && it in -max..max }

    /** Longueur maximale d'un nom de lieu reçu. */
    private const val MAX_NAME = 100


    private inline fun <reified E : Enum<E>> enumOf(name: String?): E? = enumValues<E>().firstOrNull { it.name == name }
}
