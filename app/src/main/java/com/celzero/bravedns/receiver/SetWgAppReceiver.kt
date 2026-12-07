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
package com.celzero.bravedns.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.celzero.bravedns.database.WgConfigFilesImmutable
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.service.KojikiNetDiag
import com.celzero.bravedns.service.KojikiWgApps
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.service.ProxyManager
import com.celzero.bravedns.service.WireguardManager
import com.celzero.bravedns.util.Logger
import com.celzero.bravedns.util.Logger.LOG_TAG_PROXY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Fork (白い熊 考直): external automation to put ONE app on or off a WireGuard profile
 * (白い熊, 2026-12-06) — the switch of the profile's app list (KojikiWgApps), from outside.
 * "Browser through the VPN" as a shortcut or tile, without opening kojiki.
 *
 * Sibling of [SetWgStateReceiver], which switches the profile itself. This one never touches the
 * profile: it binds or unbinds the app (every package of its uid), keeps it on the profile's
 * list, and closes the app's open connections so that the change holds from its next request.
 *
 * Action: [ACTION_SET_WG_APP]. All extras are read AS STRINGS (Tasker and `am --es` send strings):
 *   - wg     (required): the profile — its numeric id or its name (case-insensitive)
 *   - pkg    (required): the app's package name
 *   - state  (optional): on | off | toggle  (default: toggle)
 *   - token  the shared automation secret, checked only while "require token" is on
 *
 * The result data of an ordered broadcast is `OK:on`, `OK:off` or `ERROR:<reason>`.
 *
 *   adb shell am broadcast \
 *     -n shiroikuma.kojiki/com.celzero.bravedns.receiver.SetWgAppReceiver \
 *     -a com.celzero.bravedns.intent.action.SET_WG_APP \
 *     --es wg <name|id> --es pkg <package> --es state on
 *
 * Exported with no permission for the same reason as its siblings (Tasker cannot hold one);
 * gated by `PersistentState.refuseAutomation`, like every automation entry point.
 */
class SetWgAppReceiver : BroadcastReceiver(), KoinComponent {

    private val persistentState by inject<PersistentState>()

    companion object {
        const val ACTION_SET_WG_APP = "com.celzero.bravedns.intent.action.SET_WG_APP"
        private const val TAG = "SetWgAppReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SET_WG_APP) return
        val appCtx = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val result =
                try {
                    handle(appCtx, intent)
                } catch (e: Exception) {
                    Logger.e(LOG_TAG_PROXY, "$TAG: error: ${e.message}", e)
                    "ERROR:${e.message}"
                }
            try {
                KojikiNetDiag.onEvent("SET_WG_APP ${intent.getStringExtra("pkg").orEmpty()} → $result")
                pending.resultData = result
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent): String {
        val refused = persistentState.refuseAutomation(intent.getStringExtra("token"))
        if (refused != null) {
            Logger.w(LOG_TAG_PROXY, "$TAG: refused: $refused")
            return refused
        }
        // cold start: both caches may be empty when the process was started by this broadcast
        WireguardManager.load(forceRefresh = false)
        if (ProxyManager.trackedApps().isEmpty()) ProxyManager.load()

        val wgArg = intent.getStringExtra("wg")?.trim()
        if (wgArg.isNullOrEmpty()) return fail(context, "missing 'wg' (id or name)")
        val map = resolveConfig(context, wgArg) ?: return fail(context, "WG not found: $wgArg")
        val pkg = intent.getStringExtra("pkg")?.trim()
        if (pkg.isNullOrEmpty()) return fail(context, "missing 'pkg'")
        if (FirewallManager.getAppInfoByPackage(pkg) == null) return fail(context, "app not found: $pkg")

        val proxyId = ProxyManager.ID_WG_BASE + map.id
        val now = KojikiWgApps.isBound(proxyId, pkg)
        val want =
            when (val s = intent.getStringExtra("state")?.trim()?.lowercase()) {
                "on", "enable", "true", "1" -> true
                "off", "disable", "false", "0" -> false
                null, "", "toggle" -> !now
                else -> return fail(context, "bad state '$s' (on|off|toggle)")
            }
        return when (KojikiWgApps.setBound(context, proxyId, map.name, pkg, want, "intent")) {
            KojikiWgApps.Result.ON -> ok(context, map, pkg, true)
            KojikiWgApps.Result.OFF -> ok(context, map, pkg, false)
            KojikiWgApps.Result.UNKNOWN_APP -> fail(context, "app not found: $pkg")
            KojikiWgApps.Result.PROXY_EXCLUDED -> fail(context, "$pkg is kept off every proxy")
        }
    }

    private fun resolveConfig(context: android.content.Context, arg: String): WgConfigFilesImmutable? {
        arg.toIntOrNull()?.let { id -> WireguardManager.getConfigFilesById(id)?.let { return it } }
        return WireguardManager.getAllMappings().firstOrNull { it.name.equals(arg, ignoreCase = true) }
            // Fork (白い熊 考直): a name the profile had before the fork renamed it (KojikiWgArrange)
            ?: com.celzero.bravedns.service.KojikiWgTree.aliasId(context, arg)?.let { WireguardManager.getConfigFilesById(it) }
    }

    private suspend fun ok(context: Context, map: WgConfigFilesImmutable, pkg: String, on: Boolean): String {
        val word = if (on) "on" else "off"
        toast(context, "WireGuard ${map.name}: $pkg → ${word.uppercase()}")
        return "OK:$word"
    }

    private suspend fun fail(context: Context, why: String): String {
        Logger.w(LOG_TAG_PROXY, "$TAG: $why")
        toast(context, "SET_WG_APP: $why")
        return "ERROR:$why"
    }

    private suspend fun toast(context: Context, msg: String) {
        withContext(Dispatchers.Main) { Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }
}
