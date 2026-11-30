package app.zapitch.tv

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.tv.platform.KeystoreAccountVault
import app.zapitch.tv.platform.KeystoreCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreAccountVaultTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher(NAME)
    private val account = ProviderAccount.Xtream("http://tv.example", "user", "s3cret")
    private val first = SourceId(1)
    private val second = SourceId(2)

    private fun vault() = KeystoreAccountVault(context, Dispatchers.Unconfined, NAME, cipher)

    @After
    fun cleanUp() = preferences.edit(commit = true) { clear() }

    @Test
    fun everyKindOfLoginSurvivesRestart() =
        runTest {
            listOf(account, ProviderAccount.M3u("http://l"), ProviderAccount.Portal("http://p", "00:1A")).forEach {
                vault().save(first, it)
                assertEquals(it, vault().load(first))
            }
        }

    @Test
    fun loginIsNotStoredAsText() =
        runTest {
            vault().save(first, account)
            val stored = preferences.all.values.joinToString()
            assertFalse(stored.contains("s3cret") || stored.contains("user"))
        }

    @Test
    fun removingOneLoginKeepsTheOthers() =
        runTest {
            vault().save(first, account)
            vault().save(second, ProviderAccount.M3u("http://l"))
            vault().remove(first)
            assertNull(vault().load(first))
            assertEquals(ProviderAccount.M3u("http://l"), vault().load(second))
        }

    @Test
    fun loginFromVersion01BecomesSource1Only() =
        runTest {
            val old = """["xtream","http://tv.example","user","s3cret"]"""
            val stored = Base64.encodeToString(cipher.encrypt(old.toByteArray()), Base64.NO_WRAP)
            preferences.edit(commit = true) { putString("login", stored) }
            assertEquals(account, vault().load(first))
            assertNull(vault().load(second))
            vault().remove(first)
            assertNull(vault().load(first))
        }

    @Test
    fun damagedLoginMeansSignedOut() =
        runTest {
            listOf("AAAA", "not base64!", "QUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUE=").forEach { damaged ->
                preferences.edit(commit = true) { putString("source-1", damaged) }
                assertNull(vault().load(first))
            }
        }

    private companion object {
        const val NAME = "account-test"
    }
}
