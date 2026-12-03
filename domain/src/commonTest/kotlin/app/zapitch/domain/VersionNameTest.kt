package app.zapitch.domain

import app.zapitch.domain.model.VersionName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VersionNameTest {
    private fun v(text: String) = requireNotNull(VersionName.parse(text))

    @Test
    fun comparesNumberByNumber() {
        assertTrue(v("0.10.0") > v("0.9.0"))
        assertTrue(v("1.0.0") > v("0.99.99"))
        assertTrue(v("0.3.1") > v("0.3.0"))
        assertEquals(v("0.3"), v("0.3.0"))
    }

    @Test
    fun readsTags() = assertEquals(v("0.4.0"), v("v0.4.0"))

    @Test
    fun refusesWhatIsNotAVersion() {
        listOf("", "v", "0.4.0-beta", "0..1", "a.b.c", "1.2.3.4.5", "1234567.0", " 0.1.0").forEach {
            assertNull(VersionName.parse(it), it)
        }
    }
}
