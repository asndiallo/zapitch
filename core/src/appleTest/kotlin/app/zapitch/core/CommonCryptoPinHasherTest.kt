package app.zapitch.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CommonCryptoPinHasherTest {
    private val hasher = CommonCryptoPinHasher()

    @Test
    fun hashesAsAndroidDoes() {
        // Python's hashlib.pbkdf2_hmac("sha256", b"2580", bytes(range(16)), 20000, 32), as Android's PBKDF2WithHmacSHA256.
        val expected = "61c33e8570018f78742d16604953af98d117d04ee6c0083d3df0c7bb9f3a06c7"
        val hash = hasher.hash("2580", ByteArray(16) { it.toByte() })
        assertEquals(expected, hash.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') })
    }

    @Test
    fun saltsDiffer() {
        val first = hasher.newSalt()
        assertEquals(16, first.size)
        assertFalse(first.contentEquals(hasher.newSalt()))
    }

    @Test
    fun theSamePinAndSaltHashTheSame() {
        val salt = hasher.newSalt()
        assertContentEquals(hasher.hash("0000", salt), hasher.hash("0000", salt))
    }
}
