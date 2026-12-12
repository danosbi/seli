package tech.bagaly.seli.core.geo

import org.junit.jupiter.api.Test
import java.io.File
import java.time.ZoneId
import java.util.zip.GZIPInputStream
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Liste réelle livrée avec l'appli (apps/seli/app/src/main/assets-shared/cities.tsv.gz, GeoNames CC BY 4.0). */
class CityIndexTest {

    private val index: CityIndex by lazy {
        val file = File(System.getProperty("seli.citiesAsset"))
        GZIPInputStream(file.inputStream()).bufferedReader().use { CityIndex.read(it) }
    }

    @Test
    fun `fichier complet et valide`() {
        assertTrue(index.cities.size > 30_000, "${index.cities.size} villes")
        for (c in index.cities) {
            assertTrue(c.latitude in -90.0..90.0 && c.longitude in -180.0..180.0, c.toString())
            assertEquals(2, c.countryCode.length, c.toString())
            ZoneId.of(c.timeZone) // fuseau connu de java.time
        }
    }

    @Test
    fun `recherche en francais - Le Caire, La Mecque, Tombouctou, Medine sans accent`() {
        assertEquals("Cairo", index.search("le caire").first().name)
        assertEquals("Makkah", index.search("La Mecque").first().name)
        assertEquals("Makkah", index.search("mecque").first().name)
        assertEquals("Timbuktu", index.search("Tombouctou").first().name)
        assertEquals("Madinah", index.search("medine").first().name)
        assertEquals("La Mecque", index.search("mecque").first().displayName(french = true))
        assertEquals("Makkah", index.search("mecque").first().displayName(french = false))
    }

    @Test
    fun `la ville la plus peuplee d'abord`() {
        val paris = index.search("Paris").first()
        assertEquals("FR", paris.countryCode)
        assertEquals("ML", index.search("bamako").first().countryCode)
        assertEquals("SN", index.search("dakar").first().countryCode)
        assertEquals("GB", index.search("london").first().countryCode)
    }

    /** Revue du 11/12 : un nom court était noyé sous les villes plus peuplées qui commencent pareil. */
    @Test
    fun `nom exact d'abord - San, Man, Gao, Kita`() {
        assertEquals("ML", index.search("san").first().countryCode)
        assertEquals("CI", index.search("Man").first().countryCode)
        assertEquals("ML", index.search("gao").first().countryCode)
        assertTrue(index.search("kita").take(3).any { it.countryCode == "ML" })
        assertTrue(index.search("pô").any { it.countryCode == "BF" })
    }

    /** Revue du 11/12 : « ı », « ł », « ø »… ne se tapent pas sur le clavier de la montre. */
    @Test
    fun `lettres sans accent decomposable`() {
        for (name in listOf("diyarbakir", "sanliurfa", "adapazari", "wroclaw", "lodz", "tromso")) {
            assertTrue(index.search(name).isNotEmpty(), name)
        }
    }

    @Test
    fun `tirets et apostrophes ignores`() {
        assertTrue(index.search("saint denis").any { it.countryCode == "FR" })
        assertTrue(index.search("Saint-Denis").any { it.countryCode == "FR" })
    }

    @Test
    fun `ville la plus proche d'une position`() {
        assertEquals("Bamako", index.nearest(12.64, -8.0)!!.name)
        assertEquals("ML", index.nearest(12.64, -8.0)!!.countryCode)
    }

    @Test
    fun `vers un lieu de calcul - fuseau de la ville`() {
        val place = index.search("dakar").first().toPlace(french = true)!!
        assertEquals(ZoneId.of("Africa/Dakar"), place.zoneId)
        assertEquals("SN", place.countryCode)
        // Fuseau inconnu : pas de lieu (jamais de fuseau de repli qui décalerait les horaires en silence).
        assertNull(City("X", null, "ZZ", 0.0, 0.0, "Nowhere/Nothing").toPlace(false))
    }

    @Test
    fun `ville au fuseau inconnu de la montre - ecartee de la liste`() {
        val tsv = "Bamako\t\tML\t12.65\t-8.0\tAfrica/Bamako\nNulle part\t\tZZ\t0.0\t0.0\tNowhere/Nothing\n"
        val small = CityIndex.read(tsv.reader().buffered())
        assertEquals(listOf("Bamako"), small.cities.map { it.name })
        // Système plus ancien qui ne connaît pas Africa/Bamako : la ville n'est pas proposée.
        assertTrue(CityIndex.read(tsv.reader().buffered(), knownZones = setOf("UTC")).cities.isEmpty())
    }

    @Test
    fun `homonymes d'un meme pays - distingues par leur region`() {
        val springfields = index.search("springfield").filter { it.countryCode == "US" && it.name == "Springfield" }
        assertTrue(springfields.size >= 5)
        assertTrue(springfields.all { it.region != null }, "chaque homonyme a sa région")
        assertTrue(springfields.map { it.region }.containsAll(listOf("Illinois", "Missouri", "Massachusetts")))
        // Une ville sans homonyme dans son pays n'a pas de région (liste légère).
        assertNull(index.search("bamako").first().region)
    }

    @Test
    fun `requete vide - aucun resultat`() {
        assertEquals(emptyList(), index.search("  "))
    }
}
