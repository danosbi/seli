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
}
