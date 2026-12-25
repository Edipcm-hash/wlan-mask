package io.wlanmask.app

import io.wlanmask.app.diagnostics.PacketTrace
import org.junit.Assert.assertEquals
import org.junit.Test

class PacketTraceSamplingTest {

    @Test
    fun bulkDataIsSampledExactlyOncePerSixteenPackets() {
        var accepted = 0
        repeat(32) { if (PacketTrace.acceptBulk()) accepted++ }
        assertEquals(2, accepted)
    }
}
