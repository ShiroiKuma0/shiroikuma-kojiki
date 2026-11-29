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
import java.net.InetAddress
import org.json.JSONObject

/**
 * Fork (白い熊 考直): "this app uses this WireGuard profile only for these destinations"
 * (白い熊, 2026-11-29).
 *
 * A binding of an app to a profile can carry a list of address prefixes. With a list, only the
 * app's connections to those destinations see the profile; for every other destination — and for
 * its DNS lookups, which carry no destination — the app is treated as not bound to it: the profile
 * is left out of the list handed to the engine and **its Lockdown does not count**, so that
 * traffic leaves as it would without the binding, also while WireGuard is down. An empty list
 * means the whole profile, as before.
 *
 * Why: one profile with one key ("wg96-finaltek-fulltunnel", 0.0.0.0/0, Lockdown on) serves
 * Termux as a full tunnel and 白い熊 自由作業盤 for 10.9.0.0/24 only — its ssh to the PC goes
 * through the hub from 10.9.0.3 while its API calls and downloads do not. A second profile with
 * the same key cannot do that: the hub knows one peer per key and the two would steal each
 * other's sessions.
 *
 * Stored by package name and profile id in prefs `kojiki_wg_destinations` (no Room column), and
 * carried per profile in the WireGuard export. The check is in
 * `WireguardManager.getAllPossibleConfigIdsForApp` — re-check it after every rebase.
 */
object KojikiWgDestinations {
    private const val PREFS = "kojiki_wg_destinations"

    private class Prefix(val bytes: ByteArray, val bits: Int) {
        fun holds(a: ByteArray): Boolean {
            if (a.size != bytes.size) return false
            var left = bits
            var i = 0
            while (left >= 8) {
                if (a[i] != bytes[i]) return false
                i++
                left -= 8
            }
            if (left == 0) return true
            val mask = (0xFF shl (8 - left)) and 0xFF
            return (a[i].toInt() and mask) == (bytes[i].toInt() and mask)
        }
    }

    // "<proxyId>|<package>" -> prefixes; read once, replaced whole on every write
    @Volatile private var rules: Map<String, List<Prefix>> = emptyMap()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(proxyId: String, pkg: String) = "$proxyId|$pkg"

    /** Read the store; from the application's start, before the first flow. */
    fun load(context: Context) {
        val m = HashMap<String, List<Prefix>>()
        for ((k, v) in prefs(context).all) {
            val list = parse(v as? String ?: continue) ?: continue
            if (list.isNotEmpty()) m[k] = list
        }
        rules = m
    }

    /** A literal address as bytes, or null; never a name lookup. */
    private fun literal(s: String): ByteArray? {
        val t = s.trim().removePrefix("[").removeSuffix("]")
        if (t.isEmpty()) return null
        if (t.contains(':')) {
            if (!t.all { it.isLetterOrDigit() || it == ':' || it == '.' }) return null
            return try { InetAddress.getByName(t).address } catch (_: Exception) { null }
        }
        val parts = t.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for (i in 0 until 4) {
            val n = parts[i].toIntOrNull() ?: return null
            if (n !in 0..255 || parts[i].length > 3) return null
            out[i] = n.toByte()
        }
        return out
    }

    private fun parsePrefix(line: String): Prefix? {
        val slash = line.indexOf('/')
        val addr = literal(if (slash < 0) line else line.substring(0, slash)) ?: return null
        val max = addr.size * 8
        val bits = if (slash < 0) max else line.substring(slash + 1).trim().toIntOrNull() ?: return null
        if (bits !in 0..max) return null
        return Prefix(addr, bits)
    }

    private fun lines(text: String): List<String> =
        text.split('\n', ',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }

    /** The prefixes of [text] (one per line; commas and spaces separate too), or null if one does not parse. */
    private fun parse(text: String): List<Prefix>? {
        val out = ArrayList<Prefix>()
        for (l in lines(text)) out.add(parsePrefix(l) ?: return null)
        return out
    }

    /** The first entry of [text] that is not a prefix, or null when all are. */
    fun firstInvalid(text: String): String? = lines(text).firstOrNull { parsePrefix(it) == null }

    /** The stored list as text, one prefix per line; "" when the binding is unrestricted. */
    fun text(context: Context, proxyId: String, pkg: String): String =
        prefs(context).getString(key(proxyId, pkg), "").orEmpty()

    /** The stored list on one line, for a row: "10.9.0.0/24, 192.0.2.1". */
    fun summary(context: Context, proxyId: String, pkg: String): String =
        lines(text(context, proxyId, pkg)).joinToString(", ")

    /** Store [text] (blank = unrestricted). Returns false, storing nothing, if it does not parse. */
    fun set(context: Context, proxyId: String, pkg: String, text: String): Boolean {
        val clean = lines(text)
        if (clean.any { parsePrefix(it) == null }) return false
        val e = prefs(context).edit()
        if (clean.isEmpty()) e.remove(key(proxyId, pkg)) else e.putString(key(proxyId, pkg), clean.joinToString("\n"))
        e.commit()
        load(context)
        return true
    }

    /** Drop every list of [proxyId] — the profile was deleted. */
    fun forget(context: Context, proxyId: String) {
        val p = prefs(context)
        val e = p.edit()
        for (k in p.all.keys) if (k.startsWith("$proxyId|")) e.remove(k)
        e.commit()
        load(context)
    }

    /**
     * Whether [proxyId] is to be left out for this connection: one of the app's [packages] has a
     * list for the profile and [ip] is outside it. A connection without a literal destination
     * (a DNS lookup) is outside every list.
     */
    fun leavesOut(proxyId: String, packages: Collection<String>, ip: String): Boolean {
        val all = rules
        if (all.isEmpty()) return false
        var listed: List<Prefix>? = null
        for (pkg in packages) {
            listed = all[key(proxyId, pkg)]
            if (listed != null) break
        }
        if (listed == null) return false
        val addr = literal(ip) ?: return true
        // an IPv4 destination that arrives v4-mapped is the IPv4 address
        val a =
            if (addr.size == 16 && (0 until 10).all { addr[it].toInt() == 0 } &&
                addr[10] == 0xFF.toByte() && addr[11] == 0xFF.toByte()) addr.copyOfRange(12, 16)
            else addr
        return listed.none { it.holds(a) }
    }

    fun hasAny(): Boolean = rules.isNotEmpty()

    // ---- export / import -------------------------------------------------------------------------

    /** `{package: "prefix\nprefix"}` for one profile. */
    fun exportFor(context: Context, proxyId: String): JSONObject {
        val o = JSONObject()
        for ((k, v) in prefs(context).all) {
            if (k.startsWith("$proxyId|") && v is String) o.put(k.substring(proxyId.length + 1), v)
        }
        return o
    }

    fun importFor(context: Context, proxyId: String, o: JSONObject?) {
        if (o == null) return
        val e = prefs(context).edit()
        for (pkg in o.keys()) {
            val text = o.optString(pkg)
            if (text.isNotBlank() && parse(text) != null) e.putString(key(proxyId, pkg), lines(text).joinToString("\n"))
        }
        e.commit()
        load(context)
    }
}
