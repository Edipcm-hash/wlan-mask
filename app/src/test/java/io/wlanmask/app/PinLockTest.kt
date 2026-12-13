package io.wlanmask.app

import io.wlanmask.app.security.PinLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 16 checks on the PBKDF2 PIN store. */
class PinLockTest {

    @Test
    fun validFourDigitPin() {
        assertTrue(PinLock.validFormat("1234"))
    }

    @Test
    fun eightDigitPinIsValid() {
        assertTrue(PinLock.validFormat("87654321"))
    }

    @Test
    fun threeDigitsRejected() {
        assertFalse(PinLock.validFormat("123"))
    }

    @Test
    fun nineDigitsRejected() {
        assertFalse(PinLock.validFormat("123456789"))
    }

    @Test
    fun lettersRejected() {
        assertFalse(PinLock.validFormat("12a4"))
    }

    @Test
    fun verifyCorrectPin() {
        val stored = PinLock.create("4321")
        assertTrue(PinLock.verify("4321", stored))
    }

    @Test
    fun verifyWrongPin() {
        val stored = PinLock.create("4321")
        assertFalse(PinLock.verify("1234", stored))
    }

    @Test
    fun hashIsNotThePin() {
        val stored = PinLock.create("1111")
        assertNotEquals("1111", stored.hash)
    }

    @Test
    fun saltIsRandom() {
        val a = PinLock.create("5555")
        val b = PinLock.create("5555")
        assertNotEquals(a.salt, b.salt)
        assertNotEquals(a.hash, b.hash)
    }

    @Test
    fun sameSaltSamePinSameHash() {
        val salt = PinLock.randomSalt()
        val a = PinLock.create("7777", salt)
        val b = PinLock.create("7777", salt)
        assertEquals(a.hash, b.hash)
    }

    @Test
    fun derivedKeyIs32Bytes() {
        assertEquals(32, PinLock.derive("1234", PinLock.randomSalt(), 1000).size)
    }

    @Test
    fun base64RoundTrip() {
        val bytes = byteArrayOf(1, 2, 3, -1, 0)
        assertEquals(bytes.toList(), PinLock.decode(PinLock.encode(bytes)).toList())
    }

    @Test
    fun corruptedHashNeverVerifies() {
        val stored = PinLock.create("2468")
        assertFalse(PinLock.verify("2468", stored.copy(hash = "not-base64")))
    }

    @Test
    fun strengthScalesWithLength() {
        assertEquals(0, PinLock.strength("12"))
        assertEquals(1, PinLock.strength("1234"))
        assertEquals(2, PinLock.strength("123456"))
        assertEquals(3, PinLock.strength("12345678"))
    }

    @Test
    fun lowIterationCountStillVerifies() {
        val salt = PinLock.randomSalt()
        val hash = PinLock.encode(PinLock.derive("9090", salt, 1000))
        val stored = PinLock.Stored(PinLock.encode(salt), hash, 1000)
        assertTrue(PinLock.verify("9090", stored))
    }

    @Test
    fun createRejectsInvalidPin() {
        var threw = false
        try {
            PinLock.create("1")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}
