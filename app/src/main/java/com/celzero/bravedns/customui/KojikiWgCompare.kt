/*
 * Fork (白い熊 考直). Licensed under the Apache License, Version 2.0, like the app it belongs to.
 */
package com.celzero.bravedns.customui

import android.content.Context
import com.celzero.bravedns.R
import com.celzero.bravedns.service.KojikiWgProxy
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.service.WireguardManager
import com.celzero.bravedns.service.ProxyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fork (白い熊 考直): the comparison of an app's WireGuard profiles, run by the process and not
 * by the screen (白い熊, 2026-12-08). With tens of profiles it takes minutes: it must go on when
 * the dialog is closed or the app is left, and the "Order of profiles" dialog must show what was
 * measured when it is opened again. One run per app (package name); the results stay in memory
 * until the process ends.
 */
object KojikiWgCompare {
    class Run {
        /** profile's proxy id → the line to show ("measuring…", "120 ms · 34 Mbit/s", an error) */
        val results = LinkedHashMap<String, String>()
        var running = false
        var done = 0
        var total = 0
        /** profile's proxy id → the download rate measured, for sorting; absent = none came */
        val mbit = HashMap<String, Double>()
        /** "Nearest first": the list is shown by rate, and profiles were turned on for their test */
        var nearest = false
        /** profile's proxy id → kilometres from here, where the name says */
        var km: Map<String, Double> = emptyMap()
        /** when the last result came in; 0 = never */
        var at = 0L
        internal var job: Job? = null
    }

    private val runs = HashMap<String, Run>() // main thread only
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Whoever shows a run repaints here; cleared by the dialog when it is gone. */
    var listener: (() -> Unit)? = null

    fun of(packageName: String): Run = runs.getOrPut(packageName) { Run() }

    /** Measure [proxyIds] one after the other (side by side they would share the line). */
    fun start(
        context: Context, packageName: String, proxyIds: List<String>,
        nearest: Boolean = false, km: Map<String, Double> = emptyMap()
    ) {
        // the application's context with the language of the screen that started the run: the
        // application's own resources follow the system's language, and results read in Japanese
        // on an English screen (2026-12-08). This context holds no activity.
        val app = context.applicationContext.createConfigurationContext(context.resources.configuration)
        val run = of(packageName)
        if (run.running || proxyIds.isEmpty()) return
        val before = run.job
        val measuring = app.getString(R.string.kojiki_wgorder_measuring)
        run.running = true
        run.done = 0
        run.total = proxyIds.size
        run.nearest = nearest
        run.km = km
        for (id in proxyIds) {
            run.results.remove(id)
            run.mbit.remove(id)
        }
        listener?.invoke()
        run.job =
            scope.launch {
                before?.join() // a stopped run may still be inside its last measurement
                KojikiDiag.log(KojikiDiag.Group.VPN, "wireguard compare for $packageName: ${proxyIds.size} profile(s)${if (nearest) ", nearest first" else ""}; off ones are turned on for their test")
                for (pid in proxyIds) {
                    if (!run.running) break
                    run.results[pid] = measuring
                    listener?.invoke()
                    val id = pid.removePrefix(ProxyManager.ID_WG_BASE).toIntOrNull()
                    val m = withContext(Dispatchers.IO) { id?.let { measureOne(app, it) } }
                    if (m != null && m.error.isEmpty()) run.mbit[pid] = m.mbit
                    run.results[pid] =
                        when {
                            m == null -> "?"
                            m.error.isNotEmpty() && m.connectMs > 0 ->
                                app.getString(R.string.kojiki_wgorder_result_connect, m.connectMs) + " · " + m.error
                            m.error.isNotEmpty() -> m.error
                            else -> app.getString(R.string.kojiki_wgorder_result, m.connectMs, m.mbit) +
                                if (m.note.isEmpty()) "" else " · " + m.note
                        }
                    run.done++
                    run.at = System.currentTimeMillis()
                    listener?.invoke()
                }
                KojikiDiag.log(
                    KojikiDiag.Group.VPN,
                    "wireguard compare for $packageName: ${run.done} of ${run.total} measured" +
                        if (run.running) "" else " (stopped)")
                run.running = false
                listener?.invoke()
            }
    }

    /**
     * One measurement. A profile that is off is turned on for it and off again — in either kind
     * of run: on +083 only "nearest first" did, and the plain one answered "the profile is off"
     * 89 times
     * (白い熊, 2026-12-08: most profiles stay off; the comparison must not leave them on). A
     * profile that was on is never touched. The profile is turned off again also when the run is
     * stopped or the measurement fails; only the end of the process in mid-measurement leaves it on.
     */
    private suspend fun measureOne(app: Context, id: Int): KojikiWgProxy.Measure {
        val cfg = WireguardManager.getConfigFilesById(id)
        var turnedOn = false
        if (cfg != null && !cfg.isActive && VpnController.hasTunnel() &&
            !WireguardManager.oneWireGuardEnabled() && WireguardManager.canEnableProxy() &&
            WireguardManager.isValidConfig(id) && WireguardManager.canEnableProxy(id)
        ) {
            WireguardManager.enableConfig(cfg)
            turnedOn = true
            // the engine holds it within milliseconds; the wait is only a bound
            var waited = 0
            while (waited < 4000 && !VpnController.hasProxy(ProxyManager.ID_WG_BASE + id)) {
                kotlinx.coroutines.delay(100)
                waited += 100
            }
        }
        try {
            return KojikiWgProxy.measure(app, id)
        } finally {
            if (turnedOn) {
                withContext(kotlinx.coroutines.NonCancellable) {
                    val now = WireguardManager.getConfigFilesById(id)
                    if (now != null && now.isActive && WireguardManager.canDisableConfig(now)) {
                        WireguardManager.disableConfig(now)
                    } else {
                        KojikiDiag.log(KojikiDiag.Group.VPN, "wireguard compare: ${cfg?.name} (wg$id) could NOT be turned off again")
                    }
                }
            }
        }
    }

    /** Stop after the measurement that is under way. */
    fun stop(packageName: String) {
        val run = runs[packageName] ?: return
        run.running = false
        listener?.invoke()
    }
}
