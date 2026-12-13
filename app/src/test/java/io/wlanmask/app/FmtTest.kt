package io.wlanmask.app

import io.wlanmask.app.info.DeviceInfo
import io.wlanmask.app.info.Fmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 18 checks on formatting helpers and device model display. */
class FmtTest {

    @Test
    fun bytesUnderOneKilobyte() {
        assertEquals("512 B", Fmt.bytes(512))
    }

    @Test
    fun kilobytes() {
        assertEquals("1.0 KB", Fmt.bytes(1024))
    }

    @Test
    fun megabytes() {
        assertEquals("1.0 MB", Fmt.bytes(1024L * 1024))
    }

    @Test
    fun largeValueUsesWholeNumber() {
        assertEquals("512 MB", Fmt.bytes(512L * 1024 * 1024))
    }

    @Test
    fun speedZero() {
        assertEquals("0 B/s", Fmt.speed(0))
    }

    @Test
    fun speedHasPerSecondSuffix() {
        assertTrue(Fmt.speed(2048).endsWith("/s"))
    }

    @Test
    fun uptimeUnderAMinute() {
        assertEquals("00:42", Fmt.uptime(42_000))
    }

    @Test
    fun uptimeMinutes() {
        assertEquals("03:07", Fmt.uptime(187_000))
    }

    @Test
    fun uptimeHours() {
        assertEquals("2:03:07", Fmt.uptime(7_387_000))
    }

    @Test
    fun uptimeDays() {
        assertTrue(Fmt.uptime(90_000_000).startsWith("1d"))
    }

    @Test
    fun countPlain() {
        assertEquals("999", Fmt.count(999))
    }

    @Test
    fun countThousands() {
        assertEquals("12.5K", Fmt.count(12_500))
    }

    @Test
    fun countMillions() {
        assertEquals("2.0M", Fmt.count(2_000_000))
    }

    @Test
    fun maskIpv4HidesMiddle() {
        assertEquals("203.0.***.42", Fmt.maskIp("203.0.113.42"))
    }

    @Test
    fun maskIpv6KeepsPrefix() {
        assertTrue(Fmt.maskIp("2001:db8::1").endsWith(":***"))
    }

    @Test
    fun maskEmptyIsDash() {
        assertEquals("—", Fmt.maskIp(""))
    }

    @Test
    fun deviceDisplayNameAvoidsDuplication() {
        assertEquals("Nothing Phone (2)", DeviceInfo.displayName("Nothing", "Nothing Phone (2)"))
    }

    @Test
    fun deviceDisplayNameCombinesBrandAndModel() {
        assertEquals("Google Pixel 8", DeviceInfo.displayName("Google", "Pixel 8"))
    }

    @Test
    fun titleCaseNormalizes() {
        assertEquals("Samsung Electronics", DeviceInfo.titleCase("samsung electronics"))
    }
}
