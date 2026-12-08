@file:OptIn(ExperimentalForeignApi::class)

package app.zapitch.core

import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import platform.CoreFoundation.kCFBooleanTrue
import platform.Security.kSecAttrSynchronizable
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

/** In the login Keychain, under a service of the tests' own, which they leave empty. */
class KeychainTest {
    private val keychain = KeychainText("app.zapitch.test")
    private val vault = KeychainAccountVault(keychain, Dispatchers.Default)
    private val guides = KeychainGuideAddresses(keychain, Dispatchers.Default)
    private val source = SourceId(7)

    @AfterTest
    fun clear() = keychain.delete(source.key)

    @Test
    fun aLoginReadsBackAsSavedAndGoesWhenRemoved() =
        runTest {
            val account = ProviderAccount.Xtream("http://tv.example", "user", "pass")
            vault.save(source, account)
            assertEquals(account, vault.load(source))
            vault.save(source, ProviderAccount.M3u("http://tv.example/list.m3u"))
            assertEquals(ProviderAccount.M3u("http://tv.example/list.m3u"), vault.load(source), "replaced, not added")
            vault.remove(source)
            assertNull(vault.load(source))
        }

    @Test
    fun aRefusedSaveKeepsTheLoginBefore() {
        keychain.write(source.key, "before")
        // Kept in iCloud, which a test isn't entitled to: the Keychain refuses to save, but not to delete.
        val refusing = KeychainText("app.zapitch.test", listOf(kSecAttrSynchronizable to kCFBooleanTrue))
        assertFails { refusing.write(source.key, "after") }
        assertEquals("before", keychain.read(source.key))
    }

    @Test
    fun noLoginAndRemovingNoneAreFine() =
        runTest {
            assertNull(vault.load(source))
            vault.remove(source)
        }

    @Test
    fun guideAddressesKeepTheirOrderAndNoneRemovesThem() =
        runTest {
            guides.save(source, listOf("http://g/b.xml", "http://g/a.xml"))
            assertEquals(listOf("http://g/b.xml", "http://g/a.xml"), guides.of(source))
            guides.save(source, emptyList())
            assertEquals(emptyList(), guides.of(source))
        }
}
