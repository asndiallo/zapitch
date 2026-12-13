package app.zapitch.tv

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.tv.platform.KeystoreCipher
import app.zapitch.tv.platform.KeystoreSecret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreSecretTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private fun secret() = KeystoreSecret(context, Dispatchers.Unconfined, NAME, KeystoreCipher(NAME))

    @After
    fun cleanUp() = preferences.edit(commit = true) { clear() }

    @Test
    fun itSurvivesRestartAndIsNotStoredAsText() =
        runTest {
            assertNull(secret().read())
            secret().write("first k3y")
            secret().write("second k3y")
            assertEquals("second k3y", secret().read())
            assertFalse("k3y" in preferences.all.toString())
        }

    @Test
    fun oneThatIsDamagedReadsAsNone() =
        runTest {
            preferences.edit(commit = true) { putString("secret", "not base64!") }
            assertNull(secret().read())
        }

    private companion object {
        const val NAME = "test-secret"
    }
}
