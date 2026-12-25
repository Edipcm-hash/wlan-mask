package io.wlanmask.app

import io.wlanmask.app.ui.screens.LogFilter
import io.wlanmask.app.ui.screens.filterLogs
import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalFilterTest {

    private val lines = listOf(
        Logs.Line(1, 'I', "Tcp", "connected"),
        Logs.Line(2, 'D', "Dns", "resolved"),
        Logs.Line(3, 'W', "Core", "tun read failed"),
        Logs.Line(4, 'I', "Ads", "blocked tracker"),
        Logs.Line(5, 'E', "Vpn", "establish failed"),
        Logs.Line(6, 'I', "Split", "ClientHello fragments"),
        Logs.Line(7, 'D', "Udp", "flow created"),
        Logs.Line(8, 'D', "Net", "ip lookup"),
    )

    @Test
    fun allFilterReturnsEveryLineInOrder() {
        assertEquals(lines, filterLogs(lines, LogFilter.ALL))
    }

    @Test
    fun dnsFilterShowsOnlyTheResolver() {
        assertEquals(listOf("Dns"), filterLogs(lines, LogFilter.DNS).map { it.tag })
    }

    @Test
    fun netFilterCoversTcpUdpCoreSplitAndNetTags() {
        assertEquals(
            listOf("Tcp", "Core", "Split", "Udp", "Net"),
            filterLogs(lines, LogFilter.NET).map { it.tag },
        )
    }

    @Test
    fun warnFilterShowsWarningsAndErrorsOnly() {
        assertEquals(listOf('W', 'E'), filterLogs(lines, LogFilter.WARN).map { it.level })
    }
}
