/*
 * Fork (白い熊 考直): WireGuard profiles turned on when an app asks for one, and off again when idle.
 */
package com.celzero.bravedns.service

import android.content.Context
import com.celzero.bravedns.customui.KojikiDiag
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Most profiles stay off (白い熊, 2026-12-08: 90 profiles on cost about 130 MB and a slow start).
 * An app that may use a profile's local proxy asks for it with `wake=1` on KOJIKI_WG_PROXY; the
 * profile is turned on, the answer waits until its proxy listens, and the profile is turned off
 * again once it has been idle for [IDLE_MS]: no new ask and next to no traffic through it.
 *
 * Only profiles this turned on are ever turned off by it — one that was on before, or that was
 * turned off and on by hand meanwhile, is left alone. The set is kept in prefs
 * "kojiki_wg_ondemand", so a profile woken before the process ended is still watched after.
 */
object KojikiWgOnDemand {
    private const val PREFS = "kojiki_wg_ondemand"
    private const val KEY = "woken"
    const val IDLE_MS = 10 * 60 * 1000L
    private const val TICK_MS = 60 * 1000L
    // a keepalive is tens of bytes a minute; a page is far more
    private const val BUSY_BYTES = 4096L

    private class Woken(var lastUse: Long, var bytes: Long = -1L)

    private val woken = ConcurrentHashMap<Int, Woken>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watch: Job? = null

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun save(context: Context) {
        prefs(context).edit().putString(KEY, woken.keys.joinToString(",")).apply()
    }

    private fun now() = android.os.SystemClock.elapsedRealtime()

    /** From the application's start: what was woken before the process ended is watched again. */
    fun load(context: Context) {
        val ids = prefs(context).getString(KEY, "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        for (id in ids) woken[id] = Woken(now())
        if (woken.isNotEmpty()) startWatch(context.applicationContext)
    }

    fun isWoken(id: Int): Boolean = woken.containsKey(id)

    /**
     * Turn profile [id] on for [by], or renew its time when this turned it on before. Returns
     * "woken", "renewed", "on" (it is on and not ours: nothing to do), or "failed: …".
     */
    suspend fun wake(context: Context, id: Int, by: String): String {
        val app = context.applicationContext
        val cfg = WireguardManager.getConfigFilesById(id) ?: return "failed: no such profile"
        if (cfg.isActive) {
            // an ask in the 0.3 s in which the proxy of a profile just turned on is not listening
            // yet must not be answered before it does (the asker reloads only on "woken")
            waitForProxy(id)
            val w = woken[id] ?: return "on"
            w.lastUse = now()
            return "renewed"
        }
        if (!VpnController.hasTunnel()) return "failed: no vpn"
        if (WireguardManager.oneWireGuardEnabled() || !WireguardManager.canEnableProxy()) return "failed: mode"
        if (!WireguardManager.isValidConfig(id) || !WireguardManager.canEnableProxy(id)) return "failed: profile cannot be turned on"
        woken[id] = Woken(now())
        save(app)
        WireguardManager.enableConfig(cfg)
        // the engine holds the profile within milliseconds; its local proxy listens ~0.3 s later
        val waited = waitForProxy(id)
        trace("${cfg.name} (wg$id) turned on for '$by'; proxy ${KojikiWgProxy.state(id).name.lowercase()} after $waited ms")
        startWatch(app)
        return "woken"
    }

    /** Wait, at most 5 s, until the profile's local proxy listens; returns the milliseconds waited. */
    private suspend fun waitForProxy(id: Int): Int {
        var waited = 0
        while (waited < 5000 && KojikiWgProxy.state(id) != KojikiWgProxy.State.UP) {
            // no local proxy on this profile, or no tunnel: nothing to wait for
            if (!KojikiWgProxy.isOn(id) || !VpnController.hasTunnel()) break
            delay(100)
            waited += 100
        }
        return waited
    }

    /** The profile was turned off or deleted by other means: it is no longer ours to turn off. */
    fun forget(context: Context, id: Int) {
        if (woken.remove(id) != null) save(context)
    }

    @Synchronized
    private fun startWatch(app: Context) {
        if (watch?.isActive == true) return
        watch =
            scope.launch {
                while (woken.isNotEmpty()) {
                    delay(TICK_MS)
                    for ((id, w) in woken.toMap()) {
                        try {
                            val cfg = WireguardManager.getConfigFilesById(id)
                            if (cfg == null || !cfg.isActive) {
                                // turned off by hand, or gone
                                woken.remove(id)
                                save(app)
                                continue
                            }
                            val st = VpnController.getProxyStats(ProxyManager.ID_WG_BASE + id)
                            val bytes = if (st == null) -1L else st.rx + st.tx
                            if (bytes >= 0 && w.bytes >= 0 && bytes - w.bytes > BUSY_BYTES) w.lastUse = now()
                            if (bytes >= 0) w.bytes = bytes
                            // the global profile carries everything: it is never idle
                            if (KojikiWgGlobal.keeps(id)) w.lastUse = now()
                            if (now() - w.lastUse < IDLE_MS) continue
                            if (WireguardManager.canDisableConfig(cfg)) {
                                WireguardManager.disableConfig(cfg)
                                trace("${cfg.name} (wg$id) turned off again: idle for ${IDLE_MS / 60000} min")
                            } else {
                                trace("${cfg.name} (wg$id) idle, but it cannot be turned off; left on")
                            }
                            woken.remove(id)
                            save(app)
                        } catch (e: Exception) {
                            trace("wg$id: ${e.message}")
                        }
                    }
                }
            }
    }

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.VPN, "wireguard on demand: $line")
}
