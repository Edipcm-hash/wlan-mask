package io.wlanmask.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PIN storage helper. Only a salted PBKDF2 hash is persisted; the PIN itself is
 * never written to disk. Pure JVM so it is fully unit tested.
 */
object PinLock {

    data class Stored(val salt: String, val hash: String, val iterations: Int = ITERATIONS)

    const val ITERATIONS = 120_000
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8

    fun create(pin: String, salt: ByteArray = randomSalt()): Stored {
        require(validFormat(pin)) { "PIN must be $MIN_LENGTH-$MAX_LENGTH digits" }
        val hash = derive(pin, salt, ITERATIONS)
        return Stored(encode(salt), encode(hash))
    }

    fun verify(pin: String, stored: Stored): Boolean {
        if (!validFormat(pin)) return false
        return try {
            val salt = decode(stored.salt)
            val expected = decode(stored.hash)
            MessageDigest.isEqual(derive(pin, salt, stored.iterations), expected)
        } catch (_: Throwable) {
            false
        }
    }

    fun validFormat(pin: String): Boolean =
        pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it.isDigit() }

    fun derive(pin: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded.also { spec.clearPassword() }
    }

    fun randomSalt(size: Int = 16): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }

    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)

    /** Cheap strength hint for the setup screen. */
    fun strength(pin: String): Int = when {
        pin.length < MIN_LENGTH -> 0
        pin.length <= 4 -> 1
        pin.length <= 6 -> 2
        else -> 3
    }
}
