package app.zapitch.core

import app.zapitch.domain.model.ProviderAccount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StoredTextTest {
    private val accounts =
        listOf(
            ProviderAccount.Xtream("http://tv.example:8080", "user", "pa\"ss/\\word"),
            ProviderAccount.M3u("http://tv.example/get.php?username=u&password=p&type=m3u_plus"),
            ProviderAccount.Portal("http://tv.example/c/", "00:1A:79:00:00:01"),
        )

    @Test
    fun everyKindOfLoginReadsBackAsSaved() {
        accounts.forEach { assertEquals(it, StoredText.account(StoredText.of(it))) }
    }

    @Test
    fun readsWhatAndroidSavedBefore() {
        // As org.json wrote it, which escapes slashes.
        val saved = """["xtream","http:\/\/tv.example:8080","user","pa\"ss\/\\word"]"""
        assertEquals(accounts[0], StoredText.account(saved))
        assertEquals(listOf("http://g/one.xml"), StoredText.addresses("""["http:\/\/g\/one.xml"]"""))
    }

    @Test
    fun aDamagedOrUnknownLoginMeansSigningInAgain() {
        assertNull(StoredText.account("not json"))
        assertNull(StoredText.account("""["stalker","x"]"""))
        assertNull(StoredText.account("""["xtream","http://a"]"""))
        assertNull(StoredText.account("[]"))
    }

    @Test
    fun guideAddressesReadBackInOrder() {
        val addresses = listOf("http://g/two.xml", "http://g/one.xml.gz")
        assertEquals(addresses, StoredText.addresses(StoredText.of(addresses)))
        assertEquals(emptyList(), StoredText.addresses("{"))
    }
}
