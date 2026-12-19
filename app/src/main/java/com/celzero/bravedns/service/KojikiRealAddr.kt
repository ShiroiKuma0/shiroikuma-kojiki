/*
 * Fork (白い熊 考直): real addresses for chosen names and apps while "Advanced DNS filtering"
 * (stand-in addresses, dns_alg) stays on for everything else.
 */
package com.celzero.bravedns.service

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.celzero.bravedns.customui.KojikiDiag
import java.util.concurrent.ConcurrentHashMap

/**
 * With stand-in addresses on, every A / AAAA answer is rewritten to an address of the engine's own
 * (100.64.0.0/10). An app that compares the address it resolved with one a peer names by itself
 * breaks on that: 白い熊 臨電話 registered at the stand-in of `sip.odorik.cz`, the server's 200 OK
 * named its route by the real address, the SIP stack found no connection to that address, opened a
 * new one by bare address, failed the certificate's name check, and every outgoing call was cut
 * after 10 s (2026-12-19).
 *
 * A rule names a name (it covers the names below it too) and the apps it holds for — every app, or
 * only those listed; or no name and some apps, for every lookup of those apps. A lookup a rule
 * covers is answered with the real addresses: [wants] sets `DNSOpts.NOALG`, and the engine (patch "alg: real addresses for a query
 * that asks for them") keeps the answer in its map all the same, so a connection to one of those
 * addresses is still tied to the name. Routing — WireGuard included — goes by uid and is not
 * touched.
 *
 * A rule bound to apps needs the lookup to arrive under the app's own uid. 臨電話's does (its SIP
 * stack resolves by itself; read off the trace 2026-12-19: uid 10249 for `sip.odorik.cz` and
 * `_sips._tcp.sip.odorik.cz`). An app that asks through Android's resolver may arrive under the
 * system resolver's uid instead, and then only a rule for every app covers it.
 *
 * Stored in the default preferences (one string, a rule per line: name, a tab, the packages), so
 * the app-settings export carries it; apps by package name.
 */
object KojikiRealAddr {

    /**
     * [name] and every name below it ("" = every name), for [apps] (empty = every app). A rule with
     * neither is none.
     */
    data class Rule(val name: String, val apps: Set<String>)

    const val KEY_RULES = "kojiki_real_addr_rules"
    // 0.5.8+123 had two separate lists; folded into rules once
    private const val KEY_NAMES_OLD = "kojiki_real_addr_names"
    private const val KEY_APPS_OLD = "kojiki_real_addr_apps"

    private val NAME = Regex("^[a-z0-9_]([a-z0-9_-]*[a-z0-9_])?(\\.[a-z0-9_]([a-z0-9_-]*[a-z0-9_])?)+$")

    @Volatile private var rules: List<Rule> = emptyList()
    private var prefs: SharedPreferences? = null

    // kept in a field: the preferences hold their listeners weakly
    private val listener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_RULES || key == KEY_NAMES_OLD || key == KEY_APPS_OLD) reload()
        }

    fun init(context: Context) {
        val sp = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        prefs = sp
        reload()
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun reload() {
        val sp = prefs ?: return
        if (sp.contains(KEY_NAMES_OLD) || sp.contains(KEY_APPS_OLD)) {
            // +123 (also an export written by it): each name for the listed apps; names alone hold
            // for every app; apps alone for every name
            val names = lines(sp.getString(KEY_NAMES_OLD, "")).mapNotNull { normalize(it) }
            val apps = lines(sp.getString(KEY_APPS_OLD, "")).toSet()
            val folded = if (names.isNotEmpty()) names.map { Rule(it, apps) } else if (apps.isNotEmpty()) listOf(Rule("", apps)) else emptyList()
            val merged = clean(parse(sp.getString(KEY_RULES, "")) + folded)
            rules = merged
            sp.edit().remove(KEY_NAMES_OLD).remove(KEY_APPS_OLD).putString(KEY_RULES, format(merged)).apply()
            KojikiDiag.log(KojikiDiag.Group.VPN, "real addresses: the two lists of +123 folded into ${describe(merged)}")
            return
        }
        rules = parse(sp.getString(KEY_RULES, ""))
    }

    private fun lines(s: String?): List<String> =
        s.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun parse(s: String?): List<Rule> =
        clean(
            s.orEmpty().split('\n').filter { it.isNotBlank() }.map { line ->
                val name = line.substringBefore('\t').trim()
                val apps = line.substringAfter('\t', "").split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                Rule(if (name == "*") "" else normalize(name) ?: "\u0000", apps)
            })

    private fun format(list: List<Rule>): String =
        list.joinToString("\n") { (it.name.ifEmpty { "*" }) + "\t" + it.apps.sorted().joinToString(",") }

    /** One rule per name (the apps of doubles joined; "every app" wins), no rule that says nothing. */
    private fun clean(list: List<Rule>): List<Rule> {
        val out = LinkedHashMap<String, Rule>()
        for (r in list) {
            if (r.name == "\u0000" || (r.name.isEmpty() && r.apps.isEmpty())) continue
            val had = out[r.name]
            out[r.name] =
                if (had == null) r
                else if (had.apps.isEmpty() || r.apps.isEmpty()) Rule(r.name, emptySet())
                else Rule(r.name, had.apps + r.apps)
        }
        return out.values.sortedBy { it.name }
    }

    private fun describe(list: List<Rule>): String =
        "${list.size} rule(s) " + list.map { (it.name.ifEmpty { "every name" }) + " → " + (if (it.apps.isEmpty()) "every app" else it.apps.sorted().toString()) }

    /** A name as it is stored — lower case, no trailing dot, no leading "*." — or null if it is none. */
    fun normalize(raw: String): String? {
        val n = raw.trim().lowercase().removePrefix("*.").trimEnd('.')
        return if (NAME.matches(n)) n else null
    }

    fun rules(): List<Rule> = rules

    fun save(list: List<Rule>) {
        val sp = prefs ?: return
        val cleaned = clean(list)
        rules = cleaned
        sp.edit().putString(KEY_RULES, format(cleaned)).apply()
        KojikiDiag.log(KojikiDiag.Group.VPN, "real addresses: saved — ${describe(cleaned)}")
    }

    private fun covers(rule: Rule, q: String): Boolean =
        rule.name.isEmpty() || q == rule.name || q.endsWith("." + rule.name)

    // one trace line per name and reason in ten minutes
    private val traced = ConcurrentHashMap<String, Long>()

    /** Whether the lookup of [fqdn] by [uid] is answered with the real addresses. */
    suspend fun wants(uid: Int, fqdn: String): Boolean {
        val list = rules
        if (list.isEmpty()) return false
        val q = fqdn.lowercase().trimEnd('.')
        val hits = list.filter { covers(it, q) }
        if (hits.isEmpty()) return false
        var why: String? = null
        val open = hits.firstOrNull { it.apps.isEmpty() }
        if (open != null) {
            why = "rule ${open.name}, every app"
        } else if (uid >= 0) {
            val pkgs = FirewallManager.getPackageNamesByUid(uid)
            for (r in hits) {
                val hit = pkgs.firstOrNull { it in r.apps } ?: continue
                why = "rule ${r.name.ifEmpty { "every name" }}, asked by $hit"
                break
            }
        }
        if (why == null) {
            // a name that is listed, asked by an app that is not: worth one line too
            trace("$fqdn|no", "real addresses: $fqdn (uid $uid) gets a stand-in — listed only for ${hits.flatMap { it.apps }.distinct().sorted()}")
            return false
        }
        trace("$fqdn|$why", "real addresses: $fqdn (uid $uid) keeps its real addresses — $why")
        return true
    }

    private fun trace(key: String, line: String) {
        if (!KojikiDiag.isOn(KojikiDiag.Group.VPN)) return
        val now = System.currentTimeMillis()
        val last = traced[key]
        if (last == null || now - last > 600_000L) {
            if (traced.size > 256) traced.clear()
            traced[key] = now
            KojikiDiag.log(KojikiDiag.Group.VPN, line)
        }
    }
}
