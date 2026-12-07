@file:OptIn(ExperimentalForeignApi::class)

package app.zapitch.core

import app.zapitch.domain.port.PinHasher
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault

/**
 * PBKDF2 with SHA-256, with the same rounds and length as on Android, so a PIN is hashed the same everywhere. Changing
 * them makes every stored PIN wrong, so it needs a migration that clears them.
 */
public class CommonCryptoPinHasher : PinHasher {
    override fun newSalt(): ByteArray {
        val salt = ByteArray(SALT_BYTES)
        val status = salt.usePinned { SecRandomCopyBytes(kSecRandomDefault, SALT_BYTES.convert(), it.addressOf(0)) }
        check(status == errSecSuccess) { "No random bytes ($status)" }
        return salt
    }

    override fun hash(
        pin: String,
        salt: ByteArray,
    ): ByteArray {
        val password = pin.encodeToByteArray()
        val hash = ByteArray(HASH_BYTES)
        val status =
            password.usePinned { p ->
                salt.usePinned { s ->
                    hash.usePinned { h ->
                        CCKeyDerivationPBKDF(
                            kCCPBKDF2,
                            p.addressOf(0).takeIf { password.isNotEmpty() },
                            password.size.convert(),
                            s.addressOf(0).reinterpret(),
                            salt.size.convert(),
                            kCCPRFHmacAlgSHA256,
                            ITERATIONS.convert(),
                            h.addressOf(0).reinterpret(),
                            HASH_BYTES.convert(),
                        )
                    }
                }
            }
        check(status == kCCSuccess) { "PBKDF2 failed ($status)" }
        return hash
    }

    private companion object {
        const val ITERATIONS = 20_000
        const val HASH_BYTES = 32
        const val SALT_BYTES = 16
    }
}
