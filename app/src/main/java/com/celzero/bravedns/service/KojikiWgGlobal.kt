/*
 * Fork (白い熊 考直): global WireGuard — every tunnelled app leaves through one profile.
 */
package com.celzero.bravedns.service

import android.content.Context
import com.celzero.bravedns.customui.KojikiDiag
import com.celzero.bravedns.util.Constants.Companion.UID_EVERYBODY
import com.celzero.firestack.backend.Backend
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * 白い熊, 2026-12-12/13: hiding the DNS questions alone leaves the host name of nearly every
 * connection and every destination address readable to the network's operator. With this on, all
 * tunnelled traffic — and with it the DNS-over-HTTPS connection, which rides an app's proxy list
 * (`PersistentState.proxyDns`) — leaves through one WireGuard profile.
 *
 * How it routes: the profile stays an ordinary one. `WireguardManager.getAllPossibleConfigIdsForApp`
 * counts it where upstream counts a catch-all ([isGlobal]) and, while this is [on], never appends
 * the default exit ([close]): a list that would be empty becomes Block. So
 *  - an app bound to a Lockdown profile (Termux on the SSH hub) keeps that profile alone;
 *  - an app bound to another profile uses its own first and this one when that is unhealthy;
 *  - every other app uses this one, and **nothing falls back to a direct exit**.
 *
 * Upstream's own two modes do not fit: "Simple" overrides every binding and switches off
 * on-demand, Compare and the cards' lists; the catch-all flag cannot be turned off, drops the
 * profile from the card list and from KOJIKI_WG_PROFILES, and appends the default exit.
 *
 * States: [State.PROTECTED] the profile is on · [State.BLOCKED] it is off or gone — everything is
 * refused until 白い熊 picks another or goes direct · [State.DIRECT] "go direct" was tapped: the
 * upstream path, until protection is turned back on (it survives a restart on purpose: ending it on
 * a network change would block again in mid-use). There is no silent fallback anywhere.
 *
 * Prefs "kojiki_wg_global". [hold] is the profile 白い熊 chose by hand; without one the nearest by
 * `KojikiWgGeo` is taken when this is turned on.
 */
object KojikiWgGlobal {
    enum class State { OFF, PROTECTED, BLOCKED, DIRECT }

    private const val PREFS = "kojiki_wg_global"
    private const val NONE = -1

    @Volatile private var enabled = false
    @Volatile private var direct = false
    @Volatile private var hold = NONE
    @Volatile private var current = NONE
    // the profile was off when this took it: it is turned off again when this lets go of it
    @Volatile private var ours = false
    // The profile in use is on but carries nothing, and no other could take its place
    // (KojikiWgGlobalProbe): blocked, although it is on. Not stored — after a restart it is found
    // again or it is not.
    @Volatile private var dead = false
    // the profile 白い熊 or the nearest-rule chose, while a failover has put another in its place
    @Volatile private var preferred = NONE
    // the profile 白い熊 chose without holding it ("use ›"): not left for a nearer one while the
    // place stays the same. Any other profile in use may be.
    @Volatile private var picked = NONE
    @Volatile private var sinceMs = 0L
    @Volatile private var reason = ""

    private val lock = Mutex()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** From the application's start, before the first flow. */
    fun load(context: Context) {
        val p = prefs(context)
        enabled = p.getBoolean("enabled", false)
        direct = p.getBoolean("direct", false)
        hold = p.getInt("hold", NONE)
        current = p.getInt("current", NONE)
        ours = p.getBoolean("ours", false)
        preferred = p.getInt("preferred", NONE)
        picked = p.getInt("picked", NONE)
        sinceMs = p.getLong("since", 0L)
        reason = p.getString("reason", "").orEmpty()
    }

    private fun save(context: Context, why: String) {
        sinceMs = System.currentTimeMillis()
        reason = why
        prefs(context).edit()
            .putBoolean("enabled", enabled).putBoolean("direct", direct)
            .putInt("hold", hold).putInt("current", current).putBoolean("ours", ours)
            .putInt("preferred", preferred).putInt("picked", picked)
            .putLong("since", sinceMs).putString("reason", why)
            .apply()
    }

    /** Routing is global right now: on, and not sent direct by hand. */
    fun on(): Boolean = enabled && !direct

    fun enabled(): Boolean = enabled

    /** [id] is the profile every unbound app uses right now. */
    fun isGlobal(id: Int): Boolean = on() && !dead && id == current && id != NONE

    /** [id] must not be turned off by anything that turns idle profiles off. */
    fun keeps(id: Int): Boolean = enabled && id == current && id != NONE

    /** The proxy list of a flow or a lookup while [on]: as it is, and Block instead of nothing. */
    fun close(ids: List<String>): List<String> = if (ids.isEmpty()) listOf(Backend.Block) else ids

    fun holdId(): Int? = hold.takeIf { it != NONE }

    fun currentId(): Int? = current.takeIf { it != NONE }

    fun sinceMs(): Long = sinceMs

    fun reason(): String = reason

    fun state(): State =
        when {
            !enabled -> State.OFF
            direct -> State.DIRECT
            dead -> State.BLOCKED
            current != NONE && WireguardManager.getConfigFilesById(current)?.isActive == true -> State.PROTECTED
            else -> State.BLOCKED
        }

    /** Blocked because the profile in use does not respond (not because it is off). */
    fun dead(): Boolean = dead && on()

    /** The profile in use was chosen by hand, without a hold, since the place last changed. */
    fun pickedByHand(): Boolean = picked != NONE && picked == current

    /** The place changed: a choice made for the old place no longer counts. */
    fun unpick(context: Context) {
        if (picked == NONE) return
        picked = NONE
        prefs(context).edit().putInt("picked", NONE).apply()
    }

    /** The profile a failover moved away from, to return to; null when none did. */
    fun preferredId(): Int? = preferred.takeIf { it != NONE && it != current }

    /**
     * From the failure watch: the profile in use carries nothing. [id] takes its place — or, with
     * null, nothing does and everything is blocked. The profile left is remembered as the one to
     * return to, unless a failover had already moved away from another.
     */
    suspend fun failover(context: Context, id: Int?, why: String, turnedOn: Boolean = false): String? =
        lock.withLock {
            val app = context.applicationContext
            if (!on()) return@withLock "off"
            if (id == null) {
                dead = true
                save(app, why)
                trace("BLOCKED: $why")
                closeAll("kojikiGlobal-dead")
                return@withLock null
            }
            val was = current
            val err = take(app, id, why, turnedOn)
            if (err == null && preferred == NONE) {
                preferred = was
                save(app, why)
            }
            err
        }

    /** From the failure watch: the preferred profile responds again — back to it. */
    suspend fun returnTo(context: Context, id: Int, why: String, turnedOn: Boolean = false): String? =
        lock.withLock {
            if (!on()) return@withLock "off"
            take(context.applicationContext, id, why, turnedOn)
        }

    /** The profile that was blocked for not responding does again. */
    suspend fun revive(context: Context, why: String) =
        lock.withLock {
            if (!dead) return@withLock
            dead = false
            save(context.applicationContext, why)
            trace("no longer blocked: $why")
            closeAll("kojikiGlobal-revived")
        }

    /** The name of the profile in use, or "". */
    fun currentName(): String =
        WireguardManager.getAllMappings().firstOrNull { it.id == current }?.name.orEmpty()

    /**
     * The profile nearest to where the phone is (`KojikiWgGeo`): only profiles whose name tells
     * the server's place, and none with Lockdown or catch-all — those have a job of their own.
     */
    fun nearest(context: Context): Int? {
        val from = KojikiWgGeo.origin(context) ?: return null
        return WireguardManager.getAllMappings()
            .filter { !it.isLockdown && !it.isCatchAll && !it.oneWireGuard }
            .mapNotNull { m -> KojikiWgGeo.km(from, m.name)?.let { m.id to it } }
            .minByOrNull { it.second }
            ?.first
    }

    /**
     * Turn global routing on, through the held profile, else the one last used, else the nearest.
     * Returns null, or why it could not: "no-profile" (nothing to choose from — hold one), or
     * what [take] said.
     */
    suspend fun turnOn(context: Context, by: String): String? =
        lock.withLock {
            val app = context.applicationContext
            val id =
                holdId()?.takeIf { exists(it) }
                    ?: currentId()?.takeIf { exists(it) }
                    ?: nearest(app)
                    ?: return@withLock "no-profile"
            enabled = true
            direct = false
            preferred = NONE
            val err = take(app, id, "turned on $by")
            if (err != null) {
                // on, with a profile that could not be turned on: blocked, and the card says so
                current = id
                ours = false
                save(app, "turned on $by; ${nameOf(id)}: $err")
                trace("on $by, but ${nameOf(id)} (wg$id) could not be turned on: $err — blocked")
                closeAll("kojikiGlobal-on-blocked")
            }
            err
        }

    /** Turn global routing off: the upstream path again, and the profile off if this turned it on. */
    suspend fun turnOff(context: Context, by: String) =
        lock.withLock {
            val app = context.applicationContext
            if (!enabled) return@withLock
            val old = current
            val wasOurs = ours
            enabled = false
            direct = false
            dead = false
            preferred = NONE
            ours = false
            save(app, "turned off $by")
            trace("off $by")
            closeAll("kojikiGlobal-off")
            if (wasOurs) release(app, old)
        }

    /**
     * Hold profile [id] (null: no hold — the profile in use stays until it is changed). While
     * global routing is on the held profile is taken at once. Returns null or the error of [take].
     */
    suspend fun setHold(context: Context, id: Int?, by: String): String? =
        lock.withLock {
            val app = context.applicationContext
            if (id != null && !exists(id)) return@withLock "no such profile"
            hold = id ?: NONE
            picked = NONE
            if (id == null || !enabled) {
                save(app, if (id == null) "hold released $by" else "hold on ${nameOf(id)} $by")
                trace(if (id == null) "hold released $by" else "hold on ${nameOf(id)} (wg$id) $by")
                return@withLock null
            }
            direct = false
            preferred = NONE
            take(app, id, "hold on ${nameOf(id)} $by")
        }

    /**
     * Use profile [id] from now on **without holding it**: global routing is turned on if it was
     * off, a hold on another profile is released, and failover stays free to move on from it.
     * From the speed card's "use ›", the "you are in another country" notification, and the move
     * to the nearest profile ([turnedOn]: the caller turned it on; [byHand] false: not a choice
     * of 白い熊's, so a nearer profile may replace it later).
     */
    suspend fun use(
        context: Context, id: Int, by: String, turnedOn: Boolean = false, byHand: Boolean = true
    ): String? =
        lock.withLock {
            val app = context.applicationContext
            if (!exists(id)) return@withLock "no such profile"
            enabled = true
            direct = false
            hold = NONE
            preferred = NONE
            picked = if (byHand) id else NONE
            take(app, id, "use ${nameOf(id)} $by", turnedOn)
        }

    /** "Go direct": the upstream path until [back]. The profile stays as it is. */
    suspend fun goDirect(context: Context, by: String) =
        lock.withLock {
            if (!enabled || direct) return@withLock
            direct = true
            dead = false
            save(context.applicationContext, "direct $by")
            trace("DIRECT $by — not protected until turned back")
            closeAll("kojikiGlobal-direct")
        }

    /** Back from "go direct". Returns null or the error of [take]. */
    suspend fun back(context: Context, by: String): String? =
        lock.withLock {
            val app = context.applicationContext
            if (!enabled) return@withLock "off"
            direct = false
            val id = holdId()?.takeIf { exists(it) } ?: currentId()?.takeIf { exists(it) } ?: nearest(app)
            if (id == null) {
                save(app, "back from direct $by; no profile")
                closeAll("kojikiGlobal-back-blocked")
                return@withLock "no-profile"
            }
            val err = take(app, id, "back from direct $by")
            if (err != null) {
                save(app, "back from direct $by; ${nameOf(id)}: $err")
                closeAll("kojikiGlobal-back-blocked")
            }
            err
        }

    /** A profile was deleted: it is no longer held or in use. */
    fun forget(context: Context, id: Int) {
        if (hold != id && current != id && preferred != id) return
        if (hold == id) hold = NONE
        if (preferred == id) preferred = NONE
        if (picked == id) picked = NONE
        if (current == id) {
            current = NONE
            ours = false
        }
        save(context.applicationContext, "profile wg$id deleted")
        trace("profile wg$id deleted" + if (enabled && !direct) " — blocked until another is chosen" else "")
    }

    /**
     * A lookup by [uid] is refused outright while blocked — when its proxy list is Block — so that
     * neither a name nor a cached answer gets out. (The list alone would make the resolver's dial
     * fail, which the DNS watchdog would count against the resolver.)
     */
    suspend fun refusesDns(uid: Int, usesMobileNw: Boolean, ssid: String): Boolean {
        if (state() != State.BLOCKED) return false
        val ids = WireguardManager.getAllPossibleConfigIdsForApp(uid, "", 0, "", usesMobileNw, ssid, "")
        return ids.isEmpty() || ids.any { it == Backend.Block }
    }

    // ---- export / import (a trailing entry of wireguard.json) ----

    fun export(): JSONObject =
        JSONObject().put("enabled", enabled).put("direct", direct).put("hold", hold).put("current", current)

    /** [idMap]: a profile's id in the archive → its id here. */
    fun import(context: Context, o: JSONObject?, idMap: Map<Int, Int>) {
        o ?: return
        fun mapped(key: String): Int = idMap[o.optInt(key, NONE)] ?: NONE
        enabled = o.optBoolean("enabled", false)
        direct = o.optBoolean("direct", false)
        hold = mapped("hold")
        current = mapped("current")
        picked = NONE
        // the imported profile comes with its own on/off state: nothing here turned it on
        ours = false
        save(context.applicationContext, "imported")
        trace("imported: ${state().name.lowercase()}, profile ${currentName().ifEmpty { "none" }}")
    }

    // ---- inside ----

    private fun exists(id: Int): Boolean = WireguardManager.getAllMappings().any { it.id == id }

    private fun nameOf(id: Int): String =
        WireguardManager.getAllMappings().firstOrNull { it.id == id }?.name ?: "wg$id"

    /**
     * Make [id] the profile in use: turn it on if it is off, store it, close every open connection
     * (they would keep their old route), and let go of the one used before. Null, or why not.
     */
    private suspend fun take(app: Context, id: Int, why: String, turnedOnForUs: Boolean = false): String? {
        val cfg = WireguardManager.getConfigFilesById(id) ?: return "no such profile"
        var turnedOn = false
        if (!cfg.isActive) {
            if (WireguardManager.oneWireGuardEnabled()) return "simple mode is on"
            if (!WireguardManager.canEnableProxy()) return "another proxy is on"
            if (!WireguardManager.isValidConfig(id) || !WireguardManager.canEnableProxy(id)) return "cannot be turned on"
            WireguardManager.enableConfig(cfg)
            turnedOn = true
        }
        val old = current
        val oldOurs = ours
        dead = false
        if (id == preferred) preferred = NONE
        // taken again while it was ours: still ours
        ours = turnedOn || turnedOnForUs || (old == id && oldOurs)
        current = id
        save(app, why)
        trace("$why → ${cfg.name} (wg$id)" + if (turnedOn) ", turned on" else ", was on")
        closeAll("kojikiGlobal-switch")
        if (old != id && oldOurs) release(app, old)
        return null
    }

    /** Turn off a profile this had turned on — unless it is held on by something else meanwhile. */
    private suspend fun release(app: Context, id: Int) {
        if (id == NONE) return
        // an app is held on it ("Apps on hold"): it stays on for that app
        if (ProxyManager.getAllSelectedApps().any { it.proxyId == ProxyManager.ID_WG_BASE + id }) return
        val cfg = WireguardManager.getConfigFilesById(id) ?: return
        if (!cfg.isActive) return
        if (KojikiWgOnDemand.isWoken(id)) return // an app asked for it: on-demand turns it off when idle
        if (!WireguardManager.canDisableConfig(cfg)) return
        WireguardManager.disableConfig(cfg)
        trace("${cfg.name} (wg$id) turned off again: no longer the global profile")
    }

    private fun closeAll(reason: String) {
        try {
            VpnController.closeConnectionsIfNeeded(UID_EVERYBODY, reason)
        } catch (_: Exception) {
        }
    }

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.VPN, "global wg: $line")
}
