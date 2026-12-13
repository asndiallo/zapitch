package app.zapitch.pairing

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.KeyAgreement

/** One use of P-256: a new key, and what it agrees on with another's. As CryptoKit's `P256.KeyAgreement`. */
internal class P256(
    random: SecureRandom,
) {
    private val pair: KeyPair =
        KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"), random)
            generateKeyPair()
        }

    val publicKey: ByteArray get() = (pair.public as ECPublicKey).encoded()

    /** Null when [theirs] isn't a key. */
    fun agree(theirs: ByteArray): ByteArray? =
        try {
            decoded(theirs, (pair.public as ECPublicKey).params)?.let { key ->
                KeyAgreement.getInstance("ECDH").run {
                    init(pair.private)
                    doPhase(key, true)
                    generateSecret()
                }
            }
        } catch (_: GeneralSecurityException) {
            null
        }

    /** As in X9.63: 4, x, y. */
    private fun ECPublicKey.encoded(): ByteArray = byteArrayOf(UNCOMPRESSED) + w.affineX.fixed() + w.affineY.fixed()

    private fun BigInteger.fixed(): ByteArray {
        val bytes = toByteArray()
        // A sign byte may lead, or zeros be missing.
        return ByteArray(COORDINATE_BYTES).also {
            val kept = minOf(bytes.size, COORDINATE_BYTES)
            bytes.copyInto(it, COORDINATE_BYTES - kept, bytes.size - kept)
        }
    }

    /** Null for a point that isn't on the curve, which could give this device's key away. */
    private fun decoded(
        key: ByteArray,
        curve: ECParameterSpec,
    ): ECPublicKey? {
        if (key.size != 1 + 2 * COORDINATE_BYTES || key[0] != UNCOMPRESSED) return null
        val x = BigInteger(1, key.copyOfRange(1, 1 + COORDINATE_BYTES))
        val y = BigInteger(1, key.copyOfRange(1 + COORDINATE_BYTES, key.size))
        val p = (curve.curve.field as ECFieldFp).p
        val onCurve = (y * y - x * x * x - curve.curve.a * x - curve.curve.b).mod(p) == BigInteger.ZERO
        if (x >= p || y >= p || !onCurve) return null
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), curve)) as ECPublicKey
    }

    private companion object {
        const val COORDINATE_BYTES = 32
        const val UNCOMPRESSED: Byte = 4
    }
}

internal fun sha256(vararg parts: ByteArray): ByteArray =
    MessageDigest.getInstance("SHA-256").run {
        parts.forEach(::update)
        digest()
    }
