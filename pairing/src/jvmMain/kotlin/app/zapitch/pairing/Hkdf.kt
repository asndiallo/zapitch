package app.zapitch.pairing

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** HKDF-SHA256 (RFC 5869), for the one block a 256-bit key takes. */
internal fun hkdf(
    secret: ByteArray,
    salt: ByteArray,
    info: String,
): ByteArray = hmac(hmac(salt, secret), info.encodeToByteArray() + 1)

private fun hmac(
    key: ByteArray,
    data: ByteArray,
): ByteArray =
    Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(data)
    }
