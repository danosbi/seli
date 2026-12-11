package tech.bagaly.seli.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertFalse

/** Stockage plein : aucune écriture des réglages ne fait planter l'appli (revue du 11/12). */
@RunWith(RobolectricTestRunner::class)
class SettingsStorageFullTest {

    private object FullStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flowOf(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            transform(emptyPreferences())
            throw IOException("No space left on device")
        }
    }

    @Test
    fun `une écriture impossible n'interrompt rien et n'annonce aucun changement`() = runBlocking {
        var changed = false
        SettingsRepository(FullStore) { changed = true }.update { it.copy(hijriOffset = 1) }
        assertFalse(changed)
    }
}
