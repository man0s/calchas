package ceid.katefidis.calchas.data

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Keyed pseudonyms for exported contact ids. 2.x hashed phone numbers with unsalted MD5,
 * which anyone can reverse by hashing every possible number; HMAC with a secret per-install
 * key cannot be reversed without the key, which never leaves the device.
 */
class Pseudonymizer(secret: ByteArray) {
    private val key = SecretKeySpec(secret, "HmacSHA256")

    /** A stable pseudonym for [value]: HMAC-SHA256 with the install key, truncated to 16 hex digits. */
    fun id(value: String): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(key) }
        return mac.doFinal(value.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }
}
