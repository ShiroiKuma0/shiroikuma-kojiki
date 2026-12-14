/*
 * Copyright 2020 RethinkDNS and its authors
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
package com.celzero.bravedns.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.SystemClock
import com.celzero.bravedns.BuildConfig
import com.celzero.bravedns.service.KojikiDnsWatchdog
import com.celzero.bravedns.service.KojikiNetDiag
import com.celzero.bravedns.service.KojikiStopRecord
import com.celzero.bravedns.service.KojikiWgGlobal
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.util.Logger
import com.celzero.bravedns.util.Logger.LOG_TAG_VPN
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Fork (白い熊 考直): the guard intents — 自由作業盤 (Jiyūsagyōban)'s 生存管理 VPN/internet guard
 * asks for kojiki's state, and cures a wedge by recycling the engine or stopping and starting the
 * VPN (2026-11-07, after DNS was dead all night). The guard probes the internet itself — it is an
 * ordinary tunnelled app; kojiki's own traffic bypasses the tunnel — and uses these to act.
 *
 * Actions: [ACTION_STATUS], [ACTION_RECYCLE], [ACTION_VPN_STOP], [ACTION_VPN_START]. Extras, all
 * strings: `token` (the shared automation token; checked only while "require token" is on, like the
 * automation data door — PersistentState.refuseAutomation),
 * `reply_package` + `reply_action` (where the answer goes; without them the action still runs, it
 * just answers no one), `request_id` (echoed). When refused nothing runs; the answer is only
 * op / ok=false / error=bad-token|automation-disabled / request_id, and the VPN-restarts trace
 * records it.
 *
 * The answer is a broadcast with `reply_action`, sent only to `reply_package`, every extra a string:
 * request_id · op · ok · error · elapsed_ms · version · vpn_wanted · tunnel_up · stopping · network ·
 * dns_answer_age_s · dns_unanswered · dns_stall · resolver · resolver_fallback · wg · last_stop_user ·
 * last_stop_reason · last_stop_error · last_stop_at_ms (empty before the first stop; last_stop_user
 * "false" with vpn_wanted "false" = kojiki stopped itself, see KojikiStopRecord). STATUS answers
 * at once; RECYCLE once the new engine is up, VPN_STOP once the service is really gone, VPN_START
 * once the tunnel is up — each within [WAIT_MS], else ok=false error=timeout.
 *
 * Always addressed explicitly:
 *   adb shell am broadcast -n shiroikuma.kojiki/com.celzero.bravedns.receiver.KojikiGuardReceiver \
 *     -a com.celzero.bravedns.intent.action.KOJIKI_STATUS --es token <TOKEN> \
 *     --es reply_package <pkg> --es reply_action <pkg>.KOJIKI_REPLY --es request_id t1
 * After a force-stop the sender must add FLAG_INCLUDE_STOPPED_PACKAGES (`am broadcast -f 0x20`).
 */
class KojikiGuardReceiver : BroadcastReceiver(), KoinComponent {

    private val persistentState by inject<PersistentState>()

    companion object {
        const val ACTION_STATUS = "com.celzero.bravedns.intent.action.KOJIKI_STATUS"
        const val ACTION_RECYCLE = "com.celzero.bravedns.intent.action.KOJIKI_RECYCLE"
        const val ACTION_VPN_STOP = "com.celzero.bravedns.intent.action.KOJIKI_VPN_STOP"
        const val ACTION_VPN_START = "com.celzero.bravedns.intent.action.KOJIKI_VPN_START"
        // Diagnostics → Translation probe, startable without the screen (same gate; no reply)
        const val ACTION_DIAG_PROBE = "com.celzero.bravedns.intent.action.KOJIKI_DIAG_PROBE"
        // The local proxy of a WireGuard profile (KojikiWgProxy): is it up, and where — asked by
        // an app that sends some of its connections through it (Kako's WireGuard tabs). Extra
        // `wg` (id or name); the usual reply extras. The answer adds profile / profile_id / up /
        // state / kind / host / port / user / password — the credentials only when the asking
        // `reply_package` is on that profile's list of apps (error `not-on-list` otherwise).
        const val ACTION_WG_PROXY = "com.celzero.bravedns.intent.action.KOJIKI_WG_PROXY"
        // Which WireGuard profiles the asking app may use (白い熊, 2026-12-06: Kako's profile
        // setting becomes a picker). No `wg` extra. The answer adds count and `profiles`, a JSON
        // array of {"id","name","on","lockdown","proxy","port","path","place"} — only the profiles on whose
        // list of apps `reply_package` stands, so a stranger learns no profile name; never a
        // password. A profile without a list (catch-all, Simple mode) is left out.
        const val ACTION_WG_PROFILES = "com.celzero.bravedns.intent.action.KOJIKI_WG_PROFILES"
        // The connection log of one app and one window, written to diag/conns_<pkg>_<stamp>.txt
        // (KojikiConnExport). Extras: `pkg`, `from_ms`, `to_ms` (epoch ms), optional `limit`
        // (default 50000), `token`. No reply; the file name is traced under VPN restarts.
        const val ACTION_CONN_EXPORT = "com.celzero.bravedns.intent.action.KOJIKI_CONN_EXPORT"
        private const val TAG = "KojikiGuardReceiver"

        // a background broadcast may run 60 s under goAsync; the guard waits 20 s per step
        private const val WAIT_MS = 20_000L
        private const val POLL_MS = 250L
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_DIAG_PROBE) {
            val no = persistentState.refuseAutomation(intent.getStringExtra("token"))
            com.celzero.bravedns.customui.KojikiDiag.log(
                com.celzero.bravedns.customui.KojikiDiag.Group.ENGINE,
                "probe asked for by intent: " + (no ?: "started"), force = true
            )
            if (no == null) com.celzero.bravedns.service.KojikiEngineDiag.startProbe()
            return
        }
        if (intent.action == ACTION_CONN_EXPORT) {
            val no = persistentState.refuseAutomation(intent.getStringExtra("token"))
            val diag = com.celzero.bravedns.customui.KojikiDiag
            if (no != null) {
                diag.log(com.celzero.bravedns.customui.KojikiDiag.Group.VPN, "conn export refused: $no", force = true)
                return
            }
            val pkg = intent.getStringExtra("pkg") ?: return
            val from = intent.getStringExtra("from_ms")?.toLongOrNull() ?: return
            val to = intent.getStringExtra("to_ms")?.toLongOrNull() ?: return
            val limit = intent.getStringExtra("limit")?.toIntOrNull() ?: 50_000
            val app = context.applicationContext
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val dao by inject<com.celzero.bravedns.database.ConnectionTrackerDAO>()
                    val r = com.celzero.bravedns.service.KojikiConnExport.export(app, dao, pkg, from, to, limit)
                    diag.log(com.celzero.bravedns.customui.KojikiDiag.Group.VPN, "conn export of $pkg: $r", force = true)
                } catch (e: Exception) {
                    diag.log(com.celzero.bravedns.customui.KojikiDiag.Group.VPN, "conn export of $pkg failed: ${e.message}", force = true)
                } finally {
                    pending.finish()
                }
            }
            return
        }
        if (intent.action == ACTION_WG_PROXY) {
            wgProxy(context.applicationContext, intent)
            return
        }
        if (intent.action == ACTION_WG_PROFILES) {
            wgProfiles(context.applicationContext, intent)
            return
        }
        val op = when (intent.action) {
            ACTION_STATUS -> "status"
            ACTION_RECYCLE -> "recycle"
            ACTION_VPN_STOP -> "stop"
            ACTION_VPN_START -> "start"
            else -> return
        }
        // The same gate as the automation data door (PersistentState.refuseAutomation): the token is
        // checked only while Settings → "require token" is on, and the automation master switch
        // can refuse everything. 白い熊's call, 2026-11-07 — unlike SET_APP_RULE / SET_WG_STATE,
        // which still demand the token unconditionally.
        val refused = persistentState.refuseAutomation(intent.getStringExtra("token"))
        if (refused != null) {
            val error = if (refused.contains("disabled")) "automation-disabled" else "bad-token"
            // Answered and traced, so the caller can tell "refused" from "not received"
            // (2026-11-07: a stale token looked exactly like a hung kojiki). The answer carries no
            // state at all — only op / ok=false / error / request_id.
            Logger.w(LOG_TAG_VPN, "$TAG: $op: refused ($error)")
            KojikiNetDiag.onEvent("guard $op: refused — $error")
            val pkg = intent.getStringExtra("reply_package")?.trim().orEmpty()
            val action = intent.getStringExtra("reply_action")?.trim().orEmpty()
            if (pkg.isNotEmpty() && action.isNotEmpty()) {
                context.sendBroadcast(
                    Intent(action).setPackage(pkg)
                        .putExtra("request_id", intent.getStringExtra("request_id").orEmpty())
                        .putExtra("op", op)
                        .putExtra("ok", "false")
                        .putExtra("error", error)
                )
            }
            return
        }
        val appCtx = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val started = SystemClock.elapsedRealtime()
            val (ok, error) = try {
                when (op) {
                    "status" -> true to ""
                    "recycle" -> recycle()
                    "stop" -> stop(appCtx)
                    else -> start(appCtx)
                }
            } catch (e: Exception) {
                Logger.e(LOG_TAG_VPN, "$TAG: $op: ${e.message}", e)
                false to "error: ${e.message}"
            }
            try {
                KojikiNetDiag.onEvent("guard $op: ok? $ok${if (error.isNotEmpty()) " ($error)" else ""}")
                reply(appCtx, intent, op, ok, error, SystemClock.elapsedRealtime() - started)
            } finally {
                pending.finish()
            }
        }
    }

    private fun wgProxy(ctx: Context, intent: Intent) {
        val pkg = intent.getStringExtra("reply_package")?.trim().orEmpty()
        val action = intent.getStringExtra("reply_action")?.trim().orEmpty()
        val refused = persistentState.refuseAutomation(intent.getStringExtra("token"))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val out =
                    Intent(action).setPackage(pkg)
                        .putExtra("request_id", intent.getStringExtra("request_id").orEmpty())
                        .putExtra("op", "wg_proxy")
                        .putExtra("version", BuildConfig.VERSION_NAME)
                var error = ""
                var kojikiSameName = 0
                var kojikiAnsweredId = -1
                if (refused != null) {
                    error = if (refused.contains("disabled")) "automation-disabled" else "bad-token"
                } else {
                    com.celzero.bravedns.service.WireguardManager.load(forceRefresh = false)
                    com.celzero.bravedns.service.KojikiWgProxy.migrateAllowedOnce(ctx)
                    val arg = intent.getStringExtra("wg")?.trim().orEmpty()
                    // Fork: a name can stand for several profiles (an import of a provider's whole
                    // list brings the ones already there a second time). On 2026-12-07 the asker
                    // was refused from 22:00 on for names it had been answered for until 21:55 —
                    // the first profile of that name was taken, whichever it was. Among those of
                    // one name: the one whose proxy the asker may use, then one that is on.
                    val map =
                        arg.toIntOrNull()?.let { com.celzero.bravedns.service.WireguardManager.getConfigFilesById(it) }
                            ?: com.celzero.bravedns.service.WireguardManager.getAllMappings()
                                .filter { it.name.equals(arg, ignoreCase = true) }
                                .sortedWith(
                                    compareByDescending<com.celzero.bravedns.database.WgConfigFilesImmutable> {
                                        com.celzero.bravedns.service.KojikiWgProxy.allowed(ctx, it.id).contains(pkg)
                                    }.thenByDescending { it.isActive }.thenBy { it.id })
                                .firstOrNull()
                            // a name the profile had before the fork renamed it (KojikiWgArrange)
                            ?: com.celzero.bravedns.service.KojikiWgTree.aliasId(ctx, arg)
                                ?.let { com.celzero.bravedns.service.WireguardManager.getConfigFilesById(it) }
                    kojikiSameName =
                        if (map == null) 0
                        else com.celzero.bravedns.service.WireguardManager.getAllMappings()
                            .count { it.name.equals(map.name, ignoreCase = true) }
                    kojikiAnsweredId = map?.id ?: -1
                    if (map == null) {
                        error = "no-such-profile"
                    } else {
                        val proxyId = com.celzero.bravedns.service.ProxyManager.ID_WG_BASE + map.id
                        // Fork: on demand (KojikiWgOnDemand). An asker that may use the profile's
                        // proxy and sends wake=1 has the profile turned on (or its time renewed);
                        // the answer below is made after that, so it carries the state reached.
                        var mapNow = map
                        if (intent.getStringExtra("wake") == "1" && pkg.isNotEmpty() &&
                            com.celzero.bravedns.service.KojikiWgProxy.allowed(ctx, map.id).contains(pkg)) {
                            val woke = com.celzero.bravedns.service.KojikiWgOnDemand.wake(ctx, map.id, pkg)
                            out.putExtra("wake", woke)
                            mapNow = com.celzero.bravedns.service.WireguardManager.getConfigFilesById(map.id) ?: map
                        }
                        val state = com.celzero.bravedns.service.KojikiWgProxy.state(map.id)
                        out.putExtra("profile", map.name)
                            .putExtra("profile_id", map.id.toString())
                            .putExtra("profile_on", mapNow.isActive.toString())
                            .putExtra("state", state.name.lowercase())
                            .putExtra("up", (state == com.celzero.bravedns.service.KojikiWgProxy.State.UP).toString())
                            .putExtra("kind", "http")
                        // the proxy's own list of apps that may use it — not the profile's list of apps
                        if (pkg.isEmpty() ||
                            !com.celzero.bravedns.service.KojikiWgProxy.allowed(ctx, map.id).contains(pkg)) {
                            error = "not-on-list"
                        } else {
                            out.putExtra("host", com.celzero.bravedns.service.KojikiWgProxy.HOST)
                                .putExtra("port", com.celzero.bravedns.service.KojikiWgProxy.port(ctx, map.id).toString())
                                .putExtra("user", com.celzero.bravedns.service.KojikiWgProxy.user(ctx, map.id))
                                .putExtra("password", com.celzero.bravedns.service.KojikiWgProxy.password(ctx, map.id))
                            if (state == com.celzero.bravedns.service.KojikiWgProxy.State.OFF) error = "proxy-off"
                        }
                    }
                }
                out.putExtra("ok", error.isEmpty().toString()).putExtra("error", error)
                KojikiNetDiag.onEvent(
                    "guard wg_proxy: asked by '$pkg' for '${intent.getStringExtra("wg").orEmpty()}' → " +
                        error.ifEmpty { "answered" } +
                        (if (kojikiAnsweredId >= 0) " [wg$kojikiAnsweredId" +
                            (if (kojikiSameName > 1) ", $kojikiSameName profiles of that name" else "") + "]" else ""))
                if (pkg.isNotEmpty() && action.isNotEmpty()) ctx.sendBroadcast(out)
            } catch (e: Exception) {
                Logger.e(LOG_TAG_VPN, "$TAG: wg_proxy: ${e.message}", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun wgProfiles(ctx: Context, intent: Intent) {
        val pkg = intent.getStringExtra("reply_package")?.trim().orEmpty()
        val action = intent.getStringExtra("reply_action")?.trim().orEmpty()
        val refused = persistentState.refuseAutomation(intent.getStringExtra("token"))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val out =
                    Intent(action).setPackage(pkg)
                        .putExtra("request_id", intent.getStringExtra("request_id").orEmpty())
                        .putExtra("op", "wg_profiles")
                        .putExtra("version", BuildConfig.VERSION_NAME)
                var error = ""
                val list = org.json.JSONArray()
                if (refused != null) {
                    error = if (refused.contains("disabled")) "automation-disabled" else "bad-token"
                } else if (pkg.isNotEmpty()) {
                    com.celzero.bravedns.service.WireguardManager.load(forceRefresh = false)
                    com.celzero.bravedns.service.KojikiWgProxy.migrateAllowedOnce(ctx)
                    val simple = com.celzero.bravedns.service.WireguardManager.oneWireGuardEnabled()
                    for (map in com.celzero.bravedns.service.WireguardManager.getAllMappings().sortedBy { it.id }) {
                        if (simple || map.isCatchAll || map.oneWireGuard) continue
                        if (!com.celzero.bravedns.service.KojikiWgProxy.allowed(ctx, map.id).contains(pkg)) continue
                        list.put(
                            org.json.JSONObject()
                                .put("id", map.id)
                                .put("name", map.name)
                                .put("on", map.isActive)
                                .put("lockdown", map.isLockdown)
                                .put("proxy", com.celzero.bravedns.service.KojikiWgProxy.state(map.id).name.lowercase())
                                .put("port", com.celzero.bravedns.service.KojikiWgProxy.port(ctx, map.id))
                                // the groups the profile stands in on the WireGuard page, outermost
                                // first, and its place in the page's order (KojikiWgTree) — for a
                                // picker that walks the same tree
                                .put("path", org.json.JSONArray(com.celzero.bravedns.service.KojikiWgTree.pathOf(ctx, map.id)))
                                .put("place", com.celzero.bravedns.service.KojikiWgTree.placeOf(ctx, map.id)))
                    }
                }
                out.putExtra("ok", error.isEmpty().toString()).putExtra("error", error)
                if (error.isEmpty()) {
                    out.putExtra("count", list.length().toString()).putExtra("profiles", list.toString())
                }
                KojikiNetDiag.onEvent(
                    "guard wg_profiles: asked by '$pkg' → " +
                        error.ifEmpty { "${list.length()} profile(s)" })
                if (pkg.isNotEmpty() && action.isNotEmpty()) ctx.sendBroadcast(out)
            } catch (e: Exception) {
                Logger.e(LOG_TAG_VPN, "$TAG: wg_profiles: ${e.message}", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun recycle(): Pair<Boolean, String> {
        if (!VpnController.hasTunnel()) return false to "not-running"
        val before = KojikiDnsWatchdog.tunnelUps
        VpnController.kojikiForceEngineRestart("kojikiGuard, at: ${SystemClock.elapsedRealtime()}")
        return waitFor { KojikiDnsWatchdog.tunnelUps != before && VpnController.hasTunnel() }
    }

    private suspend fun stop(ctx: Context): Pair<Boolean, String> {
        val id = VpnController.kojikiServiceId()
        if (id == 0) return true to "" // already off
        VpnController.stop("guard", ctx)
        return waitFor { VpnController.kojikiServiceId() != id }
    }

    private suspend fun start(ctx: Context): Pair<Boolean, String> {
        if (VpnController.hasTunnel()) return true to "" // already up
        // VPN consent can only be given from an activity; without it a start cannot work
        if (VpnService.prepare(ctx) != null) return false to "no-permission"
        VpnController.start(ctx)
        return waitFor { VpnController.hasTunnel() }
    }

    private suspend fun waitFor(done: () -> Boolean): Pair<Boolean, String> {
        val until = SystemClock.elapsedRealtime() + WAIT_MS
        while (SystemClock.elapsedRealtime() < until) {
            if (done()) return true to ""
            delay(POLL_MS)
        }
        return if (done()) true to "" else false to "timeout"
    }

    private suspend fun reply(ctx: Context, req: Intent, op: String, ok: Boolean, error: String, elapsed: Long) {
        val pkg = req.getStringExtra("reply_package")?.trim().orEmpty()
        val action = req.getStringExtra("reply_action")?.trim().orEmpty()
        if (pkg.isEmpty() || action.isEmpty()) return
        val out = Intent(action).setPackage(pkg)
            .putExtra("request_id", req.getStringExtra("request_id").orEmpty())
            .putExtra("op", op)
            .putExtra("ok", ok.toString())
            .putExtra("error", error)
            .putExtra("elapsed_ms", elapsed.toString())
            .putExtra("version", BuildConfig.VERSION_NAME)
            .putExtra("vpn_wanted", persistentState.getVpnEnabled().toString())
            .putExtra("tunnel_up", VpnController.hasTunnel().toString())
            .putExtra("stopping", VpnController.kojikiStopping().toString())
            .putExtra("network", hasUnderlyingNetwork(ctx).toString())
            .putExtra("dns_answer_age_s", KojikiDnsWatchdog.dnsAnswerAgeS().toString())
            .putExtra("dns_unanswered", KojikiDnsWatchdog.dnsUnanswered().toString())
            .putExtra("dns_stall", KojikiDnsWatchdog.dnsStalled().toString())
            .putExtra("resolver", persistentState.connectedDnsName)
            .putExtra("resolver_fallback", KojikiDnsWatchdog.onFallback().toString())
            .putExtra("wg", try { KojikiNetDiag.wgSummary() } catch (_: Exception) { "" })
            // global WireGuard (KojikiWgGlobal): off / protected / blocked / direct
            .putExtra("global_state", KojikiWgGlobal.state().name.lowercase())
            .putExtra("global_profile", KojikiWgGlobal.currentName())
            .putExtra("global_hold", KojikiWgGlobal.holdId()?.toString().orEmpty())
            .putExtra("global_since_ms", KojikiWgGlobal.sinceMs().toString())
            .putExtra("global_reason", KojikiWgGlobal.reason())
            .putExtra("global_dead", KojikiWgGlobal.dead().toString())
            // the last stop, so a stop 白い熊 did not ask for never reads as a deliberate one
            .putExtra("last_stop_user", KojikiStopRecord.last(ctx)?.user?.toString().orEmpty())
            .putExtra("last_stop_reason", KojikiStopRecord.last(ctx)?.reason.orEmpty())
            .putExtra("last_stop_error", KojikiStopRecord.last(ctx)?.error.orEmpty())
            .putExtra("last_stop_at_ms", KojikiStopRecord.last(ctx)?.atMs?.toString().orEmpty())
        ctx.sendBroadcast(out)
    }

    // any non-VPN network that carries internet — what the tunnel would ride on
    @Suppress("DEPRECATION")
    private fun hasUnderlyingNetwork(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.allNetworks.any { n ->
            val c = cm.getNetworkCapabilities(n) ?: return@any false
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
    }
}
