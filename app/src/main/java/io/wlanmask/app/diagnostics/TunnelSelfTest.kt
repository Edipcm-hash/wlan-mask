package io.wlanmask.app.diagnostics

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.wlanmask.app.Logs
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/** Result of one on-device health check. */
data class CheckResult(val name: String, val ok: Boolean, val detail: String, val ms: Long)

/**
 * End-to-end self test against the running tunnel. The app itself is excluded from
 * the VPN, so the test temporarily binds this process to the VPN network before
 * creating sockets — otherwise "testing the tunnel" would silently test Wi-Fi.
 */
object TunnelSelfTest {

    fun run(context: Context): List<CheckResult> {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val vpnNetwork = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
        if (vpnNetwork == null) {
            return listOf(CheckResult("Tunnel", false, "no active VPN network", 0))
        }
        val previous = cm.boundNetworkForProcess
        cm.bindProcessToNetwork(vpnNetwork)
        try {
            return runChecks()
        } finally {
            cm.bindProcessToNetwork(previous)
        }
    }

    private fun runChecks(): List<CheckResult> {
        val results = mutableListOf<CheckResult>()

        // 1. Raw TCP + TLS to a well-known IP: proves the userspace stack carries
        //    real bytes (no DNS and no IPv6 in the way).
        val t0 = System.currentTimeMillis()
        var tcpDetail = ""
        val tcpOk = try {
            val raw = Socket()
            raw.tcpNoDelay = true
            raw.connect(InetSocketAddress("1.1.1.1", 443), 8000)
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, null, null)
            val ssl = ctx.socketFactory.createSocket(raw, "one.one.one.one", 443, true) as SSLSocket
            ssl.sslParameters = ssl.sslParameters.apply {
                serverNames = listOf(javax.net.ssl.SNIHostName("one.one.one.one"))
            }
            ssl.soTimeout = 8000
            ssl.startHandshake()
            tcpDetail = "TLS ${ssl.session.protocol} to 1.1.1.1:443"
            ssl.close()
            true
        } catch (t: Throwable) {
            tcpDetail = "1.1.1.1:443 " + t.javaClass.simpleName + ": " + (t.message ?: "")
            Logs.w("Test", "tcp check failed: $tcpDetail")
            false
        }
        results += CheckResult("TCP / TLS", tcpOk, tcpDetail, System.currentTimeMillis() - t0)
        if (!tcpOk) return results

        // 2. DNS through the VPN's configured resolver.
        val t1 = System.currentTimeMillis()
        val addresses = try {
            InetAddress.getAllByName("example.com")
        } catch (t: Throwable) {
            emptyArray()
        }
        results += CheckResult(
            "DNS",
            addresses.isNotEmpty(),
            if (addresses.isEmpty()) "no answer" else addresses.joinToString(", ") { it.hostAddress ?: "?" },
            System.currentTimeMillis() - t1,
        )
        if (addresses.isEmpty()) return results

        // 3. TLS handshake with SNI through the split path.
        val t2 = System.currentTimeMillis()
        var detail = ""
        val ok = try {
            val target = addresses.firstOrNull { it.address.size == 4 } ?: addresses.first()
            val raw = Socket()
            raw.tcpNoDelay = true
            raw.connect(InetSocketAddress(target, 443), 8000)
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, null, null)
            val ssl = ctx.socketFactory.createSocket(raw, "example.com", 443, true) as SSLSocket
            ssl.sslParameters = ssl.sslParameters.apply {
                serverNames = listOf(javax.net.ssl.SNIHostName("example.com"))
            }
            ssl.soTimeout = 8000
            ssl.startHandshake()
            detail = "TLS ${ssl.session.protocol}"
            ssl.close()
            true
        } catch (t: Throwable) {
            detail = t.javaClass.simpleName + ": " + (t.message ?: "")
            Logs.w("Test", "sni check failed: $detail")
            false
        }
        results += CheckResult("SNI split", ok, detail, System.currentTimeMillis() - t2)
        return results
    }
}
