package tech.bagaly.seli.onboarding

import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tech.bagaly.seli.seli
import tech.bagaly.seli.ui.onboarding.SEARCH_KEY
import tech.bagaly.seli.ui.onboarding.searchText

/**
 * Choix d'une ville sans la position (demande de Daouda du 01/12 : un utilisateur qui refuse la position doit
 * pouvoir choisir sa ville, y compris sur Wear OS 7). Le texte revient de la saisie du système dans un Intent
 * RemoteInput, exactement comme le renvoie le clavier de la montre, puis passe par la recherche hors ligne.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CitySearchInputTest {

    private fun reply(text: CharSequence): Intent {
        val intent = Intent()
        val input = RemoteInput.Builder(SEARCH_KEY).build()
        RemoteInput.addResultsToIntent(arrayOf(input), intent, Bundle().apply { putCharSequence(SEARCH_KEY, text) })
        return intent
    }

    private fun search(text: String) = runBlocking {
        RuntimeEnvironment.getApplication().seli.cities.index().search(text)
    }

    @Test
    fun `le texte du clavier est lu puis trouve la ville`() {
        val text = searchText(reply("Niort"))
        assertEquals("Niort", text)
        val first = search(text!!).first()
        assertEquals("Niort", first.name)
        assertEquals("FR", first.countryCode)
    }

    @Test
    fun `espaces autour retires, accents et minuscules acceptes`() {
        assertEquals("tombouctou", searchText(reply("  tombouctou ")))
        assertTrue(search("tombouctou").any { it.countryCode == "ML" })
        assertTrue(search("Saint-Étienne").any { it.countryCode == "FR" })
        assertTrue(search("bamako").any { it.countryCode == "ML" })
    }

    @Test
    fun `saisie annulee ou vide - aucune recherche`() {
        assertNull(searchText(null))
        assertNull(searchText(Intent()))
        // C'est ce que renvoie le clavier quand le texte n'a pas été tapé avec ses touches (essai adb du 01/12).
        assertNull(searchText(reply("")))
        assertNull(searchText(reply("   ")))
    }
}
