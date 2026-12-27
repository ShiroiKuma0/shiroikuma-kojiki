/*
 * Fork (白い熊 考直): the home screen's speed check — the line itself beside WireGuard profiles.
 */
package com.celzero.bravedns.service

import android.content.Context
import android.net.ConnectivityManager
import com.celzero.bravedns.customui.KojikiDiag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Run by hand only (白い熊, 2026-12-13: "just so we can check by hand the current speed"). One run
 * at a time, owned by the process like [com.celzero.bravedns.customui.KojikiWgCompare]: it goes on
 * when the home screen is left, and the card shows the last result until it is cleared ([clear]) or
 * the process ends.
 *
 * **Interleaved samples, medians and the spread** — one download each says nothing on a line
 * that gave 14 and 1.4 Mbit/s minutes apart (hotel Wi-Fi, 2026-12-13). A round measures every
 * side once, the direct line first; three rounds, and the plain run ends with one more direct
 * sample (7 downloads of at most 2 MB or 3 s; 1 MB on a metered network). "Nearby" adds the
 * three nearest other profiles (15 downloads). When the direct samples themselves differ more
 * than twofold the line is called unstable and no side is compared with another.
 *
 * **What it measures**: the direct side is kojiki's own socket, which leaves outside the tunnel;
 * a profile is measured through its local proxy (KojikiWgProxy.measure) — the same exit as an
 * app's traffic through that profile, but not the same path inside the engine.
 *
 * A profile that is off is turned on for the run and off again at its end, unless it became the
 * global profile or a held one meanwhile ("use ›").
 */
object KojikiSpeedCheck {
    const val DIRECT = -1
    private const val ROUNDS = 3
    private const val NEARBY = 3
    private const val BYTES = 2_000_000
    private const val BYTES_METERED = 1_000_000
    private const val MAX_MS = 3_000L

    class Side(val id: Int, val name: String) {
        val mbit = ArrayList<Double>()
        val connectMs = ArrayList<Long>()
        var error = ""
        /** measured from the second test server, and why; not compared with the direct side then */
        var note = ""
        fun median(): Double? = mbit.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        fun low(): Double? = mbit.minOrNull()
        fun high(): Double? = mbit.maxOrNull()
        fun connect(): Long? = connectMs.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
    }

    class Run {
        var sides: List<Side> = emptyList()
        var running = false
        var done = 0
        var total = 0
        /** wall-clock time of the end of the run; 0 = none finished */
        var at = 0L
        var nearby = false
        internal var job: Job? = null
    }

    // main thread only
    val run = Run()
    var listener: (() -> Unit)? = null
    /** Called once when a run ends (the notification's "Compare nearby"). Main thread. */
    var onDone: ((Run) -> Unit)? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The most a run may download, in MB, to say before it starts. */
    fun capMb(context: Context, nearby: Boolean): Int =
        (if (nearby) ROUNDS * (2 + NEARBY) else ROUNDS * 2 + 1) * bytes(context) / 1_000_000

    private fun bytes(context: Context): Int {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        return if (cm?.isActiveNetworkMetered == true) BYTES_METERED else BYTES
    }

    /** Direct more than twofold apart: nothing can be said about the sides. */
    fun unstable(r: Run): Boolean {
        val d = r.sides.firstOrNull { it.id == DIRECT } ?: return false
        val lo = d.low() ?: return false
        val hi = d.high() ?: return false
        return d.mbit.size >= 2 && hi > 2 * lo
    }

    fun start(context: Context, nearby: Boolean) {
        if (run.running) return
        val app = context.applicationContext.createConfigurationContext(context.resources.configuration)
        run.running = true
        run.nearby = nearby
        run.done = 0
        run.total = 0
        run.sides = emptyList()
        listener?.invoke()
        run.job =
            scope.launch {
                val turnedOn = ArrayList<Int>()
                try {
                    val size = bytes(app)
                    val profiles = withContext(Dispatchers.IO) { pick(app, nearby) }
                    val sides = ArrayList<Side>()
                    sides.add(Side(DIRECT, ""))
                    profiles.forEach { sides.add(Side(it.first, it.second)) }
                    run.sides = sides
                    run.total = ROUNDS * sides.size + if (nearby || sides.size == 1) 0 else 1
                    listener?.invoke()
                    withContext(Dispatchers.IO) {
                        for (p in profiles) if (turnOn(p.first)) turnedOn.add(p.first)
                    }
                    trace("start: ${sides.joinToString { it.name.ifEmpty { "direct" } }}; ${size / 1_000_000} MB a sample")
                    val order = ArrayList<Side>()
                    repeat(ROUNDS) { order.addAll(sides) }
                    if (run.total > order.size) order.add(sides[0])
                    for (s in order) {
                        if (!run.running) break
                        val m =
                            withContext(Dispatchers.IO) {
                                if (s.id == DIRECT) KojikiWgProxy.measureDirect(app, size, MAX_MS)
                                else KojikiWgProxy.measure(app, s.id, size, MAX_MS, "speed check")
                            }
                        if (m.error.isEmpty()) {
                            s.mbit.add(m.mbit)
                            s.connectMs.add(m.connectMs)
                            if (m.note.isNotEmpty()) s.note = m.note
                        } else {
                            s.error = m.error
                        }
                        run.done++
                        listener?.invoke()
                    }
                    trace(
                        "done: " +
                            sides.joinToString("; ") { s ->
                                s.name.ifEmpty { "direct" } + " " +
                                    (s.median()?.let { "%.1f (%.1f–%.1f) Mbit/s".format(it, s.low(), s.high()) } ?: "nothing: ${s.error}")
                            } + if (unstable(run)) " — the line is unstable" else "")
                } catch (e: Exception) {
                    trace("failed: ${e.javaClass.simpleName}: ${e.message}")
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) { for (id in turnedOn) turnOff(id) }
                    run.running = false
                    run.at = System.currentTimeMillis()
                    listener?.invoke()
                    try { onDone?.invoke(run) } catch (_: Exception) {}
                }
            }
    }

    /** Forget the last result; nothing happens while a run goes on. */
    fun clear() {
        if (run.running) return
        run.sides = emptyList()
        run.nearby = false
        run.done = 0
        run.total = 0
        run.at = 0L
        listener?.invoke()
    }

    /** Stop after the download that is under way. */
    fun stop() {
        run.running = false
        listener?.invoke()
    }

    /** The profile in use (or held, or nearest) first; with [nearby], the nearest three others after it. */
    private fun pick(context: Context, nearby: Boolean): List<Pair<Int, String>> {
        if (!VpnController.hasTunnel()) return emptyList()
        val usable = WireguardManager.getAllMappings().filter { !it.isLockdown && !it.isCatchAll && !it.oneWireGuard }
        val first =
            (KojikiWgGlobal.currentId()?.takeIf { KojikiWgGlobal.enabled() }
                ?: KojikiWgGlobal.holdId()
                ?: KojikiWgGlobal.nearest(context))
                ?.let { id -> usable.firstOrNull { it.id == id } }
        val out = ArrayList<Pair<Int, String>>()
        if (first != null) out.add(first.id to first.name)
        if (nearby) {
            val from = KojikiWgGeo.origin(context)
            usable.filter { it.id != first?.id }
                .map { m -> m to (from?.let { KojikiWgGeo.km(it, m.name) } ?: Double.MAX_VALUE) }
                .filter { it.second != Double.MAX_VALUE }
                .sortedWith(compareBy({ it.second }, { it.first.name }))
                .take(NEARBY)
                .forEach { out.add(it.first.id to it.first.name) }
        }
        return out
    }

    private suspend fun turnOn(id: Int): Boolean {
        val cfg = WireguardManager.getConfigFilesById(id) ?: return false
        if (cfg.isActive) return false
        if (WireguardManager.oneWireGuardEnabled() || !WireguardManager.canEnableProxy()) return false
        if (!WireguardManager.isValidConfig(id) || !WireguardManager.canEnableProxy(id)) return false
        WireguardManager.enableConfig(cfg)
        var waited = 0
        while (waited < 4000 && !VpnController.hasProxy(ProxyManager.ID_WG_BASE + id)) {
            delay(100)
            waited += 100
        }
        return true
    }

    private suspend fun turnOff(id: Int) {
        // taken into use meanwhile: it stays on
        if (KojikiWgGlobal.currentId() == id || KojikiWgGlobal.holdId() == id) return
        if (KojikiWgOnDemand.isWoken(id)) return
        if (ProxyManager.getAllSelectedApps().any { it.proxyId == ProxyManager.ID_WG_BASE + id }) return
        val cfg = WireguardManager.getConfigFilesById(id) ?: return
        if (cfg.isActive && WireguardManager.canDisableConfig(cfg)) WireguardManager.disableConfig(cfg)
        else if (cfg.isActive) trace("${cfg.name} (wg$id) could NOT be turned off again")
    }

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.VPN, "speed check: $line")
}
