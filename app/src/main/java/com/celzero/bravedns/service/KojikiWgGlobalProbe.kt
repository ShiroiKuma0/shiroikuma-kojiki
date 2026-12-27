/*
 * Fork (白い熊 考直): global WireGuard's failure watch and failover (KojikiWgGlobal).
 */
package com.celzero.bravedns.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.celzero.bravedns.R
import com.celzero.bravedns.customui.KojikiDiag
import com.celzero.bravedns.ui.activity.AppLockActivity
import com.celzero.bravedns.util.UIUtils
import com.celzero.bravedns.util.Utilities
import com.celzero.bravedns.util.Utilities.isAtleastO
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * With everything behind one profile, a profile that stops carrying traffic is the whole phone
 * offline — and nothing may fall back to direct. So this watches the profile in use and, when it
 * is dead, puts the next-nearest one that works in its place; when none does, everything is
 * blocked (`KojikiWgGlobal.failover(null)`) and 白い熊 is told, with "Go direct" one tap away.
 *
 * **Telling a dead profile from a bad line** is the whole difficulty (a hotel Wi-Fi gave 14 and
 * 1.4 Mbit/s minutes apart on 2026-12-13). The signals, read in the engine:
 *  - the handshake's age says nothing while the profile is idle, so it is never used alone;
 *  - "bytes sent grow, bytes received do not" over two ticks, or the engine's own "no route"
 *    status (TNT), only raise a *suspicion*;
 *  - the verdict is an active test: a TCP connection through the profile (`Reaches`, two
 *    addresses, either one counts) **beside the same connection made directly** on kojiki's own
 *    socket, which bypasses the tunnel. Profile fails and direct works, twice at least
 *    [CONFIRM_MS] apart → dead. Both fail → the line is bad: no switch, no penalty.
 * The watch is suspended without a network, for [GRACE_MS] after a network change, and after the
 * phone slept (a tick that comes late).
 *
 * **Failover**: the nearest profiles first (`KojikiWgGeo`), each turned on, tested the same way,
 * and turned off again if it fails; at most [ROUND] a round. A profile found dead is passed over
 * for 30 min, doubling up to 6 h. A **held** profile is never left: it dying blocks at once.
 * While blocked a round is tried again after 1, 2, 5, then every 15 min, and at once when the
 * network changes. **Speed never switches anything** — every switch changes the public address
 * and breaks every open connection (白い熊, 2026-12-13: on failure only).
 *
 * **Return**: the profile a failover moved away from is tried again once its penalty is over,
 * only with the screen off and next to no traffic, so that nothing in use is cut — and only when
 * it is nearer than the one in use (白い熊, 2026-12-27: in Prague the phone went back from Praha
 * to Wien after a failover, and stayed there).
 *
 * **Nearest**: with no location held and none chosen by hand ("use ›"), a profile in use that is
 * not the nearest is left for the nearest one, under the same quiet conditions, whatever put it
 * there ([maybeMove]).
 *
 * When the country changes (the time zone says so) a notification names the profile now nearest
 * and offers it; with no location held the move is made by itself once the phone is quiet.
 */
object KojikiWgGlobalProbe {
    const val ACTION_BLOCKED = "com.celzero.bravedns.intent.action.KOJIKI_GLOBAL_BLOCKED"

    private const val TICK_MS = 10_000L
    private const val CONFIRM_MS = 15_000L
    private const val GRACE_MS = 20_000L
    private const val HEALTH_EVERY_MS = 5 * 60_000L
    private const val RETURN_EVERY_MS = 60_000L
    private const val PLACE_EVERY_MS = 5 * 60_000L
    private const val LOOKUP_EVERY_MS = 10 * 60_000L
    private const val SUSPECT_TX = 2048L
    private const val IDLE_BYTES = 4096L
    private const val ROUND = 5
    private const val PENALTY_MS = 30 * 60_000L
    private const val PENALTY_MAX_MS = 6 * 60 * 60_000L
    private const val DIRECT_TIMEOUT_MS = 4000
    private const val NOTIF_ID = 10089
    private const val PREFS = "kojiki_wg_global_probe"
    private val TARGETS = listOf("1.1.1.1:443", "9.9.9.9:443")
    private val RETRY_MS = longArrayOf(60_000L, 120_000L, 300_000L, 900_000L)

    private class Penalty(var until: Long, var span: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val busy = Mutex()
    private val penalties = ConcurrentHashMap<Int, Penalty>()
    @Volatile private var app: Context? = null
    @Volatile private var networkUp = true
    @Volatile private var graceUntil = 0L
    private var lastTick = 0L
    private var watched = -1
    private var lastTx = -1L
    private var lastRx = -1L
    private var flat = 0
    private var fails = 0
    private var firstFailAt = 0L
    private var lastHealthAt = 0L
    private var lineBadTraced = false
    private var retryIdx = 0
    @Volatile private var nextRetryAt = 0L
    private var lastReturnAt = 0L
    private var minuteBytes = -1L
    private var minuteAt = 0L
    private var idleMinute = false
    private var lastPlaceAt = 0L
    @Volatile private var netDirty = true
    private var lastLookupAt = 0L

    private fun now() = SystemClock.elapsedRealtime()

    /** From the application's start. The loop costs nothing while global WireGuard is off. */
    fun start(context: Context) {
        if (app != null) return
        app = context.applicationContext
        scope.launch {
            while (isActive) {
                delay(TICK_MS)
                try {
                    busy.withLock { tick() }
                } catch (e: Exception) {
                    trace("watch: ${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
    }

    /** From BraveVPNService.onNetworkChange: the VPN has ([up]) or has lost its network. */
    fun onNetwork(up: Boolean) {
        networkUp = up
        graceUntil = now() + GRACE_MS
        if (up) netDirty = true // perhaps another network: ask again where it is
        // a new network is a new chance for whatever was blocked
        if (up && KojikiWgGlobal.dead()) nextRetryAt = graceUntil
    }

    /** "Retry" on the card or the notification: try the blocked profile, then the others, now. */
    fun retryNow() {
        val context = app ?: return
        scope.launch {
            try {
                busy.withLock { if (KojikiWgGlobal.dead()) retry(context, "by hand") }
            } catch (e: Exception) {
                trace("retry: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    private fun reset() {
        flat = 0
        fails = 0
        lastTx = -1L
        lastRx = -1L
        lineBadTraced = false
    }

    private suspend fun tick() {
        val context = app ?: return
        val t = now()
        // a tick that comes late: the phone slept. The first seconds after a wake prove nothing.
        if (lastTick != 0L && t - lastTick > 3 * TICK_MS) graceUntil = t + GRACE_MS
        lastTick = t

        // Where the network is: asked after a network change, at most every LOOKUP_EVERY_MS (this
        // hotel line reports a "change" every 20–60 s), and only while global WireGuard is enabled.
        if (netDirty && networkUp && t >= graceUntil && KojikiWgGlobal.enabled() &&
            (lastLookupAt == 0L || t - lastLookupAt >= LOOKUP_EVERY_MS)
        ) {
            lastLookupAt = t
            val err = KojikiWgGeo.lookup(context)
            if (err == null) {
                netDirty = false
                lastPlaceAt = t
                checkPlace(context)
            } else {
                trace("place lookup failed: $err")
            }
        }
        if (t - lastPlaceAt >= PLACE_EVERY_MS) {
            lastPlaceAt = t
            checkPlace(context)
        }
        if (!KojikiWgGlobal.on() || !VpnController.hasTunnel()) return reset()
        if (!networkUp || t < graceUntil) return reset()

        if (KojikiWgGlobal.dead()) {
            if (t >= nextRetryAt) retry(context, "after ${RETRY_MS[retryIdx.coerceAtMost(RETRY_MS.size - 1)] / 60_000} min")
            return
        }
        if (KojikiWgGlobal.state() != KojikiWgGlobal.State.PROTECTED) return reset()
        val id = KojikiWgGlobal.currentId() ?: return reset()
        val pid = ProxyManager.ID_WG_BASE + id
        if (watched != id) {
            watched = id
            reset()
            lastHealthAt = t
        }

        val st = try { VpnController.getProxyStats(pid) } catch (_: Exception) { null }
        if (st == null) return // the engine does not hold it (yet): nothing to judge
        val status = try { VpnController.getProxyStatusById(pid).first } catch (_: Exception) { null }
        if (lastTx >= 0) {
            val dTx = st.tx - lastTx
            val dRx = st.rx - lastRx
            flat = if (dTx >= SUSPECT_TX && dRx <= 0L) flat + 1 else 0
        }
        lastTx = st.tx
        lastRx = st.rx
        trackIdle(t, st.rx + st.tx)

        val suspect = flat >= 2 || status == UIUtils.ProxyStatus.TNT.id
        val health = t - lastHealthAt >= HEALTH_EVERY_MS
        if (suspect || health || fails > 0) {
            lastHealthAt = t
            val ok = reaches(pid) ?: return
            if (ok) {
                if (fails > 0) trace("${nameOf(id)} (wg$id) answers again")
                fails = 0
                flat = 0
                lineBadTraced = false
            } else if (!direct()) {
                // nothing gets out directly either: the line, not the profile
                if (!lineBadTraced) trace("${nameOf(id)} (wg$id) does not answer, and nothing does directly: the line is bad — no switch")
                lineBadTraced = true
                fails = 0
            } else {
                if (fails == 0) firstFailAt = t
                fails++
                trace("${nameOf(id)} (wg$id) does not answer while a direct connection does ($fails)")
                if (fails >= 2 && t - firstFailAt >= CONFIRM_MS) {
                    reset()
                    onDead(context, id, (t - firstFailAt) / 1000)
                }
            }
            return
        }
        if (!maybeMove(context, t)) maybeReturn(context, t)
    }

    private fun trackIdle(t: Long, bytes: Long) {
        if (minuteAt == 0L || watched != minuteWatched) {
            minuteAt = t
            minuteBytes = bytes
            minuteWatched = watched
            idleMinute = false
            return
        }
        if (t - minuteAt >= 60_000L) {
            idleMinute = bytes - minuteBytes < IDLE_BYTES
            minuteAt = t
            minuteBytes = bytes
        }
    }
    private var minuteWatched = -1

    /** The profile in use is dead: another takes its place, or everything is blocked. */
    private suspend fun onDead(context: Context, id: Int, forS: Long) {
        penalise(id)
        val name = nameOf(id)
        if (KojikiWgGlobal.holdId() == id) {
            KojikiWgGlobal.failover(context, null, "the held profile $name (wg$id) does not answer")
            blocked(context, context.getString(R.string.kojiki_gw_n_blocked_held, name), "held profile dead: $name")
            return
        }
        val took = round(context, id)
        if (took != null) {
            notify(
                context,
                context.getString(R.string.kojiki_gw_n_switched_title, nameOf(took)),
                context.getString(R.string.kojiki_gw_n_switched_text, name, forS.toInt()),
                actions = false)
        } else if (changedByHand(id)) {
            trace("failover dropped: the profile was changed by hand meanwhile")
        } else {
            KojikiWgGlobal.failover(context, null, "$name (wg$id) does not answer and no other profile works")
            blocked(context, context.getString(R.string.kojiki_gw_n_blocked_text, name), "no profile works; last: $name")
        }
    }

    /** Global WireGuard was turned off, sent direct, or given another profile since [id] was judged. */
    private fun changedByHand(id: Int): Boolean = !KojikiWgGlobal.on() || KojikiWgGlobal.currentId() != id

    private fun blocked(context: Context, text: String, reason: String) {
        retryIdx = 0
        nextRetryAt = now() + RETRY_MS[0]
        notify(context, context.getString(R.string.kojiki_gw_n_blocked_title), text, actions = true)
        runCatching {
            context.sendBroadcast(
                Intent(ACTION_BLOCKED)
                    .putExtra("reason", reason)
                    .putExtra("at_ms", System.currentTimeMillis().toString()))
        }
    }

    /**
     * Try the nearest profiles that are not passed over; the first that answers takes the place
     * of [deadId]. Returns its id, or null when none of them works.
     */
    private suspend fun round(context: Context, deadId: Int): Int? {
        val from = KojikiWgGeo.origin(context)
        val t = now()
        val candidates =
            WireguardManager.getAllMappings()
                .filter { !it.isLockdown && !it.isCatchAll && !it.oneWireGuard && it.id != deadId }
                .filter { (penalties[it.id]?.until ?: 0L) <= t }
                .map { m -> m to (from?.let { KojikiWgGeo.km(it, m.name) } ?: Double.MAX_VALUE) }
                // without a known place every distance is the same: nothing to go by but the name
                .sortedWith(compareBy({ it.second }, { it.first.name }))
                .take(ROUND)
                .map { it.first }
        for (c in candidates) {
            // 白い熊 chose meanwhile: that choice stands (the callers test the same before blocking)
            if (changedByHand(deadId)) return null
            val ok = tryProfile(c.id)
            if (ok) {
                val err = KojikiWgGlobal.failover(context, c.id, "${nameOf(deadId)} did not answer; failover", leftOn)
                if (err == null) return c.id
                trace("failover to ${c.name} (wg${c.id}) refused: $err")
            } else {
                penalise(c.id)
            }
        }
        if (candidates.isEmpty()) trace("failover: no other profile to try")
        return null
    }

    /**
     * Does profile [id] carry traffic? Turned on for the test when it is off, and off again when
     * it fails — when it passes it is left on for the caller to take.
     */
    private suspend fun tryProfile(id: Int): Boolean {
        leftOn = false
        val cfg = WireguardManager.getConfigFilesById(id) ?: return false
        val pid = ProxyManager.ID_WG_BASE + id
        var turnedOn = false
        if (!cfg.isActive) {
            if (WireguardManager.oneWireGuardEnabled() || !WireguardManager.canEnableProxy()) return false
            if (!WireguardManager.isValidConfig(id) || !WireguardManager.canEnableProxy(id)) return false
            WireguardManager.enableConfig(cfg)
            turnedOn = true
            // the engine holds a profile within milliseconds of the add
            var waited = 0
            while (waited < 5000 && runCatching { VpnController.getProxyStats(pid) }.getOrNull() == null) {
                delay(200)
                waited += 200
            }
        }
        val ok = reaches(pid) == true
        trace("tried ${cfg.name} (wg$id): " + (if (ok) "answers" else "no answer") + if (turnedOn) ", turned on for the test" else "")
        if (!ok && turnedOn) {
            val fresh = WireguardManager.getConfigFilesById(id)
            if (fresh != null && fresh.isActive && WireguardManager.canDisableConfig(fresh)) WireguardManager.disableConfig(fresh)
        }
        leftOn = ok && turnedOn
        return ok
    }

    // the profile the last tryProfile passed was turned on by it, and is left on for the caller
    private var leftOn = false

    /** While blocked: does the profile answer again? If not, and it is not held, another round. */
    private suspend fun retry(context: Context, why: String) {
        val id = KojikiWgGlobal.currentId()
        if (id != null && !direct()) {
            // nothing gets out directly either: no verdict, and no step up in the waiting
            nextRetryAt = now() + RETRY_MS[0]
            trace("retry $why: nothing answers directly either — the line; next in 1 min")
            return
        }
        val cfg = id?.let { WireguardManager.getConfigFilesById(it) }
        if (id != null && cfg != null && cfg.isActive && reaches(ProxyManager.ID_WG_BASE + id) == true) {
            penalties.remove(id)
            KojikiWgGlobal.revive(context, "${cfg.name} (wg$id) answers again (retry $why)")
            notify(
                context,
                context.getString(R.string.kojiki_gw_n_back_title, cfg.name),
                context.getString(R.string.kojiki_gw_n_back_text),
                actions = false)
            return
        }
        if (id != null && KojikiWgGlobal.holdId() != id) {
            // the round's own "白い熊 chose meanwhile" test compares with the profile in use
            val took = round(context, id)
            if (took == null && changedByHand(id)) return
            if (took != null && !KojikiWgGlobal.dead()) {
                notify(
                    context,
                    context.getString(R.string.kojiki_gw_n_switched_title, nameOf(took)),
                    context.getString(R.string.kojiki_gw_n_back_text),
                    actions = false)
                return
            }
        }
        retryIdx = (retryIdx + 1).coerceAtMost(RETRY_MS.size - 1)
        nextRetryAt = now() + RETRY_MS[retryIdx]
        trace("retry $why: still nothing; next in ${RETRY_MS[retryIdx] / 60_000} min")
    }

    /** Back to the profile a failover moved away from — only when nothing in use would be cut. */
    private suspend fun maybeReturn(context: Context, t: Long) {
        val pref = KojikiWgGlobal.preferredId() ?: return
        if (t - lastReturnAt < RETURN_EVERY_MS) return
        lastReturnAt = t
        if ((penalties[pref]?.until ?: 0L) > t) return
        if (!idleMinute) return
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive != false) return
        if (!nearer(context, pref, KojikiWgGlobal.currentId() ?: return)) return
        if (tryProfile(pref)) {
            val err = KojikiWgGlobal.returnTo(context, pref, "${nameOf(pref)} answers again; back to it", leftOn)
            if (err == null) {
                penalties.remove(pref)
                notify(
                    context,
                    context.getString(R.string.kojiki_gw_n_back_title, nameOf(pref)),
                    context.getString(R.string.kojiki_gw_n_back_text),
                    actions = false)
            }
        } else {
            penalise(pref)
        }
    }

    /**
     * Is the server of profile [a] nearer than that of [b]? A profile without a known place is the
     * farthest; when neither has one, or "here" is unknown, distance says nothing and it is true.
     */
    private fun nearer(context: Context, a: Int, b: Int): Boolean {
        val from = KojikiWgGeo.origin(context) ?: return true
        val ka = KojikiWgGeo.km(from, nameOf(a))
        val kb = KojikiWgGeo.km(from, nameOf(b))
        if (ka == null && kb == null) return true
        return (ka ?: Double.MAX_VALUE) < (kb ?: Double.MAX_VALUE)
    }

    private fun penalise(id: Int) {
        val p = penalties[id]
        val span = if (p == null) PENALTY_MS else (p.span * 2).coerceAtMost(PENALTY_MAX_MS)
        penalties[id] = Penalty(now() + span, span)
        trace("${nameOf(id)} (wg$id) passed over for ${span / 60_000} min")
    }

    /** A TCP connection through proxy [pid] to either address; null = the engine cannot say. */
    private suspend fun reaches(pid: String): Boolean? {
        var any = false
        for (target in TARGETS) {
            val r = try { VpnController.kojikiReaches(pid, target) } catch (_: Exception) { null } ?: continue
            any = true
            if (r) return true
        }
        return if (any) false else null
    }

    /** The same connection on kojiki's own socket, which leaves outside the tunnel. */
    private fun direct(): Boolean {
        for (target in TARGETS) {
            val host = target.substringBefore(':')
            val port = target.substringAfter(':').toInt()
            try {
                Socket().use { it.connect(InetSocketAddress(host, port), DIRECT_TIMEOUT_MS) }
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    /**
     * The country changed (白い熊, 2026-12-13: after a flight the phone must not sit on a profile a
     * continent away). A notification names the nearest profile and offers "Use" and "Compare
     * nearby"; and when no location is held, the move to the nearest profile is made by itself
     * once the screen is off and the phone is quiet ([maybeMove]) — a change of place, not a
     * ranking by speed. A held location is never left.
     */
    private fun checkPlace(context: Context) {
        val label = KojikiWgGeo.originText(context).ifEmpty { return }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nearest = KojikiWgGlobal.nearest(context) ?: return
        // "the place changed" = another profile is nearest now: that also sees a move inside a
        // large country, and says nothing about a move that changes nothing
        val key = nearest.toString()
        val was = prefs.getString("place_nearest", "").orEmpty()
        if (was == key) return
        prefs.edit().putString("place_nearest", key).apply()
        if (was.isEmpty()) return
        KojikiWgGlobal.unpick(context)
        if (!KojikiWgGlobal.enabled()) return
        if (nearest == KojikiWgGlobal.currentId()) return
        val held = KojikiWgGlobal.holdId() != null
        prefs.edit().putBoolean("move", !held).apply()
        trace(
            "place changed: now $label; nearest now ${nameOf(nearest)}, in use ${KojikiWgGlobal.currentName()}" +
                if (held) " (held: stays)" else "; to be moved when the phone is quiet")
        notify(
            context,
            context.getString(R.string.kojiki_gw_n_place_title, label),
            context.getString(
                if (held) R.string.kojiki_gw_n_place_text_held else R.string.kojiki_gw_n_place_text,
                nameOf(nearest), KojikiWgGlobal.currentName()),
            actions = false, placeFor = nearest)
    }

    /**
     * Move to the nearest profile, unseen: after a change of place, and whenever the profile in
     * use is neither held nor chosen by hand and a nearer one exists. True when it tried.
     */
    private suspend fun maybeMove(context: Context, t: Long): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val placeChanged = prefs.getBoolean("move", false)
        fun done() = prefs.edit().putBoolean("move", false).apply()
        if (!placeChanged) {
            // the cheap tests first: this runs on every quiet tick
            if (!idleMinute || KojikiWgGlobal.holdId() != null || KojikiWgGlobal.pickedByHand()) return false
        }
        val nearest = KojikiWgGlobal.nearest(context)
        // settled by hand meanwhile, or nothing to move to
        val current = KojikiWgGlobal.currentId()
        if (nearest == null || current == null || KojikiWgGlobal.holdId() != null || KojikiWgGlobal.pickedByHand() ||
            // another server of the same city is no reason to change the address
            !nearer(context, nearest, current)
        ) {
            if (placeChanged) done()
            return false
        }
        if (t - lastMoveAt < RETURN_EVERY_MS) return false
        if (!idleMinute) return false
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive != false) return false
        if ((penalties[nearest]?.until ?: 0L) > t) return false
        lastMoveAt = t
        val was = KojikiWgGlobal.currentName()
        if (tryProfile(nearest)) {
            val err = KojikiWgGlobal.use(
                context, nearest,
                if (placeChanged) "after a change of country" else "as the nearest; ${was.ifEmpty { "none" }} was farther",
                leftOn, byHand = false)
            if (err == null) {
                done()
                notify(
                    context,
                    context.getString(R.string.kojiki_gw_n_moved_title, nameOf(nearest)),
                    context.getString(
                        if (placeChanged) R.string.kojiki_gw_n_moved_text else R.string.kojiki_gw_n_moved_nearer_text, was),
                    actions = false)
            } else {
                trace("move to ${nameOf(nearest)} refused: $err")
            }
        } else {
            penalise(nearest)
        }
        return true
    }
    private var lastMoveAt = 0L

    /** "Compare nearby" from the notification: the speed check's nearby run, and its outcome. */
    private fun compareNearby(context: Context) {
        KojikiSpeedCheck.onDone = { run ->
            KojikiSpeedCheck.onDone = null
            val best = run.sides.filter { it.id != KojikiSpeedCheck.DIRECT && it.median() != null }.maxByOrNull { it.median()!! }
            val inUse = run.sides.firstOrNull { it.id == KojikiWgGlobal.currentId() }
            if (best != null) {
                val text =
                    if (KojikiSpeedCheck.unstable(run)) context.getString(R.string.kojiki_speed_unstable)
                    else context.getString(
                        R.string.kojiki_gw_n_compared_text,
                        best.name, best.median(), inUse?.name ?: KojikiWgGlobal.currentName(), inUse?.median() ?: 0.0)
                notify(
                    context, context.getString(R.string.kojiki_gw_n_compared_title), text,
                    actions = false,
                    placeFor = best.id.takeIf { it != KojikiWgGlobal.currentId() }, compare = false)
            }
        }
        KojikiSpeedCheck.start(context, nearby = true)
    }

    private fun nameOf(id: Int): String =
        WireguardManager.getAllMappings().firstOrNull { it.id == id }?.name ?: "wg$id"

    /** [placeFor]: a profile to offer with "Use …" (and, with [compare], "Compare nearby"). */
    private fun notify(
        context: Context, title: String, text: String, actions: Boolean,
        placeFor: Int? = null, compare: Boolean = true
    ) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (isAtleastO()) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        FirewallManager.NOTIF_CHANNEL_ID_FIREWALL_ALERTS,
                        context.getString(R.string.notif_channel_firewall_alerts),
                        NotificationManager.IMPORTANCE_HIGH))
            }
            val open =
                Utilities.getActivityPendingIntent(
                    context, Intent(context, AppLockActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT, mutable = false)
            val b =
                NotificationCompat.Builder(context, FirewallManager.NOTIF_CHANNEL_ID_FIREWALL_ALERTS)
                    .setSmallIcon(R.drawable.ic_notification_icon)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
            fun action(code: Int, what: String, label: String, id: Int = -1) =
                b.addAction(
                    0, label,
                    Utilities.getBroadcastPendingIntent(
                        context, code,
                        Intent(context, Actions::class.java).setAction(what).putExtra(Actions.EXTRA_ID, id),
                        PendingIntent.FLAG_UPDATE_CURRENT, mutable = false))
            if (actions) {
                action(1, Actions.DIRECT, context.getString(R.string.kojiki_gw_go_direct))
                action(2, Actions.RETRY, context.getString(R.string.kojiki_gw_retry))
            }
            if (placeFor != null) {
                action(3, Actions.USE, context.getString(R.string.kojiki_gw_n_use, nameOf(placeFor)), placeFor)
                if (compare) action(4, Actions.COMPARE, context.getString(R.string.kojiki_gw_n_compare))
            }
            nm.notify(NOTIF_ID, b.build())
        } catch (e: Exception) {
            trace("notification failed: ${e.message}")
        }
    }

    /** The two buttons of the "blocked" notification. Not exported: only this app can send them. */
    class Actions : BroadcastReceiver() {
        companion object {
            const val DIRECT = "com.celzero.bravedns.kojiki.GLOBAL_DIRECT"
            const val RETRY = "com.celzero.bravedns.kojiki.GLOBAL_RETRY"
            const val USE = "com.celzero.bravedns.kojiki.GLOBAL_USE"
            const val COMPARE = "com.celzero.bravedns.kojiki.GLOBAL_COMPARE"
            const val EXTRA_ID = "id"
        }

        override fun onReceive(context: Context, intent: Intent) {
            val appCtx = context.applicationContext
            (appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIF_ID)
            when (intent.action) {
                RETRY -> retryNow()
                COMPARE -> compareNearby(appCtx)
                USE -> {
                    val id = intent.getIntExtra(EXTRA_ID, -1)
                    if (id < 0) return
                    val pending = goAsync()
                    scope.launch {
                        try {
                            KojikiWgGlobal.use(appCtx, id, "from the notification")
                            appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("move", false).apply()
                        } finally {
                            pending.finish()
                        }
                    }
                }
                DIRECT -> {
                    val pending = goAsync()
                    scope.launch {
                        try {
                            KojikiWgGlobal.goDirect(appCtx, "from the notification")
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }
        }
    }

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.VPN, "global wg watch: $line")
}
