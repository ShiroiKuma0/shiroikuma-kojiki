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
import com.celzero.bravedns.customui.KojikiDiag
import org.json.JSONArray

/**
 * Fork (白い熊 考直): the apps of a WireGuard profile, each with a switch (白い熊, 2026-12-06).
 *
 * Upstream knows one thing about an app and a profile: a row in `ProxyApplicationMapping`, or no
 * row. Taking an app off a profile deletes the row, so the profile forgets the app and putting it
 * back means the full apps list and a search. This store adds the missing half: a **roster** per
 * profile — the apps that are listed under the profile's card, bound or not. A switch then binds
 * and unbinds in one tap and the row stays.
 *
 * [setBound] is the one path every switch takes — the row's switch, the full apps list, the
 * `SET_WG_APP` intent. It binds every package of the uid (routing is by uid) and then **closes
 * the app's open connections**: upstream changes the binding for new connections only, so an app
 * moved onto a profile kept talking over its old route until each connection happened to end.
 *
 * Stored by package name in prefs `kojiki_wg_roster` (no Room column): key `r:<proxyId>` holds the
 * packages, key `closed` the profiles whose list is folded. Carried per profile in the WireGuard
 * export; dropped with the profile (`WireguardManager.deleteConfig`).
 */
object KojikiWgApps {
    private const val PREFS = "kojiki_wg_roster"
    private const val KEY_CLOSED = "closed"
    const val REASON = "kojiki-wg-app"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(proxyId: String) = "r:$proxyId"

    fun roster(context: Context, proxyId: String): Set<String> =
        prefs(context).getStringSet(key(proxyId), emptySet())?.toSet() ?: emptySet()

    private fun store(context: Context, proxyId: String, packages: Set<String>) {
        val e = prefs(context).edit()
        if (packages.isEmpty()) e.remove(key(proxyId)) else e.putStringSet(key(proxyId), HashSet(packages))
        e.apply()
    }

    fun add(context: Context, proxyId: String, packages: Collection<String>) {
        val now = roster(context, proxyId)
        val next = now + packages.filter { it.isNotBlank() }
        if (next.size != now.size) store(context, proxyId, next)
    }

    fun remove(context: Context, proxyId: String, packages: Collection<String>) {
        val now = roster(context, proxyId)
        val next = now - packages.toSet()
        if (next.size != now.size) store(context, proxyId, next)
    }

    /** Drop the roster of [proxyId] — the profile was deleted. */
    fun forget(context: Context, proxyId: String) {
        val p = prefs(context)
        val closed = p.getStringSet(KEY_CLOSED, emptySet())?.toSet() ?: emptySet()
        p.edit().remove(key(proxyId)).putStringSet(KEY_CLOSED, HashSet(closed - proxyId)).apply()
    }

    fun isOpen(context: Context, proxyId: String): Boolean =
        prefs(context).getStringSet(KEY_CLOSED, emptySet())?.contains(proxyId) != true

    fun setOpen(context: Context, proxyId: String, open: Boolean) {
        val p = prefs(context)
        val closed = p.getStringSet(KEY_CLOSED, emptySet())?.toSet() ?: emptySet()
        p.edit().putStringSet(KEY_CLOSED, HashSet(if (open) closed - proxyId else closed + proxyId)).apply()
    }

    // ---- what a row shows -----------------------------------------------------------------------

    /**
     * One app under a profile's card.
     * [others] names the other WireGuard profiles the app is bound to; [destinations] is the
     * binding's destination list on one line ("" = the whole profile).
     */
    class Row(
        val packageName: String,
        val uid: Int,
        val label: String,
        val installed: Boolean,
        val bound: Boolean,
        val excluded: Boolean,       // firewall rule Exclude: outside the tunnel, a binding does nothing
        val proxyExcluded: Boolean,  // kept off every proxy (upstream's per-app setting)
        val others: List<String>,
        val destinations: String,
        // every WireGuard profile the app is bound to, in the order it uses them (KojikiWgOrder):
        // proxy id to name; the first one is its first choice
        val order: List<Pair<String, String>> = emptyList()
    )

    /** The rows of [proxyId]: its roster and every app bound to it right now; bound first, then by name. */
    suspend fun rows(context: Context, proxyId: String): List<Row> {
        val bound = ProxyManager.getAllSelectedApps().filter { it.proxyId == proxyId }.map { it.packageName }
        val all = LinkedHashSet<String>()
        all.addAll(bound)
        all.addAll(roster(context, proxyId))
        val out = ArrayList<Row>()
        for (pkg in all) {
            if (pkg.isBlank()) continue
            val info = FirewallManager.getAppInfoByPackage(pkg)
            if (info == null) {
                out.add(Row(pkg, -1, pkg, false, false, false, false, emptyList(), ""))
                continue
            }
            val uid = info.uid
            val others =
                ProxyManager.getProxyIdsForApp(uid)
                    .filter { it != proxyId && WireguardManager.isWgProxyId(it) }
                    .mapNotNull { id ->
                        id.removePrefix(ProxyManager.ID_WG_BASE).toIntOrNull()?.let { WireguardManager.getConfigName(it) }
                    }
                    .filter { it.isNotBlank() }
            out.add(
                Row(
                    pkg, uid, info.appName.ifBlank { pkg }, true,
                    ProxyManager.getProxyIdsForApp(uid, pkg).contains(proxyId),
                    FirewallManager.appStatus(uid) == FirewallManager.FirewallStatus.EXCLUDE,
                    FirewallManager.isAppExcludedFromProxy(uid),
                    others,
                    KojikiWgDestinations.summary(context, proxyId, pkg),
                    KojikiWgOrder.sort(
                        FirewallManager.getPackageNamesByUid(uid) + pkg,
                        ProxyManager.getProxyIdsForApp(uid).filter { WireguardManager.isWgProxyId(it) })
                        .map { id ->
                            id to (id.removePrefix(ProxyManager.ID_WG_BASE).toIntOrNull()
                                ?.let { WireguardManager.getConfigName(it) }?.ifBlank { id } ?: id)
                        }))
        }
        return out.sortedWith(compareByDescending<Row> { it.bound }.thenBy { it.label.lowercase() })
    }

    // ---- the switch -----------------------------------------------------------------------------

    enum class Result { ON, OFF, UNKNOWN_APP, PROXY_EXCLUDED }

    /** Whether [packageName] is bound to [proxyId] now. */
    suspend fun isBound(proxyId: String, packageName: String): Boolean {
        val info = FirewallManager.getAppInfoByPackage(packageName) ?: return false
        return ProxyManager.getProxyIdsForApp(info.uid, packageName).contains(proxyId)
    }

    /**
     * Bind ([on]) or unbind the app of [packageName] and every package that shares its uid, keep
     * them on the profile's roster, and close the app's open connections so that the change holds
     * from its next request. [why] names the caller in the trace.
     */
    suspend fun setBound(
        context: Context, proxyId: String, proxyName: String, packageName: String, on: Boolean, why: String
    ): Result {
        val info = FirewallManager.getAppInfoByPackage(packageName) ?: return Result.UNKNOWN_APP
        val uid = info.uid
        if (on && FirewallManager.isAppExcludedFromProxy(uid)) return Result.PROXY_EXCLUDED
        val packages = (FirewallManager.getPackageNamesByUid(uid) + packageName).distinct()
        for (pkg in packages) {
            val app = FirewallManager.getAppInfoByPackage(pkg) ?: continue
            if (on) ProxyManager.addProxyToApp(app.uid, app.packageName, proxyId, proxyName)
            else ProxyManager.removeProxyFromApp(app.uid, app.packageName, proxyId)
        }
        add(context, proxyId, packages)
        // what the engine answered is traced: on 2026-12-06 a page kept showing the old address
        // for a while after the switch, and nothing said whether a connection had been cut
        val closed =
            when (VpnController.kojikiCloseUid(uid, REASON)) {
                true -> "the engine closed its open connections"
                false -> "the engine had no open connection of it"
                null -> "no tunnel, nothing to close"
            }
        KojikiDiag.log(
            KojikiDiag.Group.VPN,
            "wireguard app: $packageName (uid $uid" +
                (if (packages.size > 1) ", ${packages.size} packages" else "") +
                ") ${if (on) "on" else "off"} $proxyName [$proxyId] by $why; $closed")
        return if (on) Result.ON else Result.OFF
    }

    /**
     * Set the order in which the app of [packageName] uses the profiles it is bound to, and close
     * its open connections so that the next ones are chosen by it.
     */
    suspend fun setOrder(context: Context, packageName: String, order: List<String>, names: String) {
        val info = FirewallManager.getAppInfoByPackage(packageName) ?: return
        val packages = (FirewallManager.getPackageNamesByUid(info.uid) + packageName).distinct()
        KojikiWgOrder.set(context, packages, order)
        val closed =
            when (VpnController.kojikiCloseUid(info.uid, REASON)) {
                true -> "the engine closed its open connections"
                false -> "the engine had no open connection of it"
                null -> "no tunnel, nothing to close"
            }
        KojikiDiag.log(
            KojikiDiag.Group.VPN, "wireguard app: $packageName (uid ${info.uid}) order of profiles: $names; $closed")
    }

    /** Take the app off the profile and off its list. */
    suspend fun drop(context: Context, proxyId: String, proxyName: String, packageName: String, why: String) {
        val info = FirewallManager.getAppInfoByPackage(packageName)
        if (info == null) {
            remove(context, proxyId, listOf(packageName))
            return
        }
        val packages = (FirewallManager.getPackageNamesByUid(info.uid) + packageName).distinct()
        setBound(context, proxyId, proxyName, packageName, false, why)
        remove(context, proxyId, packages)
    }

    // ---- export / import -------------------------------------------------------------------------

    fun exportFor(context: Context, proxyId: String): JSONArray = JSONArray(roster(context, proxyId).sorted())

    fun importFor(context: Context, proxyId: String, a: JSONArray?) {
        if (a == null) return
        val list = ArrayList<String>()
        for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotBlank() }?.let { list.add(it) }
        add(context, proxyId, list)
    }
}
