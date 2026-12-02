package tech.bagaly.seli.about

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.R

/**
 * Licences des composants tiers (revue du 01/12, BC24) : avis MIT d'Adhan, attribution GeoNames CC BY 4.0
 * (source, lien vers la licence, extrait modifié), police OFL du cadran.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LicencesTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun `textes complets livres avec l'appli`() {
        val text = app.assets.open("licences.txt").bufferedReader().use { it.readText() }
        assertTrue(text.contains("Copyright (c) 2016 Batoul Apps"))
        assertTrue(text.contains("Permission is hereby granted, free of charge"))
        assertTrue(text.contains("Creative Commons Attribution 4.0"))
        assertTrue(text.contains("creativecommons.org/licenses/by/4.0"))
        assertTrue(text.contains("SIL Open Font License 1.1"))
    }

    @Test
    @Config(qualifiers = "fr")
    fun `attribution GeoNames - source, licence, modification`() {
        val s = app.getString(R.string.about_geonames)
        assertTrue(s.contains("geonames.org") && s.contains("modifié") && s.contains("CC BY 4.0"))
    }

    /** Revue du 02/12 : l'appli anglaise montrait les intitulés en français ; typographie française dans la version FR. */
    @Test
    @Config(qualifiers = "en")
    fun `licences en anglais pour l'appli anglaise`() {
        val text = app.assets.open(app.getString(R.string.licences_file)).bufferedReader().use { it.readText() }
        assertTrue(text.contains("Prayer times:") && text.contains("City list:") && text.contains("Modified extract"))
        assertTrue("aucun intitulé français", !text.contains("Calcul des horaires") && !text.contains("Liste des villes"))
        assertTrue(text.contains("Permission is hereby granted, free of charge"))
    }

    @Test
    @Config(qualifiers = "fr")
    fun `licences en francais - espaces insecables`() {
        val text = app.assets.open(app.getString(R.string.licences_file)).bufferedReader().use { it.readText() }
        val french = text.lines().filter { it.startsWith("1.") || it.startsWith("2.") || it.startsWith("3.") || it.startsWith("Extrait") }
        assertTrue(french.none { Regex(" [:;]").containsMatchIn(it) } && text.contains("15\u00A0000"))
    }
}
