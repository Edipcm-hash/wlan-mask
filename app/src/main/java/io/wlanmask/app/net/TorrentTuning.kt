package io.wlanmask.app.net

import java.net.Socket

/**
 * Socket tuning aimed at BitTorrent-style long-lived, high-throughput flows:
 * larger kernel buffers, TCP_NODELAY off (batching), keep-alive on.
 */
object TorrentTuning {

    const val RECEIVE_BUFFER = 1 shl 20   // 1 MiB
    const val SEND_BUFFER = 1 shl 20

    data class Result(
        val rcvBuf: Int,
        val sndBuf: Int,
        val keepAlive: Boolean,
        val noDelay: Boolean,
    )

    fun apply(socket: Socket, boost: Boolean, largeBuffers: Boolean): Result {
        var rcv = 64 * 1024
        var snd = 64 * 1024
        runCatching {
            socket.keepAlive = true
            // BitTorrent moves bulk data: Nagle batching beats per-packet latency here.
            socket.tcpNoDelay = !boost
            if (largeBuffers) {
                socket.receiveBufferSize = RECEIVE_BUFFER
                socket.sendBufferSize = SEND_BUFFER
            }
            rcv = runCatching { socket.receiveBufferSize }.getOrDefault(rcv)
            snd = runCatching { socket.sendBufferSize }.getOrDefault(snd)
        }
        return Result(rcvBuf = rcv, sndBuf = snd, keepAlive = true, noDelay = !boost)
    }
}
