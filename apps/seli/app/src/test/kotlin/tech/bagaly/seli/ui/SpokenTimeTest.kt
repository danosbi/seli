package tech.bagaly.seli.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** TalkBack (revue du 01/12, BC18) : une heure estimée se lit « environ 04:40 », pas « presque égal à 04:40 ». */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpokenTimeTest {

    private val labels get() = Labels(RuntimeEnvironment.getApplication())

    @Test
    @Config(qualifiers = "fr")
    fun `heure estimee - environ`() {
        assertEquals("environ 04:40", labels.spoken("≈ 04:40"))
        assertEquals("04:40", labels.spoken("04:40"))
    }

    @Test
    @Config(qualifiers = "en")
    fun `estimated time - about`() {
        assertEquals("about 4:40 AM", labels.spoken("≈ 4:40 AM"))
    }
}
