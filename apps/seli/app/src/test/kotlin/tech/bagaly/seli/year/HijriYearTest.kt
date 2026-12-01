package tech.bagaly.seli.year

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import org.robolectric.RuntimeEnvironment
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tech.bagaly.seli.complication.CountdownService
import tech.bagaly.seli.complication.DecorService
import tech.bagaly.seli.complication.FollowingPrayerService
import tech.bagaly.seli.complication.HijriDateService
import tech.bagaly.seli.complication.NextPrayerService
import tech.bagaly.seli.complication.SeliComplicationService
import tech.bagaly.seli.complication.SpecialDayService
import tech.bagaly.seli.core.PrayerKind
import tech.bagaly.seli.core.calc.PrayerCalculator
import tech.bagaly.seli.core.day.SeliDay
import tech.bagaly.seli.core.day.SeliTimeline
import tech.bagaly.seli.core.geo.Place
import tech.bagaly.seli.core.settings.SeliSettings
import tech.bagaly.seli.core.special.Badge
import tech.bagaly.seli.core.special.SpecialDay
import tech.bagaly.seli.core.special.SpecialDaysSetting
import tech.bagaly.seli.tile.SeliTileService
import tech.bagaly.seli.ui.Labels
import tech.bagaly.seli.widget.SeliWidget
import tech.bagaly.seli.widget.WidgetContent
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate

/**
 * Toute l'année hégirienne 1448 (16 juin 2026 → 5 juin 2027), jour par jour, au Maghrib et à minuit (décision de
 * Daouda du 30/11) : à chaque instant, les timelines de 36 h de **toutes** les complications dans **tous** leurs
 * types déclarés, les créneaux de la tuile et les textes de la pastille (appli, cadran, complication courte) sont
 * construits (ainsi que les deux tailles du widget Wear OS 7), puis contrôlés comme le fait Wear OS (validation de la timeline et passage au format système : c'est
 * là que l'appli avait planté la veille d'un jour spécial).
 *
 * Paris, jours spéciaux « tous », jeûne du lundi et du jeudi activé : le plus de pastilles possible.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
abstract class HijriYearTest {

    private val paris = Place(48.8566, 2.3522, ZoneId.of("Europe/Paris"), "Paris", "FR")
    private val settings = SeliSettings(
        onboardingDone = true,
        methodConfirmed = true,
        place = paris,
        specialDays = SpecialDaysSetting.ALL,
        mondayThursdayFast = true,
    )

    private val services: List<Class<out SeliComplicationService>> = listOf(
        NextPrayerService::class.java,
        FollowingPrayerService::class.java,
        CountdownService::class.java,
        SpecialDayService::class.java,
        HijriDateService::class.java,
        DecorService::class.java,
    )

    private val device = DeviceParametersBuilders.DeviceParameters.Builder()
        .setScreenWidthDp(227).setScreenHeightDp(227).setScreenDensity(2f)
        .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
        .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
        .build()

    /** Types déclarés dans le manifeste (`SUPPORTED_TYPES`) pour un service de complication. */
    private fun supportedTypes(context: Context, service: Class<*>): List<ComplicationType> {
        val info = context.packageManager.getServiceInfo(ComponentName(context, service), PackageManager.GET_META_DATA)
        val declared = info.metaData.getString("android.support.wearable.complications.SUPPORTED_TYPES")!!
        return declared.split(",").map { ComplicationType.valueOf(it.trim()) }
    }

    /** Les deux contrôles de Wear OS avant d'envoyer une timeline (internes à la bibliothèque). */
    private val lookup = MethodHandles.publicLookup()
    private val validate = lookup.findVirtual(
        ComplicationDataTimeline::class.java, "validate\$watchface_complications_data_source", MethodType.methodType(Void.TYPE),
    )
    private val asWire = lookup.findVirtual(
        ComplicationDataTimeline::class.java, "asWireComplicationData\$watchface_complications_data_source",
        MethodType.methodType(Class.forName("android.support.wearable.complications.ComplicationData")),
    )

    private fun checkLikeWearOs(timeline: ComplicationDataTimeline) {
        validate.invoke(timeline)
        asWire.invoke(timeline)
    }

    private fun checkText(what: String, text: String) {
        assertTrue("$what : texte vide", text.isNotBlank())
        assertFalse("$what : « $text » contient un format non rempli", text.contains('%'))
    }

    @Test
    fun `le controle detecte la timeline qui faisait planter l'appli la veille d'un jour special`() {
        val text = androidx.wear.watchface.complications.data.PlainComplicationText.Builder("Achoura").build()
        val bad = ComplicationDataTimeline(
            NoDataComplicationData(),
            listOf(
                androidx.wear.watchface.complications.datasource.TimelineEntry(
                    androidx.wear.watchface.complications.datasource.TimeInterval(Instant.EPOCH, Instant.EPOCH.plusSeconds(60)),
                    androidx.wear.watchface.complications.data.LongTextComplicationData.Builder(text, text).build(),
                ),
            ),
        )
        val failure = runCatching { checkLikeWearOs(bad) }.exceptionOrNull()
        assertTrue("la validation aurait dû refuser cette timeline", failure is IllegalArgumentException)
    }

    @Test
    fun `annee 1448 - toutes les complications, la tuile et la pastille, au Maghrib et a minuit`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val labels = Labels(context)
        val complications = services.map { cls ->
            Robolectric.buildService(cls).create().get() to supportedTypes(context, cls)
        }
        val tile = Robolectric.buildService(SeliTileService::class.java).create().get()

        val first = LocalDate.from(HijrahDate.of(1448, 1, 1))
        val end = LocalDate.from(HijrahDate.of(1449, 1, 1))
        var days = 0
        var timelines = 0
        var tileLayouts = 0
        var widgets = 0
        val badges = mutableSetOf<Badge>()

        var date = first
        while (date.isBefore(end)) {
            val maghrib = PrayerCalculator.compute(date, paris, settings.calc)!![PrayerKind.MAGHRIB].instant
            val midnight = date.atStartOfDay(paris.zoneId).toInstant()
            for ((label, now) in listOf("minuit" to midnight, "Maghrib" to maghrib)) {
                val where = "$date $label"
                // La date hégirienne affichée change au Maghrib (et seulement au Maghrib).
                val snapshot = SeliDay.snapshot(now, settings)!!
                val expectedHijri = settings.hijriOf(if (now >= maghrib) date.plusDays(1) else date)
                assertEquals("$where : date hégirienne", expectedHijri, snapshot.hijri)

                for ((service, types) in complications) {
                    for (type in types) {
                        val timeline = service.timeline(type, now, settings)
                        checkLikeWearOs(timeline)
                        val all = listOf(timeline.defaultComplicationData) + timeline.timelineEntries.map { it.complicationData }
                        all.filter { it !is NoDataComplicationData }.forEach {
                            assertEquals("$where ${service.javaClass.simpleName} : type", type, it.type)
                        }
                        timelines++
                    }
                }

                for (segment in SeliTimeline.segments(now, settings)) {
                    val root = materialScope(context, device, false, ColorScheme()) {
                        with(tile) { day(segment.snapshot, labels) }
                    }
                    val bytes = LayoutElementBuilders.Layout.Builder().setRoot(root).build().toByteArray()
                    assertTrue("$where : tuile vide", bytes.isNotEmpty())
                    tileLayouts++

                    // Widget Wear OS 7 : petit (prochaine prière) et grand (la journée), au début du créneau.
                    val small = SeliWidget.content(context, settings, segment.start, small = true)
                    assertTrue("$where : petit widget", small is WidgetContent.Next)
                    small as WidgetContent.Next
                    checkText("${segment.start} petit widget", small.name + small.time)
                    val large = SeliWidget.content(context, settings, segment.start, small = false)
                    assertTrue("$where : grand widget", large is WidgetContent.Day)
                    large as WidgetContent.Day
                    checkText("${segment.start} grand widget, en-tête", large.header)
                    val cells = large.rows.flatten()
                    assertEquals("${segment.start} grand widget : cases", if (segment.snapshot.ramadan != null) 2 else 6, cells.size)
                    cells.forEach { checkText("${segment.start} grand widget, case", it.name + it.time) }
                    assertTrue("${segment.start} grand widget : une seule prochaine", cells.count { it.next } <= 1)
                    widgets++

                    segment.snapshot.badge?.let { b ->
                        badges += b
                        val w = "${segment.start} $b"
                        checkText("$w appli", labels.badge(b))
                        checkText("$w courte", labels.badge(b, short = true))
                        checkText("$w cadran", labels.badgeForFace(b))
                        val (main, title) = labels.badgeParts(b)
                        checkText("$w complication courte", main)
                        title?.let { checkText("$w titre", it) }
                    }
                }
            }
            days++
            date = date.plusDays(1)
        }

        assertTrue("année 1448 : $days jours", days in 354..355)
        // Chaque jour spécial de l'année est passé par la pastille (aujourd'hui, demain, ce soir ou rappel).
        val seen = badges.mapNotNull {
            when (it) {
                is Badge.Today -> it.day
                is Badge.Tomorrow -> it.day
                is Badge.Tonight -> it.day
                is Badge.Reminder -> it.day
                is Badge.Ramadan -> null
            }
        }.toSet()
        assertEquals(SpecialDay.entries.toSet(), seen)
        assertTrue(badges.any { it is Badge.Ramadan })
        println("Année 1448 ($locale) : $days jours, $timelines timelines de complication, $tileLayouts créneaux de tuile, $widgets créneaux de widget, ${badges.size} pastilles différentes")
    }

    abstract val locale: String
}

@Config(qualifiers = "fr")
class HijriYearFrTest : HijriYearTest() {
    override val locale = "fr"
}

@Config(qualifiers = "en")
class HijriYearEnTest : HijriYearTest() {
    override val locale = "en"
}
