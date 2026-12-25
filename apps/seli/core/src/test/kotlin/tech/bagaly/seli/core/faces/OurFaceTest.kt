package tech.bagaly.seli.core.faces

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OurFaceTest {

    @Test
    fun `le cadran de Seli, gratuit, vient avant les cadrans payants`() {
        assertEquals(OurFace.SELI, OurFace.entries.first())
        assertEquals(listOf(OurFace.SELI), OurFace.entries.filterNot { it.isPaid })
    }

    @Test
    fun `Wear OS 4 - seulement les cadrans qui s'y installent`() {
        assertEquals(listOf(OurFace.SELI, OurFace.HANDS), OurFace.installableOn(33))
    }

    @Test
    fun `Wear OS 5 et plus - tous les cadrans`() {
        assertEquals(OurFace.entries.toList(), OurFace.installableOn(34))
    }

    @Test
    fun `un paquet et une fiche Play par cadran`() {
        assertEquals(OurFace.entries.size, OurFace.entries.map { it.packageName }.toSet().size)
        assertEquals("https://play.google.com/store/apps/details?id=tech.bagaly.watchface.neige", OurFace.SNOW.playPage)
        assertTrue(OurFace.SNOW.needsWearOs5)
        assertFalse(OurFace.HANDS.needsWearOs5)
    }
}
