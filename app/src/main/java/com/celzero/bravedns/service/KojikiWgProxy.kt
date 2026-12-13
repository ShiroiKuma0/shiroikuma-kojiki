/*
 * Copyright 2026 RethinkDNS and its authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.celzero.bravedns.service

import android.content.Context
import android.util.Base64
import com.celzero.bravedns.R
import com.celzero.bravedns.customui.KojikiDiag
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Fork (白い熊 考直): the local proxy of a WireGuard profile (白い熊, 2026-12-06).
 *
 * Routing is by uid, so an app is on a profile whole or not at all. For "these tabs of the browser
 * through the profile, the others not", the app itself must choose per connection — and needs a
 * door to send the chosen ones to. This is that door: per profile, an HTTP proxy (CONNECT) on
 * `127.0.0.1:<port>` whose connections leave **through that profile and nowhere else**.
 *
 * The server is the engine's own (`intra/rnet/http.go`, never started by upstream's app), added
 * under the profile's proxy id — the engine bridges a server to the proxy of the same name — and
 * with user and password in its address. Why HTTP and not SOCKS5: the engine's SOCKS5 server
 * accepts only a plain TCP connection as its exit, which one dialled through WireGuard is not.
 *
 * **Fail closed, twice.** The server is removed with the profile's proxy (`GoVpnAdapter
 * .removeWgProxy`), so the port refuses; and every connection is asked for in
 * `BraveVPNService.svcRoute`, which refuses ([allows]) unless the engine reports the server
 * bridged to exactly its profile and that profile is on. There is no path to a direct exit.
 *
 * Prefs `kojiki_wg_proxy`: `on:<id>`, `port:<id>`, `user:<id>`, `pwd:<id>`. The password is never
 * exported. Who may be told the credentials: `KojikiGuardReceiver` (`KOJIKI_WG_PROXY`), only a
 * package on the proxy's own list ([allowed], key `allow:<id>`; 白い熊, 2026-12-07). Until
 * 0.5.8+064 that was the profile's list of apps, which gave a row with its switch off a second,
 * invisible meaning; [migrateAllowedOnce] carried those rows over.
 */
object KojikiWgProxy {
    private const val PREFS = "kojiki_wg_proxy"
    private const val PORT_BASE = 18470
    const val HOST = "127.0.0.1"
    const val TEST_HOST = "api.ipify.org"

    enum class State { OFF, UP, PROFILE_OFF, NO_VPN, FAILED }

    const val SPEED_HOST = "speed.cloudflare.com"
    private const val SPEED_BYTES = 3_000_000
    private const val SPEED_MAX_MS = 6_000L

    @Volatile private var onIds: Set<Int> = emptySet()
    // profiles whose server runs only for a measurement ([measure]), switch off
    private val probing = ConcurrentHashMap.newKeySet<Int>()
    private val up = ConcurrentHashMap<Int, Boolean>()
    private val errors = ConcurrentHashMap<Int, String>()
    private val lock = Mutex()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Read the switches; from the application's start, before the first engine. */
    fun load(context: Context) {
        val s = HashSet<Int>()
        for ((k, v) in prefs(context).all) {
            if (k.startsWith("on:") && v == true) k.substring(3).toIntOrNull()?.let { s.add(it) }
        }
        onIds = s
    }

    fun isOn(id: Int): Boolean = onIds.contains(id)

    fun setOn(context: Context, id: Int, on: Boolean) {
        prefs(context).edit().putBoolean("on:$id", on).commit()
        load(context)
    }

    fun port(context: Context, id: Int): Int {
        val p = prefs(context)
        val stored = p.getInt("port:$id", 0)
        if (stored in 1024..65535) return stored
        val port = (PORT_BASE + id).coerceIn(1024, 65535)
        p.edit().putInt("port:$id", port).apply()
        return port
    }

    fun setPort(context: Context, id: Int, port: Int) {
        if (port in 1024..65535) prefs(context).edit().putInt("port:$id", port).apply()
    }

    fun user(context: Context, id: Int): String = "kojiki$id"

    private fun random(n: Int): String {
        val abc = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val r = SecureRandom()
        return (1..n).map { abc[r.nextInt(abc.length)] }.joinToString("")
    }

    fun password(context: Context, id: Int): String {
        val p = prefs(context)
        p.getString("pwd:$id", null)?.takeIf { it.isNotEmpty() }?.let { return it }
        val fresh = random(24)
        p.edit().putString("pwd:$id", fresh).commit()
        return fresh
    }

    fun newPassword(context: Context, id: Int) {
        prefs(context).edit().putString("pwd:$id", random(24)).commit()
    }

    // ---- who may use the proxy -------------------------------------------------------------------

    /** The packages that may be told the address and password of profile [id]'s proxy. */
    fun allowed(context: Context, id: Int): Set<String> =
        prefs(context).getStringSet("allow:$id", emptySet())?.toSet() ?: emptySet()

    fun setAllowed(context: Context, id: Int, packages: Set<String>) {
        val clean = packages.filter { it.isNotBlank() }.toSet()
        val e = prefs(context).edit()
        if (clean.isEmpty()) e.remove("allow:$id") else e.putStringSet("allow:$id", HashSet(clean))
        e.commit()
    }

    fun allow(context: Context, id: Int, packages: Collection<String>) =
        setAllowed(context, id, allowed(context, id) + packages)

    fun disallow(context: Context, id: Int, packageName: String) =
        setAllowed(context, id, allowed(context, id) - packageName)

    private val migrateLock = Mutex()

    /**
     * Once: until 0.5.8+064 an app was allowed a proxy by standing on the profile's list of apps.
     * For every profile whose proxy switch is on, the apps listed there **with their switch off**
     * (listed, not bound — the only reason left to list them) move to the proxy's own list and
     * leave the list of apps. Bound apps stay where they are and are not allowed.
     */
    suspend fun migrateAllowedOnce(context: Context) = migrateLock.withLock {
        val m = context.applicationContext.getSharedPreferences("kojiki_migrations", Context.MODE_PRIVATE)
        if (m.getBoolean("wgproxy_allow_once_065", false)) return@withLock
        try {
            ProxyManager.load() // the bindings must be known, or every listed app reads as unbound
            WireguardManager.load(forceRefresh = false)
            for (map in WireguardManager.getAllMappings()) {
                if (!isOn(map.id)) continue
                val proxyId = serverId(map.id)
                val bound = ProxyManager.getAllSelectedApps().filter { it.proxyId == proxyId }.map { it.packageName }.toSet()
                val moved = KojikiWgApps.roster(context, proxyId) - bound
                if (moved.isEmpty()) continue
                allow(context, map.id, moved)
                KojikiWgApps.remove(context, proxyId, moved)
                trace("local proxy ${map.name}: allowed for ${moved.sorted().joinToString()} (carried over from the list of apps)")
            }
            m.edit().putBoolean("wgproxy_allow_once_065", true).apply()
        } catch (e: Exception) {
            trace("local proxy: carrying the allowed apps over failed — ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
        }
    }

    /** Drop everything of [id] — the profile was deleted. */
    fun forget(context: Context, id: Int) {
        prefs(context).edit().remove("on:$id").remove("port:$id").remove("user:$id").remove("pwd:$id")
            .remove("allow:$id").commit()
        up.remove(id)
        errors.remove(id)
        load(context)
    }

    /** The engine's id of the server of profile [id]: the profile's own proxy id (see the class note). */
    fun serverId(id: Int): String = ProxyManager.ID_WG_BASE + id

    private fun url(context: Context, id: Int): String =
        "http://${user(context, id)}:${password(context, id)}@$HOST:${port(context, id)}"

    /**
     * Asked by the engine for every connection a local proxy server takes (`svcRoute`): only a
     * server of ours, bridged to its own profile, while that profile and its switch are on.
     */
    fun allows(sid: String, pid: String): Boolean {
        if (sid != pid || !sid.startsWith(ProxyManager.ID_WG_BASE)) return false
        val id = sid.substring(ProxyManager.ID_WG_BASE.length).toIntOrNull() ?: return false
        if (!onIds.contains(id) && !probing.contains(id)) return false
        return WireguardManager.getConfigFilesById(id)?.isActive == true
    }

    fun state(id: Int): State = when {
        !isOn(id) -> State.OFF
        !VpnController.hasTunnel() -> State.NO_VPN
        WireguardManager.getConfigFilesById(id)?.isActive != true -> State.PROFILE_OFF
        up[id] == true -> State.UP
        else -> State.FAILED
    }

    fun error(id: Int): String = errors[id].orEmpty()

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.VPN, line)

    /**
     * Bring the server of profile [id] in line with its switch, through [engine] — which starts a
     * server for an address, removes it for null, and returns null or what went wrong.
     * [profileUp] says whether the profile's proxy is in the engine now.
     */
    suspend fun sync(
        context: Context, id: Int, profileUp: Boolean, why: String,
        engine: suspend (sid: String, url: String?) -> String?
    ) = lock.withLock {
        val name = WireguardManager.getConfigName(id).ifBlank { "#$id" }
        val want = isOn(id) && profileUp
        if (!want) {
            val was = up.remove(id) == true
            errors.remove(id)
            // nothing of ours to remove when the switch was never on
            if (was || isOn(id)) {
                val err = engine(serverId(id), null)
                if (was) trace("local proxy $name: removed ($why)${if (err != null) " — $err" else ""}")
            }
            return@withLock
        }
        val err = engine(serverId(id), url(context, id))
        if (err == null) {
            up[id] = true
            errors.remove(id)
            trace("local proxy $name: listening on $HOST:${port(context, id)}, bridged to ${serverId(id)} ($why)")
        } else {
            up.remove(id)
            errors[id] = err
            trace("local proxy $name: NOT started ($why) — $err")
        }
    }

    /** The switch was turned, or the address changed: apply it to the running engine. */
    suspend fun apply(context: Context, id: Int, why: String) {
        val profileUp = VpnController.hasTunnel() && WireguardManager.getConfigFilesById(id)?.isActive == true
        sync(context, id, profileUp, why) { sid, url -> VpnController.kojikiProxyServer(sid, url) }
    }

    /** The engine is gone: nothing listens any more. */
    fun onEngineGone() {
        up.clear()
    }

    // ---- test ------------------------------------------------------------------------------------

    class TestResult(val viaProxy: String, val direct: String, val viaOk: Boolean, val directOk: Boolean)

    private fun readHead(s: Socket): String {
        val sb = StringBuilder()
        val i = s.getInputStream()
        while (sb.length < 8192) {
            val c = i.read()
            if (c < 0) break
            sb.append(c.toChar())
            if (sb.endsWith("\r\n\r\n")) break
        }
        return sb.toString()
    }

    private fun askAddress(tls: SSLSocket): String {
        tls.soTimeout = 10_000
        tls.startHandshake()
        tls.getOutputStream().apply {
            write("GET / HTTP/1.0\r\nHost: $TEST_HOST\r\nUser-Agent: curl/8\r\nConnection: close\r\n\r\n".toByteArray())
            flush()
        }
        val text = tls.getInputStream().readBytes().toString(Charsets.UTF_8)
        val body = text.substringAfter("\r\n\r\n", "").trim()
        return body.lines().lastOrNull { it.isNotBlank() }?.trim()?.take(60).orEmpty()
    }

    /** [connectMs]: until the encrypted connection to the test host stood; [mbit]: download rate. */
    class Measure(val connectMs: Long, val mbit: Double, val error: String)

    /**
     * Measure profile [id] once, for "Compare" (the order of an app's profiles): the time to an
     * encrypted connection to [SPEED_HOST] through the profile, then a download of at most
     * 3 MB or 6 s. It goes through the profile's local proxy server; where that is switched
     * off the server is started for the measurement only and removed after it.
     */
    suspend fun measure(
        context: Context, id: Int, bytes: Int = SPEED_BYTES, maxMs: Long = SPEED_MAX_MS, label: String = "compare"
    ): Measure {
        val name = WireguardManager.getConfigName(id).ifBlank { "#$id" }
        if (!VpnController.hasTunnel()) return Measure(0, 0.0, context.getString(R.string.kojiki_wgproxy_no_vpn))
        if (WireguardManager.getConfigFilesById(id)?.isActive != true) {
            return Measure(0, 0.0, context.getString(R.string.kojiki_wgorder_profile_off))
        }
        val temp = up[id] != true
        if (temp) {
            val err = lock.withLock {
                probing.add(id)
                VpnController.kojikiProxyServer(serverId(id), url(context, id))
            }
            if (err != null) {
                probing.remove(id)
                trace("$label $name: the measuring server did not start — $err")
                return Measure(0, 0.0, context.getString(R.string.kojiki_wgproxy_failed, err))
            }
        }
        try {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val raw = Socket()
            raw.soTimeout = 10_000
            raw.connect(InetSocketAddress(HOST, port(context, id)), 4_000)
            val auth =
                Base64.encodeToString("${user(context, id)}:${password(context, id)}".toByteArray(), Base64.NO_WRAP)
            raw.getOutputStream().apply {
                write(
                    ("CONNECT $SPEED_HOST:443 HTTP/1.1\r\nHost: $SPEED_HOST:443\r\n" +
                        "Proxy-Authorization: Basic $auth\r\n\r\n").toByteArray())
                flush()
            }
            val status = readHead(raw).lineSequence().firstOrNull().orEmpty().trim()
            if (!status.contains(" 200")) {
                raw.close()
                trace("$label $name: refused — ${status.ifEmpty { "connection closed" }}")
                return Measure(
                    0, 0.0,
                    if (status.isEmpty()) context.getString(R.string.kojiki_wgproxy_err_closed)
                    else context.getString(R.string.kojiki_wgproxy_err_status, status.take(80)))
            }
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket(raw, SPEED_HOST, 443, true) as SSLSocket).use { tls ->
                tls.soTimeout = 10_000
                tls.startHandshake()
                val connectMs = android.os.SystemClock.elapsedRealtime() - t0
                tls.getOutputStream().apply {
                    write(
                        ("GET /__down?bytes=$bytes HTTP/1.1\r\nHost: $SPEED_HOST\r\n" +
                            "User-Agent: curl/8\r\nConnection: close\r\n\r\n").toByteArray())
                    flush()
                }
                val input = tls.getInputStream()
                val buf = ByteArray(32 * 1024)
                var total = 0L
                var first = 0L
                var last = 0L
                while (true) {
                    val n = try { input.read(buf) } catch (e: java.net.SocketTimeoutException) { -1 }
                    if (n < 0) break
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (first == 0L) first = now
                    last = now
                    total += n
                    if (now - first > maxMs) break
                }
                val ms = (last - first).coerceAtLeast(1)
                // a few bytes are an error page, not a download
                if (total < 50_000) {
                    trace("$label $name: connected in $connectMs ms, but only $total bytes came")
                    return Measure(connectMs, 0.0, context.getString(R.string.kojiki_wgorder_no_download))
                }
                val mbit = total * 8.0 / ms / 1000.0
                trace("$label $name: connected in $connectMs ms, $total bytes in $ms ms = ${"%.1f".format(mbit)} Mbit/s")
                return Measure(connectMs, mbit, "")
            }
        } catch (e: Exception) {
            trace("$label $name: failed — ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
            return Measure(0, 0.0, plain(context, e))
        } finally {
            if (temp) {
                lock.withLock {
                    // the switch may have been turned on meanwhile: then the server stays
                    if (up[id] != true) VpnController.kojikiProxyServer(serverId(id), null)
                    probing.remove(id)
                }
            }
        }
    }

    /**
     * The same measurement without a profile, for the home screen's speed check: kojiki's own
     * sockets leave outside the tunnel, so this is the line itself.
     */
    fun measureDirect(context: Context, bytes: Int, maxMs: Long): Measure {
        try {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val raw = Socket()
            raw.soTimeout = 10_000
            raw.connect(InetSocketAddress(SPEED_HOST, 443), 6_000)
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket(raw, SPEED_HOST, 443, true) as SSLSocket).use { tls ->
                tls.soTimeout = 10_000
                tls.startHandshake()
                val connectMs = android.os.SystemClock.elapsedRealtime() - t0
                tls.getOutputStream().apply {
                    write(
                        ("GET /__down?bytes=$bytes HTTP/1.1\r\nHost: $SPEED_HOST\r\n" +
                            "User-Agent: curl/8\r\nConnection: close\r\n\r\n").toByteArray())
                    flush()
                }
                val input = tls.getInputStream()
                val buf = ByteArray(32 * 1024)
                var total = 0L
                var first = 0L
                var last = 0L
                while (true) {
                    val n = try { input.read(buf) } catch (e: java.net.SocketTimeoutException) { -1 }
                    if (n < 0) break
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (first == 0L) first = now
                    last = now
                    total += n
                    if (now - first > maxMs) break
                }
                val ms = (last - first).coerceAtLeast(1)
                if (total < 50_000) {
                    trace("speed check direct: connected in $connectMs ms, but only $total bytes came")
                    return Measure(connectMs, 0.0, context.getString(R.string.kojiki_wgorder_no_download))
                }
                val mbit = total * 8.0 / ms / 1000.0
                trace("speed check direct: connected in $connectMs ms, $total bytes in $ms ms = ${"%.1f".format(mbit)} Mbit/s")
                return Measure(connectMs, mbit, "")
            }
        } catch (e: Exception) {
            trace("speed check direct: failed — ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
            return Measure(0, 0.0, plain(context, e))
        }
    }

    /** What went wrong, in words for the dialog; the trace keeps the exception itself. */
    private fun plain(context: Context, e: Exception): String {
        val msg = e.message.orEmpty()
        val res =
            when {
                e is java.net.ConnectException && msg.contains("ECONNREFUSED") -> R.string.kojiki_wgproxy_err_refused
                e is java.net.SocketTimeoutException || msg.contains("ETIMEDOUT") -> R.string.kojiki_wgproxy_err_timeout
                e is java.net.UnknownHostException -> R.string.kojiki_wgproxy_err_dns
                e is java.net.ConnectException -> R.string.kojiki_wgproxy_err_unreachable
                else -> 0
            }
        return if (res != 0) context.getString(res)
        else context.getString(R.string.kojiki_wgproxy_err_other, "${e.javaClass.simpleName}: $msg".take(120))
    }

    /**
     * Ask an address-check host for the address it sees — once through the local proxy of [id],
     * once directly (the app's own connections do not go through the tunnel). Each side is the
     * address, or what went wrong in plain words.
     */
    fun test(context: Context, id: Int): TestResult {
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        var viaRaw = ""
        var directRaw = ""
        val via =
            try {
                val raw = Socket()
                raw.soTimeout = 10_000
                raw.connect(InetSocketAddress(HOST, port(context, id)), 4_000)
                val auth =
                    Base64.encodeToString(
                        "${user(context, id)}:${password(context, id)}".toByteArray(), Base64.NO_WRAP)
                raw.getOutputStream().apply {
                    write(
                        ("CONNECT $TEST_HOST:443 HTTP/1.1\r\nHost: $TEST_HOST:443\r\n" +
                            "Proxy-Authorization: Basic $auth\r\n\r\n").toByteArray())
                    flush()
                }
                val head = readHead(raw)
                val status = head.lineSequence().firstOrNull().orEmpty().trim()
                if (!status.contains(" 200")) {
                    raw.close()
                    viaRaw = "refused: " + status.ifEmpty { "connection closed" }
                    when {
                        status.contains(" 407") -> context.getString(R.string.kojiki_wgproxy_err_password)
                        status.isEmpty() -> context.getString(R.string.kojiki_wgproxy_err_closed)
                        else -> context.getString(R.string.kojiki_wgproxy_err_status, status.take(80))
                    }
                } else {
                    (factory.createSocket(raw, TEST_HOST, 443, true) as SSLSocket).use { askAddress(it) }
                        .ifEmpty { context.getString(R.string.kojiki_wgproxy_err_closed) }
                }
            } catch (e: Exception) {
                viaRaw = "failed: ${e.javaClass.simpleName}: ${e.message.orEmpty()}"
                plain(context, e)
            }
        val direct =
            try {
                val raw = Socket()
                raw.connect(InetSocketAddress(TEST_HOST, 443), 6_000)
                (factory.createSocket(raw, TEST_HOST, 443, true) as SSLSocket).use { askAddress(it) }
                    .ifEmpty { context.getString(R.string.kojiki_wgproxy_err_closed) }
            } catch (e: Exception) {
                directRaw = "failed: ${e.javaClass.simpleName}: ${e.message.orEmpty()}"
                plain(context, e)
            }
        val name = WireguardManager.getConfigName(id).ifBlank { "#$id" }
        trace("local proxy $name: test — through the proxy: ${viaRaw.ifEmpty { via }}; direct: ${directRaw.ifEmpty { direct }}")
        return TestResult(via, direct, viaRaw.isEmpty(), directRaw.isEmpty())
    }
}
