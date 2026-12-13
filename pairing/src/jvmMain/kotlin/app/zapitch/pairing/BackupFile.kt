package app.zapitch.pairing

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * A backup as a file. Must match `BackupFile.swift`: a file made on either opens on the other.
 *
 * `ZAPITCH` and a version byte, a 16-byte salt, a 12-byte nonce, then AES-256-GCM's ciphertext with its tag, which also
 * covers everything before the nonce. The key comes from the recovery code through HKDF-SHA256: a code of 100 random
 * bits needs no slow hash to keep it from being guessed.
 */
internal object BackupFile {
    sealed interface Opened {
        class Text(
            val text: String,
        ) : Opened

        /** Or the file is damaged, which can't be told apart. */
        data object WrongCode : Opened

        /** Not a backup, or one from a newer version. */
        data object WrongFile : Opened
    }

    private const val INFO = "zapitch-backup-1"
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private val header = "ZAPITCH".encodeToByteArray() + 1

    fun seal(
        text: String,
        code: String,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        val bound = header + ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        return bound + nonce + cipher(Cipher.ENCRYPT_MODE, code, bound, nonce).doFinal(text.encodeToByteArray())
    }

    fun open(
        file: ByteArray,
        code: String,
    ): Opened {
        val start = header.size + SALT_BYTES + NONCE_BYTES
        if (file.size <= start || !file.copyOf(header.size).contentEquals(header)) return Opened.WrongFile
        val bound = file.copyOf(header.size + SALT_BYTES)
        val nonce = file.copyOfRange(bound.size, start)
        return try {
            val text = cipher(Cipher.DECRYPT_MODE, code, bound, nonce).doFinal(file, start, file.size - start)
            Opened.Text(text.decodeToString())
        } catch (_: GeneralSecurityException) {
            Opened.WrongCode
        }
    }

    private fun cipher(
        mode: Int,
        code: String,
        bound: ByteArray,
        nonce: ByteArray,
    ): Cipher {
        val salt = bound.copyOfRange(header.size, bound.size)
        val key = SecretKeySpec(hkdf(code.encodeToByteArray(), salt, INFO), "AES")
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(bound)
        }
    }
}
