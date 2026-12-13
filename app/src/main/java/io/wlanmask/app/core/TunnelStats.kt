package io.wlanmask.app.core

import java.util.concurrent.atomic.AtomicLong

/** Live counters shared between the tunnel threads and the UI. */
class TunnelStats {
    val bytesUp = AtomicLong(0)
    val bytesDown = AtomicLong(0)
    val connections = AtomicLong(0)
    val connectionsFailed = AtomicLong(0)
    val activeConnections = AtomicLong(0)
    val dnsQueries = AtomicLong(0)
    val dnsFailed = AtomicLong(0)
    val dnsCacheHits = AtomicLong(0)
    val udpBlocked = AtomicLong(0)
    val adsBlocked = AtomicLong(0)
    val udpFlows = AtomicLong(0)

    @Volatile var uptimeMs: Long = 0
    @Volatile var startedAt: Long = System.currentTimeMillis()

    fun reset() {
        bytesUp.set(0)
        bytesDown.set(0)
        connections.set(0)
        connectionsFailed.set(0)
        dnsQueries.set(0)
        dnsFailed.set(0)
        dnsCacheHits.set(0)
        udpBlocked.set(0)
        adsBlocked.set(0)
        udpFlows.set(0)
        activeConnections.set(0)
        uptimeMs = 0
        startedAt = System.currentTimeMillis()
    }

    fun snapshot(): Snapshot = Snapshot(
        bytesUp = bytesUp.get(),
        bytesDown = bytesDown.get(),
        connections = connections.get(),
        connectionsFailed = connectionsFailed.get(),
        activeConnections = activeConnections.get(),
        dnsQueries = dnsQueries.get(),
        dnsFailed = dnsFailed.get(),
        dnsCacheHits = dnsCacheHits.get(),
        udpBlocked = udpBlocked.get(),
        adsBlocked = adsBlocked.get(),
        udpFlows = udpFlows.get(),
        uptimeMs = uptimeMs,
    )

    data class Snapshot(
        val bytesUp: Long,
        val bytesDown: Long,
        val connections: Long,
        val connectionsFailed: Long,
        val activeConnections: Long,
        val dnsQueries: Long,
        val dnsFailed: Long,
        val dnsCacheHits: Long,
        val udpBlocked: Long,
        val adsBlocked: Long,
        val udpFlows: Long,
        val uptimeMs: Long,
    )
}

