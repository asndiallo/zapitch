package app.zapitch.tv

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.SourceId
import app.zapitch.tv.platform.KeystoreCipher
import app.zapitch.tv.platform.KeystoreGuideAddresses
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreGuideAddressesTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    private val first = SourceId(1)
    private val second = SourceId(2)
    private val guides = listOf("https://guide.example/k3y/all.xml.gz", "http://other.example/b.xml")

    private fun store() = KeystoreGuideAddresses(context, Dispatchers.Unconfined, NAME, KeystoreCipher(NAME))

    @After
    fun cleanUp() = preferences.edit(commit = true) { clear() }

    @Test
    fun addressesSurviveRestartInOrderAndAreNotStoredAsText() =
        runTest {
            store().save(first, guides)
            assertEquals(guides, store().of(first))
            assertEquals(emptyList<String>(), store().of(second))
            assertFalse(
                preferences.all.values
                    .joinToString()
                    .contains("k3y"),
            )
        }

    @Test
    fun removingOneSourcesAddressesKeepsTheOthers() =
        runTest {
            store().save(first, guides)
            store().save(second, guides.take(1))
            store().remove(first)
            assertEquals(emptyList<String>(), store().of(first))
            assertEquals(guides.take(1), store().of(second))
            store().save(second, emptyList())
            assertEquals(emptySet<String>(), preferences.all.keys)
        }

    @Test
    fun damagedAddressesReadAsNone() =
        runTest {
            preferences.edit(commit = true) { putString("source-1", "not base64!") }
            assertEquals(emptyList<String>(), store().of(first))
        }

    private companion object {
        const val NAME = "test-guides"
    }
}
