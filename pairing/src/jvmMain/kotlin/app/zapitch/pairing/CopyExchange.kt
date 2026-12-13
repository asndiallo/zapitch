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
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Agrees on a key with one other device, and on six digits both show. Must match `TvLink.swift`.
 *
 * Each side makes a P-256 key and a nonce. The other device first commits to its own with their SHA-256, then gets
 * this one's, then shows what it committed to. The digits come from all four, so someone in between, who needs the two
 * screens to agree, can't try keys until they do: one blind guess in a million is all there is, and the person sees it
 * fail. The key comes from the P-256 agreement through HKDF-SHA256, and encrypts with AES-256-GCM. A second one from the
 * same agreement is what the other device shows when it asks for the content.
 */
internal class CopyExchange(
    private val random: SecureRandom = SecureRandom(),
) {
    class Hello(
        val key: ByteArray,
        val nonce: ByteArray,
    )

    private class Pending(
        val commitment: ByteArray,
        val pair: KeyPair,
        val mine: Hello,
    )

    private var pending: Pending? = null
    private var secret: ByteArray? = null
    private var proof: ByteArray? = null

    /** Null once a device has been found: there's only one. */
    @Synchronized
    fun hello(commitment: ByteArray): Hello? {
        if (secret != null || commitment.size != HASH_BYTES) return null
        val pair =
            KeyPairGenerator.getInstance("EC").run {
                initialize(ECGenParameterSpec("secp256r1"), random)
                generateKeyPair()
            }
        val mine = Hello((pair.public as ECPublicKey).encoded(), ByteArray(NONCE_BYTES).also(random::nextBytes))
        pending = Pending(commitment, pair, mine)
        return mine
    }

    /** The digits to show, or null when [theirs] isn't what was committed to. */
    @Synchronized
    fun reveal(theirs: Hello): String? {
        val (commitment, pair, mine) = pending?.let { Triple(it.commitment, it.pair, it.mine) } ?: return null
        // Each commitment is good for one answer.
        pending = null
        if (theirs.nonce.size != NONCE_BYTES || !MessageDigest.isEqual(sha256(theirs.key, theirs.nonce), commitment)) {
            return null
        }
        val shared =
            try {
                KeyAgreement.getInstance("ECDH").run {
                    init(pair.private)
                    doPhase(decoded(theirs.key, (pair.public as ECPublicKey).params) ?: return null, true)
                    generateSecret()
                }
            } catch (_: GeneralSecurityException) {
                return null
            }
        val transcript = sha256(theirs.key, mine.key, theirs.nonce, mine.nonce)
        secret = hkdf(shared, transcript, "$CONTEXT key")
        proof = hkdf(shared, transcript, "$CONTEXT proof")
        val number = BigInteger(1, sha256("$CONTEXT code".encodeToByteArray(), transcript).copyOf(Int.SIZE_BYTES))
        return number.mod(BigInteger.valueOf(CODES)).toString().padStart(CODE_LENGTH, '0')
    }

    /** Whether [given] shows that it comes from the device found: only the two can work it out. */
    @Synchronized
    fun isFrom(given: ByteArray): Boolean = proof?.let { MessageDigest.isEqual(it, given) } ?: false

    /** Nonce, then ciphertext with tag, for the device found. */
    @Synchronized
    fun seal(text: String): ByteArray {
        val nonce = ByteArray(GCM_NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val key = SecretKeySpec(checkNotNull(secret) { "No device" }, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(CONTEXT.encodeToByteArray())
        return nonce + cipher.doFinal(text.encodeToByteArray())
    }

    /** RFC 5869, for the one block a key takes. */
    private fun hkdf(
        shared: ByteArray,
        salt: ByteArray,
        info: String,
    ): ByteArray = hmac(hmac(salt, shared), info.encodeToByteArray() + 1)

    private fun hmac(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    private fun sha256(vararg parts: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").run {
            parts.forEach(::update)
            digest()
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
        /** Ties keys and messages to this use and format. */
        const val CONTEXT = "zapitch-copy-1"
        const val HASH_BYTES = 32
        const val NONCE_BYTES = 32
        const val COORDINATE_BYTES = 32
        const val UNCOMPRESSED: Byte = 4
        const val GCM_NONCE_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val CODES = 1_000_000L
        const val CODE_LENGTH = 6
    }
}
