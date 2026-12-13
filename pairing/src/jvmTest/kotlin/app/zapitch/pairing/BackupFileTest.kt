package app.zapitch.pairing

import app.zapitch.pairing.BackupFile.Opened
import java.security.SecureRandom
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class BackupFileTest {
    private val code = "0123456789ABCDEFGHJK"

    /** Counts up from 0, so a file comes out the same each time. */
    private class Counting : SecureRandom() {
        private var next = 0

        override fun nextBytes(bytes: ByteArray) = bytes.indices.forEach { bytes[it] = next++.toByte() }
    }

    /**
     * Files people have kept must always open, so this never changes: a new format gets a new version byte. The Mac's
     * `BackupFile.swift` makes the same one (`scripts/check-backup-format.sh`).
     */
    @Test
    fun aFileMadeBeforeStillOpens() {
        val made = Base64.getDecoder().decode(checkNotNull(javaClass.getResource("/backup-1.txt")).readText().trim())
        assertContentEquals(made, BackupFile.seal("""{"name":"Été"}""", code, Counting()))
        assertEquals("""{"name":"Été"}""", assertIs<Opened.Text>(BackupFile.open(made, code)).text)
    }

    @Test
    fun anythingChangedIsNoticed() {
        val file = BackupFile.seal("secret", code)
        assertEquals(Opened.WrongCode, BackupFile.open(file, code.replace('K', 'M')))
        assertEquals(Opened.WrongCode, BackupFile.open(file, ""))
        for (index in 8 until file.size) {
            val damaged = file.copyOf().also { it[index] = (it[index] + 1).toByte() }
            assertEquals(Opened.WrongCode, BackupFile.open(damaged, code), "byte $index")
        }
    }

    @Test
    fun otherFilesAndNewerBackupsAreToldApartFromAWrongCode() {
        val newer = BackupFile.seal("secret", code).also { it[7] = 2 }
        listOf(ByteArray(0), "ZAPITCH".toByteArray(), ByteArray(500), newer).forEach {
            assertEquals(Opened.WrongFile, BackupFile.open(it, code))
        }
    }

    @Test
    fun noTwoFilesAreAlikeNorShowWhatIsInside() {
        val files = List(2) { BackupFile.seal("secret secret secret", code) }
        assertFalse(files[0].contentEquals(files[1]))
        assertFalse("secret" in files[0].toString(Charsets.ISO_8859_1))
    }
}
