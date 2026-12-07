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
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

/**
 * Fork (白い熊 考直): the order of the WireGuard profiles an app is bound to (白い熊, 2026-12-07).
 *
 * An app bound to several profiles uses the first one in the list handed to the engine that is up
 * and has a route, and the next one only when that fails. Upstream's list came in the order the
 * bindings happened to sit in memory — nothing showed it and nothing set it. Here the order is
 * the user's: first choice, then the fallbacks. A profile without a place comes after the placed
 * ones, by its number, so the order is the same every time even when none was set.
 *
 * Applied in `WireguardManager.getAllPossibleConfigIdsForApp` — re-check it after every rebase.
 * The engine remembers its choice per app and destination for a while, so a change holds for new
 * destinations at once and for known ones when that memory runs out or the connection fails.
 *
 * Prefs `kojiki_wg_order`: key = package name, value = proxy ids, first choice first ("wg3,wg5").
 */
object KojikiWgOrder {
    private const val PREFS = "kojiki_wg_order"
    private val orders = ConcurrentHashMap<String, List<String>>()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** From the application's start, before the first flow. */
    fun load(context: Context) {
        orders.clear()
        for ((k, v) in prefs(context).all) {
            val ids = (v as? String)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            if (ids.isNotEmpty()) orders[k] = ids
        }
    }

    private fun number(proxyId: String): Int =
        proxyId.removePrefix(ProxyManager.ID_WG_BASE).toIntOrNull() ?: Int.MAX_VALUE

    /** [ids] in the order set for the app of [packages]; unplaced ones after, by number. */
    fun sort(packages: List<String>, ids: List<String>): List<String> {
        if (ids.size < 2) return ids
        val order = packages.firstNotNullOfOrNull { orders[it] }.orEmpty()
        return ids.sortedWith(
            compareBy<String> { order.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                .thenBy { number(it) })
    }

    fun set(context: Context, packages: Collection<String>, order: List<String>) {
        val e = prefs(context).edit()
        for (pkg in packages) {
            if (pkg.isBlank()) continue
            if (order.isEmpty()) { e.remove(pkg); orders.remove(pkg) }
            else { e.putString(pkg, order.joinToString(",")); orders[pkg] = order.toList() }
        }
        e.apply()
    }

    /** The profile [proxyId] was deleted: it leaves every order. */
    fun forget(context: Context, proxyId: String) {
        val e = prefs(context).edit()
        for ((pkg, order) in orders.toMap()) {
            if (!order.contains(proxyId)) continue
            val next = order - proxyId
            if (next.isEmpty()) { e.remove(pkg); orders.remove(pkg) }
            else { e.putString(pkg, next.joinToString(",")); orders[pkg] = next }
        }
        e.apply()
    }

    // ---- export / import: a profile's number changes on import, so each profile carries the
    // place it has per app ({package: place}), and the order is put together again from those

    fun exportFor(proxyId: String): JSONObject {
        val o = JSONObject()
        for ((pkg, order) in orders) {
            val i = order.indexOf(proxyId)
            if (i >= 0) o.put(pkg, i)
        }
        return o
    }

    private val importing = HashMap<String, MutableList<Pair<Int, String>>>()

    @Synchronized
    fun importFor(context: Context, proxyId: String, o: JSONObject?) {
        if (o == null) return
        for (pkg in o.keys()) {
            val places = importing.getOrPut(pkg) { ArrayList() }
            places.removeAll { it.second == proxyId }
            places.add(o.optInt(pkg) to proxyId)
            set(context, listOf(pkg), places.sortedBy { it.first }.map { it.second })
        }
    }
}
