/*
 * Fork (白い熊 考直): the car link — kojiki joins the car's Wi-Fi and carries 白い熊 車's
 * Android Auto connection.
 */
package com.celzero.bravedns.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.MacAddress
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Bundle
import com.celzero.bravedns.customui.KojikiDiag
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking

/**
 * Why this exists. 白い熊 車 reaches the car over wireless Android Auto: it joins the car's own
 * access point (a `WifiNetworkSpecifier` request) and binds a TCP socket to that network. For an
 * app inside a VPN built without `allowBypass` — ours — Android refuses that bind with EPERM, so
 * 白い熊 車 could only connect while excluded from the VPN (2026-12-18). Kojiki's own uid is
 * outside its VPN, so kojiki makes the request and the bound connection, and hands 白い熊 車 a
 * door on 127.0.0.1 (loopback never enters the tun, so no rule of ours touches it).
 *
 * Contract v1 (agreed with the Kuruma chat, 2026-12-19) — control through
 * `KojikiCarLinkProvider` (`status` / `join` / `release`), data through the relay: the caller
 * connects to `relay_host:relay_port`, writes one line `<session> <ip> <port>\n`, reads one line
 * `OK\n` or `ERR <code> <text>\n`, and after `OK` both directions are raw bytes (TLS between
 * 白い熊 車 and the car — we carry ciphertext).
 *
 * The session ends on `release`, when an established relayed connection closes, when no relay
 * connection came within [IDLE_MS] of the join, when the car's network is lost, and when the VPN
 * stops. It lives beside the engine: a recycle or a change of profile does not touch it.
 *
 * The password is never traced and never stored; the session id opens the relay and lives in
 * memory only.
 */
object KojikiCarLink {
    const val VERSION = 1
    private const val IDLE_MS = 90_000L
    private const val CONNECT_MS = 10_000
    private const val LINE_MS = 5_000
    private const val LINE_MAX = 256
    private const val BUF = 64 * 1024
    private const val PROGRESS_MS = 30_000L
    private const val SELF_CHECK_MS = 2_000

    // The literal IPv4 loopback. `InetAddress.getLoopbackAddress()` is "::1" on Android, and a
    // door bound there refuses the 127.0.0.1 the contract names (2026-12-20: three joins in the
    // car, not one connection reached the relay).
    private val LOOPBACK4: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

    private class Session(
        val id: String,
        val network: Network,
        val callback: ConnectivityManager.NetworkCallback,
        val local: Inet4Address,
        val prefix: Int,
        val server: ServerSocket,
        val startedAt: Long = System.currentTimeMillis()
    ) {
        @Volatile var inner: Socket? = null // 白い熊 車's side
        @Volatile var outer: Socket? = null // the car's side
        @Volatile var established = false
        val up = AtomicLong() // bytes to the car
        val down = AtomicLong() // bytes from the car
        val ended = AtomicReference<String?>() // what ended the relayed connection first
    }

    private val lock = Any()
    @Volatile private var session: Session? = null
    @Volatile private var joining: CompletableFuture<*>? = null

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.CAR_LINK, line)

    private fun answer(ok: Boolean, error: String?, message: String): Bundle =
        Bundle().apply {
            putBoolean("ok", ok)
            putInt("version", VERSION)
            if (error != null) putString("error", error)
            putString("message", message)
        }

    private fun fail(error: String, message: String): Bundle {
        trace("join failed: $error — $message")
        return answer(false, error, message)
    }

    fun refused(why: String): Bundle {
        trace("refused: $why")
        return answer(false, "refused", why)
    }

    fun status(uid: Int): Bundle {
        val up = VpnController.hasTunnel()
        val inVpn = up && runCatching {
            runBlocking { FirewallManager.appStatus(uid) } != FirewallManager.FirewallStatus.EXCLUDE
        }.getOrDefault(false)
        trace("status: tunnel_up=$up caller_in_vpn=$inVpn (uid $uid)")
        return answer(true, null, "tunnel up: $up, caller in the VPN: $inVpn").apply {
            putBoolean("tunnel_up", up)
            putBoolean("caller_in_vpn", inVpn)
        }
    }

    /** Blocks until the phone has an IPv4 address on the car's network, or fails. Binder thread. */
    fun join(context: Context, extras: Bundle?): Bundle {
        val ctx = context.applicationContext
        val ssid = extras?.getString("ssid").orEmpty()
        val password = extras?.getString("password").orEmpty()
        val bssid = extras?.getString("bssid")?.takeIf { it.isNotEmpty() }
        val security = extras?.getString("security") ?: "WPA2_PERSONAL"
        val matchBssid = extras?.getBoolean("match_bssid", true) ?: true
        val timeoutMs = (extras?.getInt("timeout_ms", 40_000) ?: 40_000).coerceIn(5_000, 120_000)

        if (ssid.isEmpty()) return fail("bad-credentials", "no SSID given")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return fail("unavailable", "the car link needs Android 10 or newer")
        }
        if (!VpnController.hasTunnel()) return fail("not-running", "kojiki's VPN is not running")
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
            ?: return fail("unavailable", "no connectivity service")
        val wifi = ctx.getSystemService(WifiManager::class.java)
        if (wifi?.isWifiEnabled != true) return fail("wifi-off", "Wi-Fi is turned off on the phone")

        release(null, "replaced by a new join")
        trace("join: \"$ssid\" ($security, bssid ${if (bssid != null && matchBssid) "given" else "not used"}, ${timeoutMs / 1000} s)")

        val specifier = try {
            WifiNetworkSpecifier.Builder().setSsid(ssid).apply {
                if (matchBssid && bssid != null) setBssid(MacAddress.fromString(bssid))
                when (security) {
                    "OPEN" -> Unit
                    // a transition-mode access point accepts a WPA2 passphrase
                    "WPA2_PERSONAL", "WPA2_WPA3_PERSONAL" -> setWpa2Passphrase(password)
                    "WPA3_PERSONAL" -> setWpa3Passphrase(password)
                    else -> throw IllegalArgumentException("security mode $security is not supported")
                }
            }.build()
        } catch (e: IllegalArgumentException) {
            return fail("bad-credentials", "unusable credentials: ${e.message}")
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()

        // null = not found or declined
        val result = CompletableFuture<Pair<Network, LinkProperties>?>()
        var seen: Network? = null
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) {
                trace("join: the car's Wi-Fi is available as $n")
                seen = n
                cm.getLinkProperties(n)?.let { if (ipv4(it) != null) result.complete(n to it) }
            }

            // onAvailable can come before the DHCP answer; wait for an IPv4 address
            override fun onLinkPropertiesChanged(n: Network, lp: LinkProperties) {
                if (n == seen && ipv4(lp) != null) result.complete(n to lp)
            }

            override fun onUnavailable() {
                result.complete(null)
            }

            override fun onLost(n: Network) {
                if (n != seen) return
                if (!result.isDone) {
                    seen = null
                    return
                }
                val s = session
                if (s != null && s.network == n) release(s.id, "the car's network was lost")
            }
        }
        joining = result
        try {
            cm.requestNetwork(request, cb, timeoutMs)
        } catch (e: Exception) {
            return fail("unavailable", "Android refused the network request: ${e.message}")
        }
        val got = try {
            result.get(timeoutMs + 5_000L, TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.CancellationException) {
            // a release without a session, or the VPN stopping, while the join still waited
            runCatching { cm.unregisterNetworkCallback(cb) }
            return fail("unavailable", "cancelled")
        } catch (e: Exception) {
            runCatching { cm.unregisterNetworkCallback(cb) }
            return fail("timeout", "no address on \"$ssid\" after ${timeoutMs / 1000} s")
        } finally {
            joining = null
        }
        if (got == null) {
            runCatching { cm.unregisterNetworkCallback(cb) }
            return fail("unavailable", "network \"$ssid\" not found, or the connection request was declined")
        }
        val (network, lp) = got
        val link = lp.linkAddresses.firstOrNull { it.address is Inet4Address }
        val local = link?.address as? Inet4Address
        if (link == null || local == null) {
            runCatching { cm.unregisterNetworkCallback(cb) }
            return fail("unavailable", "no IPv4 address on \"$ssid\"")
        }
        val gateway = lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) lp.dhcpServerAddress else null

        val server = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(LOOPBACK4, 0), 4)
            }
        } catch (e: Exception) {
            runCatching { cm.unregisterNetworkCallback(cb) }
            return fail("unavailable", "the relay port could not be opened: ${e.message}")
        }
        val relayHost = server.inetAddress?.hostAddress ?: "127.0.0.1"
        // A dead door is to be seen here, at the join, and not in the car.
        val doorError = selfCheck(server)
        if (doorError != null) {
            runCatching { server.close() }
            runCatching { cm.unregisterNetworkCallback(cb) }
            return fail("unavailable", "the relay door on $relayHost:${server.localPort} is not reachable: $doorError")
        }
        trace("join: relay door on $relayHost:${server.localPort} is reachable")
        val id = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val s = Session(id, network, cb, local, link.prefixLength, server)
        synchronized(lock) { session = s }
        if (!VpnController.hasTunnel()) {
            release(id, "the VPN stopped during the join")
            return fail("not-running", "kojiki's VPN is not running")
        }
        thread(name = "kojikiCarLinkAccept", isDaemon = true) { accept(s) }
        thread(name = "kojikiCarLinkIdle", isDaemon = true) {
            runCatching { Thread.sleep(IDLE_MS) }
            if (session === s && !s.established) release(id, "no relay connection within ${IDLE_MS / 1000} s")
        }
        val message = "joined \"$ssid\" as ${local.hostAddress}/${link.prefixLength}, gateway ${gateway?.hostAddress ?: "unknown"}; relay on $relayHost:${server.localPort}"
        trace("join: $message (session ${id.take(4)}…)")
        return answer(true, null, message).apply {
            putString("session", id)
            putString("local_address", local.hostAddress)
            if (gateway != null) putString("gateway", gateway.hostAddress)
            putString("relay_host", relayHost)
            putInt("relay_port", server.localPort)
        }
    }

    fun release(extras: Bundle?): Bundle {
        val id = extras?.getString("session")?.takeIf { it.isNotEmpty() }
        // without a session: whatever the caller has — a join still waiting, and any session
        val waiting = id == null && joining?.cancel(true) == true
        val had = session?.let { id == null || it.id == id } == true
        if (had) release(id, "released by the caller")
        if (waiting) trace("release: a waiting join was cancelled")
        return answer(true, null, if (had || waiting) "released" else "nothing to release")
    }

    /** The VPN is stopping: the car link goes with it. */
    fun onVpnStopped() {
        joining?.cancel(true)
        release(null, "the VPN stopped")
    }

    /** Ends the session [id] (any session when null). Idempotent. */
    private fun release(id: String?, why: String) {
        val s = synchronized(lock) {
            val cur = session ?: return
            if (id != null && cur.id != id) return
            session = null
            cur
        }
        runCatching { s.server.close() }
        runCatching { s.inner?.close() }
        runCatching { s.outer?.close() }
        runCatching {
            appContext?.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(s.callback)
        }
        val secs = (System.currentTimeMillis() - s.startedAt) / 1000
        trace("session ${s.id.take(4)}… ended after $secs s: $why (to the car ${s.up.get()} B, from the car ${s.down.get()} B)")
    }

    @Volatile private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun accept(s: Session) {
        while (session === s) {
            val c = try {
                s.server.accept()
            } catch (e: Exception) {
                return
            }
            thread(name = "kojikiCarLinkRelay", isDaemon = true) { serve(s, c) }
        }
    }

    /**
     * One connection from ourselves to the relay's own address, taken off the queue again at
     * once. Null when the door answers, else what went wrong.
     */
    private fun selfCheck(server: ServerSocket): String? =
        try {
            Socket().use { it.connect(InetSocketAddress(server.inetAddress, server.localPort), SELF_CHECK_MS) }
            server.soTimeout = SELF_CHECK_MS
            runCatching { server.accept().close() }
            server.soTimeout = 0
            null
        } catch (e: Exception) {
            "${e.javaClass.simpleName}: ${e.message}"
        }

    private fun serve(s: Session, c: Socket) {
        var keep = false
        var car: Socket? = null
        trace("relay: a connection came in from port ${c.port}")
        try {
            c.soTimeout = LINE_MS
            val line = readLine(c.getInputStream())
            val parts = line?.split(' ')
            // a wrong or unknown session gets no answer at all
            if (parts == null || parts.isEmpty() || !sameId(parts[0], s.id)) {
                trace("relay: a connection without the session was closed")
                return
            }
            val out = c.getOutputStream()
            val port = parts.getOrNull(2)?.toIntOrNull()
            if (parts.size != 3 || port == null || port !in 1..65535) {
                err(out, "bad-request", "expected: <session> <ip> <port>")
                return
            }
            trace("relay: asked for ${parts[1]}:$port")
            val address = literal4(parts[1])
            if (address == null || !sameSubnet(address, s.local, s.prefix)) {
                err(out, "bad-address", "${parts[1]} is not an IPv4 address on the car's network")
                return
            }
            if (s.established || s.outer != null) {
                err(out, "failed", "a relayed connection is already open")
                return
            }
            val t0 = System.currentTimeMillis()
            val link = try {
                s.network.socketFactory.createSocket().also {
                    it.tcpNoDelay = true
                    it.connect(InetSocketAddress(address, port), CONNECT_MS)
                }
            } catch (e: Exception) {
                val code = when {
                    e is SocketTimeoutException -> "timeout"
                    e is NoRouteToHostException || e.message?.contains("unreachable", true) == true -> "unreachable"
                    e is ConnectException -> "refused"
                    else -> "failed"
                }
                err(out, code, "${address.hostAddress}:$port after ${System.currentTimeMillis() - t0} ms: ${e.message}")
                return
            }
            car = link
            val connectMs = System.currentTimeMillis() - t0
            if (session !== s) {
                trace("relay: connected to the car in $connectMs ms, but the session had ended meanwhile")
                return
            }
            s.inner = c
            s.outer = link
            s.established = true
            c.soTimeout = 0
            c.tcpNoDelay = true
            out.write("OK\n".toByteArray())
            out.flush()
            trace("relay: connected to the car at ${address.hostAddress}:$port in $connectMs ms (from ${link.localAddress?.hostAddress}:${link.localPort})")
            keep = true
            val began = System.currentTimeMillis()
            thread(name = "kojikiCarLinkProgress", isDaemon = true) {
                while (session === s && s.ended.get() == null) {
                    runCatching { Thread.sleep(PROGRESS_MS) }
                    if (session !== s || s.ended.get() != null) break
                    trace("relay: after ${(System.currentTimeMillis() - began) / 1000} s — to the car ${s.up.get()} B, from the car ${s.down.get()} B")
                }
            }
            val t = thread(name = "kojikiCarLinkDown", isDaemon = true) {
                pump(link.getInputStream(), out, s.down, "the car", "白い熊 車", s, began)
                runCatching { c.close() }
                runCatching { link.close() }
            }
            pump(c.getInputStream(), link.getOutputStream(), s.up, "白い熊 車", "the car", s, began)
            runCatching { c.close() }
            runCatching { link.close() }
            runCatching { t.join(2_000) }
            release(s.id, "the relayed connection closed — ${s.ended.get() ?: "cause unknown"}")
        } catch (e: Exception) {
            trace("relay: ${e.javaClass.simpleName}: ${e.message}")
            if (keep) release(s.id, "the relayed connection failed")
        } finally {
            if (!keep) {
                runCatching { c.close() }
                runCatching { car?.close() }
                // an attempt that died between the connect and the OK must not bar the next one
                if (car != null && s.outer === car) {
                    s.outer = null
                    s.inner = null
                    s.established = false
                }
            }
        }
    }

    private fun err(out: OutputStream, code: String, text: String) {
        trace("relay: ERR $code $text")
        runCatching {
            out.write("ERR $code ${text.replace('\n', ' ')}\n".toByteArray())
            out.flush()
        }
    }

    /** Carries [from] to [to]; records in [Session.ended] what stopped it, if it was the first. */
    private fun pump(
        from: InputStream,
        to: OutputStream,
        count: AtomicLong,
        source: String,
        sink: String,
        s: Session,
        began: Long
    ) {
        val buf = ByteArray(BUF)
        var first = true
        var writing = false
        val why = try {
            while (true) {
                writing = false
                val n = from.read(buf)
                if (n < 0) break
                if (first) {
                    first = false
                    trace("relay: first bytes from $source after ${System.currentTimeMillis() - began} ms ($n B)")
                }
                writing = true
                to.write(buf, 0, n)
                to.flush()
                count.addAndGet(n.toLong())
            }
            "$source closed its side"
        } catch (e: Exception) {
            val where = if (writing) "writing to $sink" else "reading from $source"
            "${e.javaClass.simpleName} while $where: ${e.message}"
        }
        s.ended.compareAndSet(null, why)
    }

    // Byte by byte, so that nothing after the line is taken from the stream.
    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length <= LINE_MAX) {
            val b = input.read()
            if (b < 0) return null
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
        }
        return null
    }

    private fun sameId(a: String, b: String): Boolean =
        java.security.MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private val V4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    /** A literal IPv4 address only — nothing here may cause a name lookup. */
    private fun literal4(text: String): Inet4Address? {
        val m = V4.matchEntire(text) ?: return null
        val bytes = m.groupValues.drop(1).map { it.toInt() }
        if (bytes.any { it > 255 }) return null
        return InetAddress.getByAddress(ByteArray(4) { bytes[it].toByte() }) as? Inet4Address
    }

    private fun sameSubnet(a: Inet4Address, b: Inet4Address, prefix: Int): Boolean {
        fun bits(x: Inet4Address) = x.address.fold(0) { acc, v -> (acc shl 8) or (v.toInt() and 0xff) }
        if (prefix <= 0) return true
        val mask = if (prefix >= 32) -1 else (-1 shl (32 - prefix))
        return (bits(a) and mask) == (bits(b) and mask)
    }

    private fun ipv4(lp: LinkProperties) = lp.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address }
}
