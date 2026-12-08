package app.zapitch.core

import platform.Foundation.NSUserDefaults
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserDefaultsFileTest {
    private val suite = "app.zapitch.test"
    private val defaults = NSUserDefaults(suiteName = suite)
    private val file = UserDefaultsFile(defaults)

    @AfterTest
    fun clear() = defaults.removePersistentDomainForName(suite)

    @Test
    fun whatWasNeverWrittenIsMissing() {
        assertNull(file.string("buffering"))
        assertNull(file.boolean("autoplay-next"))
    }

    @Test
    fun aFalseIsKeptAsFalseNotMissing() {
        file.write(mapOf("buffering" to "Stable"), mapOf("autoplay-next" to false))
        assertEquals("Stable", file.string("buffering"))
        assertEquals(false, file.boolean("autoplay-next"))
    }
}
