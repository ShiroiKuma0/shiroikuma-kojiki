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
package com.celzero.bravedns.customui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.database.WgConfigFilesImmutable
import com.celzero.bravedns.service.KojikiWgApps
import com.celzero.bravedns.service.KojikiWgProxy
import com.celzero.bravedns.service.ProxyManager
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.service.WireguardManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fork (白い熊 考直): one action on many WireGuard profiles (白い熊, 2026-12-07) — with tens of
 * profiles, adding an app to each list or turning each on by hand is not workable.
 *
 * On the WireGuard page (Advanced): a **long tap** on a profile starts the selection with that
 * profile ticked; from then on a **tap** on a profile ticks or unticks it; a **second long tap**
 * opens the menu — select all / none / the ones that are on, turn on / off, local proxy on / off,
 * allow an app on the local proxies, add apps to the lists, remove apps from them, delete, done.
 * While selecting, the cards show their own lines only (no app list, no working switch), so a
 * tap can only tick. The pill at the end of the line under the Simple / Advanced switch says how
 * many are ticked and opens the same menu; "back" ends the selection. Every action ends in a
 * dialog that says what was done and what was left out, with the reason. Upstream's layouts are
 * not edited: the pill is hung into the page at run time, the tick is drawn on a cover view of ours over the card.
 */
object KojikiWgBatch {
    private const val M_ALL = 1
    private const val M_NONE = 2
    private const val M_ON_ONLY = 3
    private const val M_TURN_ON = 4
    private const val M_TURN_OFF = 5
    private const val M_PROXY_ON = 6
    private const val M_PROXY_OFF = 7
    private const val M_ALLOW = 8
    private const val M_ADD = 9
    private const val M_REMOVE = 10
    private const val M_DELETE = 11
    private const val M_DONE = 12
    private const val M_BIND = 13
    private const val M_UNBIND = 14
    private const val M_MOVE = 15

    @Volatile var selecting = false
        private set
    private val picked = LinkedHashSet<Int>()
    // weak: the page must not be kept alive by standing here; its refresh hangs on the pill as a tag
    private var entry = java.lang.ref.WeakReference<TextView>(null)
    private var back: androidx.activity.OnBackPressedCallback? = null

    private fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    fun isPicked(id: Int): Boolean = selecting && picked.contains(id)

    private fun pill(context: Context, label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            text = label
            textSize = 13f
            val accent = KojikiDialog.accentOf(context)
            setTextColor(accent)
            background =
                GradientDrawable().apply {
                    cornerRadius = dp(context, 100f).toFloat()
                    setStroke(dp(context, 1.25f).coerceAtLeast(1), accent)
                }
            setPaddingRelative(dp(context, 14f), dp(context, 5f), dp(context, 14f), dp(context, 5f))
            setOnClickListener { onClick() }
        }

    /**
     * Hang the pill into the page: at the end of the line of [besideId] (the line under the
     * Simple / Advanced switch), which gets end padding so that its text stays clear of it.
     * [onChanged] reads the list of profiles again.
     */
    fun attachEntry(
        activity: androidx.activity.ComponentActivity, root: ConstraintLayout, besideId: Int, onChanged: () -> Unit
    ): View {
        val context = root.context
        selecting = false
        picked.clear()
        lateinit var pillView: TextView
        pillView = pill(context, "") { showMenu(pillView) }
        pillView.id = R.id.kojiki_wg_batch
        pillView.setTag(R.id.kojiki_wg_apps_refresh, onChanged)
        entry = java.lang.ref.WeakReference(pillView)
        root.addView(
            pillView,
            ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply {
                    topToTop = besideId
                    bottomToBottom = besideId
                    endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
                    marginEnd = dp(context, 12f)
                })
        root.findViewById<View>(besideId)?.let {
            it.setPaddingRelative(it.paddingStart, it.paddingTop, dp(context, 130f), it.paddingBottom)
        }
        back =
            object : androidx.activity.OnBackPressedCallback(false) {
                override fun handleOnBackPressed() = end()
            }.also { activity.onBackPressedDispatcher.addCallback(activity, it) }
        paintEntry()
        return pillView
    }

    private fun paintEntry() {
        val v = entry.get() ?: return
        val context = v.context
        v.text =
            (if (selecting) context.getString(R.string.kojiki_wgbatch_selected, picked.size)
            else context.getString(R.string.kojiki_wgbatch_select)) + "  ›"
        v.typeface = if (selecting) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        (v.background as? GradientDrawable)?.setStroke(
            dp(context, if (selecting) 3f else 1.25f), KojikiDialog.accentOf(context))
        back?.isEnabled = selecting
    }

    // The covers of the cards on screen (weak). A tick repaints these and nothing else: on
    // 0.5.8+072…+074 every tick made the whole list bind again, and the page jumped.
    private val covers: MutableSet<View> =
        java.util.Collections.newSetFromMap(java.util.WeakHashMap<View, Boolean>())

    /**
     * A card's cover — a view of ours, the card's last child — now stands for profile [id].
     * While selecting it takes every touch on the card and carries the tick. The card's own
     * foreground is never touched: MaterialCardView draws its frame there, and setting it (as
     * +072…+074 did) removed the frames and lost the ticks again on the card's next update.
     */
    fun bindCover(cover: View, id: Int, anchor: View) {
        covers.add(cover)
        cover.setTag(R.id.kojiki_wg_batch, id)
        cover.setOnClickListener { onTap(id) }
        cover.setOnLongClickListener { onLongTap(id, anchor); true }
        paintCover(cover)
    }

    private fun paintCover(cover: View) {
        val id = cover.getTag(R.id.kojiki_wg_batch) as? Int ?: return
        cover.visibility = if (selecting) View.VISIBLE else View.GONE
        val context = cover.context
        cover.background =
            if (!isPicked(id)) null
            else {
                val accent = KojikiDialog.accentOf(context)
                GradientDrawable().apply {
                    cornerRadius = (cover.parent as? com.google.android.material.card.MaterialCardView)?.radius ?: 0f
                    setColor(KojikiDialog.withAlpha(accent, 0.14f))
                    setStroke(dp(context, 3f), accent)
                }
            }
    }

    /** The selection changed: the pill and the covers follow. Nothing is bound again. */
    private fun changed() {
        paintEntry()
        for (c in covers.toList()) paintCover(c)
    }

    /** An action changed the profiles themselves: the list is read again. */
    private fun reload() {
        changed()
        @Suppress("UNCHECKED_CAST")
        (entry.get()?.getTag(R.id.kojiki_wg_apps_refresh) as? (() -> Unit))?.invoke()
    }

    private fun end() {
        selecting = false
        picked.clear()
        changed()
    }

    /** A tap on a profile's card: true when it was taken as a tick (the selection is on). */
    fun onTap(id: Int): Boolean {
        if (!selecting) return false
        if (!picked.add(id)) picked.remove(id)
        changed()
        return true
    }

    /** A long tap on a profile's card: the first starts the selection, a later one opens the menu. */
    fun onLongTap(id: Int, anchor: View) {
        if (!selecting) {
            selecting = true
            picked.clear()
            picked.add(id)
            changed()
        } else {
            showMenu(anchor)
        }
    }

    /** Start (or widen) the selection with these profiles — a group's "Select its profiles". */
    fun select(ids: Collection<Int>) {
        selecting = true
        picked.addAll(ids)
        changed()
    }

    /**
     * A list of every group to move something into, the top level first. [movingGroup] is the
     * group being moved, if one is: it and what is under it are left out.
     */
    fun pickGroup(context: Context, movingGroup: String?, onPick: (String) -> Unit) {
        val tree = com.celzero.bravedns.service.KojikiWgTree
        val targets =
            listOf(tree.ROOT to context.getString(R.string.kojiki_wgtree_top)) +
                tree.groupPaths(context).filter { movingGroup == null || !tree.isUnder(context, it.first, movingGroup) }
        KojikiDialog.show(
            context, context.getString(R.string.kojiki_wgtree_move),
            listOf(KojikiDialog.Action(context.getString(R.string.lbl_cancel), main = true))
        ) { box, dialog ->
            for ((id, label) in targets) {
                box.addView(KojikiDialog.row(context, label) {
                    dialog.dismiss()
                    onPick(id)
                })
            }
        }
    }

    private fun profiles(): List<WgConfigFilesImmutable> =
        WireguardManager.getAllMappings().filter { !it.oneWireGuard }.sortedBy { it.name.lowercase() }

    private fun showMenu(anchor: View) {
        val context = anchor.context
        if (!selecting) {
            selecting = true
            picked.clear()
            changed()
        }
        val all = profiles()
        val chosen = all.filter { picked.contains(it.id) }
        val some = chosen.isNotEmpty()
        fun item(id: Int, label: Int, icon: Int, opens: Boolean = false, danger: Boolean = false, divider: Boolean = false) =
            CustomUi.MenuItem(id, context.getString(label), icon = icon, opens = opens, danger = danger, dividerBefore = divider)
        val items = ArrayList<CustomUi.MenuItem>()
        items.add(item(M_ALL, R.string.kojiki_wgbatch_all, R.drawable.ic_tick))
        items.add(item(M_NONE, R.string.kojiki_wgbatch_none, R.drawable.ic_tick_normal))
        items.add(item(M_ON_ONLY, R.string.kojiki_wgbatch_on_only, R.drawable.ic_check_circle))
        if (some) {
            items.add(item(M_TURN_ON, R.string.kojiki_wgbatch_op_on, R.drawable.ic_wireguard_icon, divider = true))
            items.add(item(M_TURN_OFF, R.string.kojiki_wgbatch_op_off, R.drawable.ic_stop))
            // the four that put apps on the lists or take them off stand together, each named
            // by what it does to the switch (白い熊, 2026-12-08)
            items.add(item(M_ADD, R.string.kojiki_wgbatch_op_add, R.drawable.ic_add, opens = true, divider = true))
            items.add(item(M_BIND, R.string.kojiki_wgbatch_op_bind, R.drawable.ic_tick, opens = true))
            items.add(item(M_UNBIND, R.string.kojiki_wgbatch_op_unbind, R.drawable.ic_tick_normal, opens = true))
            items.add(item(M_REMOVE, R.string.kojiki_wgbatch_op_remove, R.drawable.ic_delete_small, opens = true))
            items.add(item(M_PROXY_ON, R.string.kojiki_wgbatch_op_proxy_on, R.drawable.ic_proxy, divider = true))
            items.add(item(M_PROXY_OFF, R.string.kojiki_wgbatch_op_proxy_off, R.drawable.ic_proxy))
            items.add(item(M_ALLOW, R.string.kojiki_wgbatch_op_allow, R.drawable.ic_app_info, opens = true))
            items.add(item(M_MOVE, R.string.kojiki_wgtree_move, R.drawable.ic_arrow_down_small, opens = true, divider = true))
            items.add(item(M_DELETE, R.string.kojiki_wgbatch_op_delete, R.drawable.ic_delete, opens = true, danger = true, divider = true))
        }
        items.add(item(M_DONE, R.string.kojiki_wgbatch_op_done, R.drawable.ic_tick, divider = true))
        CustomUi.showMenu(anchor, items) { which ->
            when (which) {
                M_ALL -> { picked.addAll(all.map { it.id }); changed() }
                M_NONE -> { picked.clear(); changed() }
                M_ON_ONLY -> { picked.clear(); picked.addAll(all.filter { it.isActive }.map { it.id }); changed() }
                M_DONE -> end()
                else -> act(context, which, chosen)
            }
        }
    }

    private fun act(context: Context, which: Int, chosen: List<WgConfigFilesImmutable>) {
        val owner = context as? LifecycleOwner ?: return
        val names = chosen.joinToString(", ") { it.name }
        fun run(work: suspend () -> String) {
            owner.lifecycleScope.launch {
                val text = withContext(Dispatchers.IO) { work() }
                reload()
                KojikiDialog.show(
                    context, context.getString(R.string.kojiki_wgbatch_done),
                    listOf(KojikiDialog.Action(context.getString(R.string.lbl_dismiss), main = true))
                ) { box, _ -> box.addView(KojikiDialog.helper(context, text)) }
            }
        }
        when (which) {
            M_MOVE ->
                pickGroup(context, null) { target ->
                    com.celzero.bravedns.service.KojikiWgTree.moveProfiles(context, chosen.map { it.id }, target)
                    reload()
                }
            M_TURN_ON -> run { turn(context, chosen, true) }
            M_TURN_OFF -> run { turn(context, chosen, false) }
            M_PROXY_ON -> run { proxy(context, chosen, true) }
            M_PROXY_OFF -> run { proxy(context, chosen, false) }
            M_ALLOW ->
                KojikiWgAppRows.showPicker(
                    context, context.getString(R.string.kojiki_wgbatch_op_allow),
                    context.getString(R.string.kojiki_wgproxy_allow_help),
                    context.getString(R.string.kojiki_wgproxy_allow_listed), emptySet()
                ) { apps ->
                    run {
                        for (p in chosen) KojikiWgProxy.allow(context, p.id, apps)
                        trace("local proxy allowed for ${apps.sorted().joinToString()} on $names")
                        context.getString(R.string.kojiki_wgbatch_res_allowed, apps.size, chosen.size)
                    }
                }
            M_ADD ->
                KojikiWgAppRows.showPicker(
                    context, context.getString(R.string.kojiki_wgbatch_op_add),
                    context.getString(R.string.kojiki_wgapps_pick_help),
                    context.getString(R.string.kojiki_wgapps_pick_listed), emptySet()
                ) { apps ->
                    run {
                        for (p in chosen) {
                            val proxyId = ProxyManager.ID_WG_BASE + p.id
                            KojikiWgApps.add(context, proxyId, apps)
                            KojikiWgApps.setOpen(context, proxyId, true)
                        }
                        trace("added ${apps.sorted().joinToString()} to the lists of $names")
                        context.getString(R.string.kojiki_wgbatch_res_added, apps.size, chosen.size)
                    }
                }
            M_BIND ->
                KojikiWgAppRows.showPicker(
                    context, context.getString(R.string.kojiki_wgbatch_op_bind),
                    context.getString(R.string.kojiki_wgbatch_bind_help), "", emptySet(),
                    confirm = context.getString(R.string.kojiki_wgbatch_bind_confirm)
                ) { apps ->
                    fun bind(to: List<WgConfigFilesImmutable>, skipped: List<String>) = run {
                        var done = 0
                        val refused = LinkedHashSet<String>()
                        for (p in to) {
                            val proxyId = ProxyManager.ID_WG_BASE + p.id
                            for (pkg in apps) {
                                when (KojikiWgApps.setBound(context, proxyId, p.name, pkg, true, "batch")) {
                                    KojikiWgApps.Result.ON -> done++
                                    KojikiWgApps.Result.PROXY_EXCLUDED -> refused.add(pkg)
                                    else -> {}
                                }
                            }
                            KojikiWgApps.setOpen(context, proxyId, true)
                        }
                        trace("bound ${apps.sorted().joinToString()} to ${to.joinToString(", ") { it.name }}: $done bindings; left out (Lockdown and off): ${skipped.joinToString().ifEmpty { "none" }}; kept off every proxy: ${refused.joinToString().ifEmpty { "none" }}")
                        listOfNotNull(
                            context.getString(R.string.kojiki_wgbatch_res_bound, apps.size, to.size),
                            if (skipped.isNotEmpty()) context.getString(R.string.kojiki_wgbatch_res_bind_skipped, skipped.joinToString(", ")) else null,
                            if (refused.isNotEmpty()) context.getString(R.string.kojiki_wgbatch_res_bind_refused, refused.joinToString(", ")) else null
                        ).joinToString("\n")
                    }
                    // An app bound to a profile that has Lockdown and is off has no network at
                    // all — also when its other profiles are on. Among tens of profiles nothing
                    // would point to that one, so it is asked first (白い熊, 2026-12-07).
                    val fresh = chosen.mapNotNull { WireguardManager.getConfigFilesById(it.id) }
                    val traps = fresh.filter { it.isLockdown && !it.isActive }
                    if (traps.isEmpty()) {
                        bind(fresh, emptyList())
                    } else {
                        KojikiDialog.show(
                            context,
                            context.getString(R.string.kojiki_wgbatch_bind_trap_title),
                            listOf(
                                KojikiDialog.Action(context.getString(R.string.lbl_cancel), leading = true),
                                KojikiDialog.Action(context.getString(R.string.kojiki_wgapps_lockdown_anyway)) {
                                    bind(fresh, emptyList())
                                },
                                KojikiDialog.Action(context.getString(R.string.kojiki_wgbatch_bind_trap_skip), main = true) {
                                    val rest = fresh - traps.toSet()
                                    if (rest.isNotEmpty()) bind(rest, traps.map { it.name })
                                }),
                            maxContentFraction = 0.6f
                        ) { box, _ ->
                            box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgbatch_bind_trap_text)))
                            box.addView(KojikiDialog.helper(context, traps.joinToString("\n") { it.name }))
                        }
                    }
                }
            M_UNBIND ->
                owner.lifecycleScope.launch {
                    val bound =
                        withContext(Dispatchers.IO) {
                            val ids = chosen.map { ProxyManager.ID_WG_BASE + it.id }.toSet()
                            ProxyManager.getAllSelectedApps().filter { ids.contains(it.proxyId) }.map { it.packageName }.toSet()
                        }
                    if (bound.isEmpty()) {
                        KojikiDialog.show(
                            context, context.getString(R.string.kojiki_wgbatch_op_unbind),
                            listOf(KojikiDialog.Action(context.getString(R.string.lbl_dismiss), main = true))
                        ) { box, _ ->
                            box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgbatch_unbind_none)))
                        }
                        return@launch
                    }
                    KojikiWgAppRows.showPicker(
                        context, context.getString(R.string.kojiki_wgbatch_op_unbind),
                        context.getString(R.string.kojiki_wgbatch_unbind_help), "", emptySet(),
                        only = bound, confirm = context.getString(R.string.kojiki_wgbatch_unbind_confirm)
                    ) { apps ->
                        run {
                            var done = 0
                            for (p in chosen) {
                                val proxyId = ProxyManager.ID_WG_BASE + p.id
                                for (pkg in apps) {
                                    if (!KojikiWgApps.isBound(proxyId, pkg)) continue
                                    KojikiWgApps.setBound(context, proxyId, p.name, pkg, false, "batch")
                                    done++
                                }
                            }
                            trace("unbound ${apps.sorted().joinToString()} from $names: $done bindings")
                            context.getString(R.string.kojiki_wgbatch_res_unbound, done)
                        }
                    }
                }
            M_REMOVE ->
                owner.lifecycleScope.launch {
                    // only what stands on one of the chosen lists can be taken off them
                    val listed =
                        withContext(Dispatchers.IO) {
                            val ids = chosen.map { ProxyManager.ID_WG_BASE + it.id }.toSet()
                            val set = HashSet<String>()
                            for (id in ids) set.addAll(KojikiWgApps.roster(context, id))
                            set.addAll(ProxyManager.getAllSelectedApps().filter { ids.contains(it.proxyId) }.map { it.packageName })
                            set
                        }
                    if (listed.isEmpty()) {
                        KojikiDialog.show(
                            context, context.getString(R.string.kojiki_wgbatch_op_remove),
                            listOf(KojikiDialog.Action(context.getString(R.string.lbl_dismiss), main = true))
                        ) { box, _ ->
                            box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgbatch_remove_none)))
                        }
                        return@launch
                    }
                    KojikiWgAppRows.showPicker(
                        context, context.getString(R.string.kojiki_wgbatch_op_remove),
                        context.getString(R.string.kojiki_wgbatch_remove_help), "", emptySet(),
                        only = listed, confirm = context.getString(R.string.kojiki_wgbatch_remove_confirm)
                    ) { apps ->
                        run {
                            for (p in chosen) {
                                val proxyId = ProxyManager.ID_WG_BASE + p.id
                                for (pkg in apps) KojikiWgApps.drop(context, proxyId, p.name, pkg, "batch")
                            }
                            trace("removed ${apps.sorted().joinToString()} from the lists of $names")
                            context.getString(R.string.kojiki_wgbatch_res_removed, apps.size, chosen.size)
                        }
                    }
                }
            M_DELETE ->
                KojikiDialog.show(
                    context,
                    context.getString(R.string.kojiki_wgbatch_delete_title, chosen.size),
                    listOf(
                        KojikiDialog.Action(context.getString(R.string.lbl_cancel), leading = true, main = true),
                        KojikiDialog.Action(context.getString(R.string.kojiki_wgbatch_delete_confirm)) {
                            run {
                                var n = 0
                                for (p in chosen) {
                                    try { WireguardManager.deleteConfig(p.id); n++ } catch (e: Exception) {
                                        trace("delete ${p.name}: ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
                                    }
                                }
                                picked.clear()
                                trace("deleted $n of ${chosen.size}: $names")
                                context.getString(R.string.kojiki_wgbatch_res_deleted, n)
                            }
                        }),
                    maxContentFraction = 0.6f
                ) { box, _ ->
                    box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgbatch_delete_text)))
                    box.addView(KojikiDialog.helper(context, chosen.joinToString("\n") { it.name }))
                }
        }
    }

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.VPN, "wireguard batch: $line")

    /** Turn the profiles on or off, with the checks the card's own switch makes; what was left out is named. */
    suspend fun turn(context: Context, chosen: List<WgConfigFilesImmutable>, on: Boolean): String {
        if (!VpnController.hasTunnel()) return context.getString(R.string.settings_socks5_vpn_disabled_error)
        if (on && !WireguardManager.canEnableProxy()) return context.getString(R.string.wireguard_dns_mode_conflict)
        if (on && WireguardManager.oneWireGuardEnabled()) {
            return context.getString(R.string.wireguard_one_wg_active_conflict)
        }
        var done = 0
        var already = 0
        val skipped = ArrayList<String>()
        for (c in chosen) {
            // read again: turning one on changes what the next one may do (same key)
            val p = WireguardManager.getConfigFilesById(c.id) ?: continue
            when {
                p.isActive == on -> already++
                on && !WireguardManager.isValidConfig(p.id) ->
                    skipped.add(context.getString(R.string.kojiki_wgbatch_skip_invalid, p.name))
                on && !WireguardManager.canEnableProxy(p.id) ->
                    skipped.add(context.getString(R.string.kojiki_wgbatch_skip_key, p.name))
                on -> { WireguardManager.enableConfig(p); done++ }
                !WireguardManager.canDisableConfig(p) ->
                    skipped.add(context.getString(R.string.kojiki_wgbatch_skip_off, p.name))
                else -> { WireguardManager.disableConfig(p); done++ }
            }
        }
        trace("turned ${if (on) "on" else "off"} $done of ${chosen.size}; already so $already; left out: ${skipped.joinToString("; ").ifEmpty { "none" }}")
        return listOfNotNull(
            context.getString(if (on) R.string.kojiki_wgbatch_res_on else R.string.kojiki_wgbatch_res_off, done),
            if (already > 0) context.getString(R.string.kojiki_wgbatch_res_already, already) else null,
            if (skipped.isNotEmpty()) context.getString(R.string.kojiki_wgbatch_res_skipped) + "\n" + skipped.joinToString("\n") else null
        ).joinToString("\n")
    }

    private suspend fun proxy(context: Context, chosen: List<WgConfigFilesImmutable>, on: Boolean): String {
        var done = 0
        for (p in chosen) {
            if (KojikiWgProxy.isOn(p.id) == on) continue
            KojikiWgProxy.setOn(context, p.id, on)
            KojikiWgProxy.apply(context, p.id, "batch")
            done++
        }
        trace("local proxy ${if (on) "on" else "off"} for $done of ${chosen.size}")
        return context.getString(
            if (on) R.string.kojiki_wgbatch_res_proxy_on else R.string.kojiki_wgbatch_res_proxy_off, done)
    }
}
