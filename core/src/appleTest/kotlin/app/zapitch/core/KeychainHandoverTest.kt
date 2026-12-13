@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.zapitch.core

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSFilePosixPermissions
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** One build reads and writes here. That another may replace an item was tried with two, signed as releases are. */
class KeychainHandoverTest {
    private val logins = KeychainText("app.zapitch.test.handover.logins")
    private val guides = KeychainText("app.zapitch.test.handover.guides")
    private val file = "${NSTemporaryDirectory()}handover-${NSUUID().UUIDString}.json"
    private val files = NSFileManager.defaultManager
    private val handover = KeychainHandover(listOf(logins, guides), file)

    @AfterTest
    fun clear() {
        listOf(logins, guides).forEach { keychain -> keychain.keys().forEach(keychain::delete) }
        files.removeItemAtPath(file, null)
    }

    @Test
    fun theNextVersionGetsEveryItemAndTheFileGoes() {
        logins.write("source-1", "[\"é\"]")
        logins.write("source-2", "second")
        guides.write("source-1", "guide")
        handover.leave()
        logins.write("source-1", "unreadable")
        logins.delete("source-2")
        guides.delete("source-1")

        handover.take()

        assertEquals("[\"é\"]", logins.read("source-1"))
        assertEquals("second", logins.read("source-2"))
        assertEquals("guide", guides.read("source-1"))
        assertFalse(files.fileExistsAtPath(file))
    }

    @Test
    fun onlyThisUserCanReadTheFile() {
        logins.write("source-1", "login")
        handover.leave()
        val permissions = files.attributesOfItemAtPath(file, null)?.get(NSFilePosixPermissions) as? NSNumber
        assertEquals("600", permissions?.intValue?.toString(radix = 8))
    }

    @Test
    fun withoutLoginsThereIsNoFile() {
        handover.leave()
        assertFalse(files.fileExistsAtPath(file))
    }

    @Test
    fun aDamagedFileGoesAndChangesNothing() {
        logins.write("source-1", "login")
        files.createFileAtPath(file, NSString.create(string = "{\"app").dataUsingEncoding(NSUTF8StringEncoding), null)
        handover.take()
        assertEquals("login", logins.read("source-1"))
        assertFalse(files.fileExistsAtPath(file))
    }

    @Test
    fun withoutAFileNothingChanges() {
        handover.take()
        assertNull(logins.read("source-1"))
        assertTrue(logins.keys().isEmpty())
    }
}
