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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.database.WgConfigFiles
import com.celzero.bravedns.service.KojikiWgApps
import com.celzero.bravedns.service.KojikiWgDestinations
import com.celzero.bravedns.service.KojikiWgProxy
import com.celzero.bravedns.service.ProxyManager
import com.celzero.bravedns.service.WireguardManager
import com.celzero.bravedns.ui.activity.AppInfoActivity
import com.celzero.bravedns.ui.activity.WgIncludeAppsActivity
import com.celzero.bravedns.util.UIUtils
import com.celzero.bravedns.util.Utilities
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fork (白い熊 考直): the apps of a WireGuard profile, inside the profile's card on the WireGuard
 * page (Advanced) — one row per app with a switch that binds or unbinds it in one tap, a line
 * under the name that says what really happens to the app's traffic, and at the end the row of
 * the profile's local proxy. Data and rules: [KojikiWgApps], [KojikiWgProxy].
 *
 * Built in code and hung into the card at run time ([attach]), so upstream's
 * `list_item_wg_general_interface.xml` is not edited.
 */
object KojikiWgAppRows {
    private const val MAX_ROWS = 8
    private const val PICK_ROWS = 40
    private const val MENU_DESTINATIONS = 1
    private const val MENU_RULES = 2
    private const val MENU_REMOVE = 3
    private const val MENU_TEST = 4
    private const val MENU_COPY = 5
    private const val MENU_PASSWORD = 6
    private const val MENU_ALLOW = 7
    private const val MENU_ORDER = 8
    private const val MENU_DISALLOW_BASE = 100 // + the index in the sorted list of allowed apps

    private fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    private fun textColor(context: Context) = UIUtils.fetchColor(context, R.attr.primaryTextColor)

    private fun dimColor(context: Context) =
        if (CustomUi.customThemeActive) CustomUiConfig(context).noteColor
        else UIUtils.fetchColor(context, R.attr.primaryLightColorText)

    private fun warnColor(context: Context) = UIUtils.fetchColor(context, R.attr.accentBad)

    /**
     * Put the list under the card's own content: the card's one child ([title]) moves into a
     * vertical column, the list follows it. Once per row view; returns the list.
     */
    fun attach(card: MaterialCardView, title: View): LinearLayout {
        val context = card.context
        // The card's own lines each carry 5 dp above and below and its switch 15 dp: with tens of
        // profiles the page was mostly air (白い熊, 2026-12-07). Tightened here, at run time —
        // upstream's layout stays as it is.
        if (!CustomUi.customThemeActive) title.setPaddingRelative(title.paddingStart, dp(context, 6f), title.paddingEnd, dp(context, 2f))
        if (!CustomUi.customThemeActive) for (id in intArrayOf(
            R.id.interface_status, R.id.interface_apps_count, R.id.interface_active_uptime,
            R.id.interface_active_rx_tx, R.id.interface_name_text, R.id.interface_id_text)) {
            card.findViewById<View>(id)?.let { it.setPaddingRelative(it.paddingStart, dp(context, 1f), it.paddingEnd, dp(context, 1f)) }
        }
        if (!CustomUi.customThemeActive) card.findViewById<View>(R.id.interface_switch)?.let {
            it.setPaddingRelative(it.paddingStart, dp(context, 2f), it.paddingEnd, dp(context, 2f))
        }
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val at = card.indexOfChild(title)
        card.removeView(title)
        column.addView(
            title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val list =
            LinearLayout(context).apply {
                id = R.id.kojiki_wg_apps
                orientation = LinearLayout.VERTICAL
                // taps between the rows must not open the profile's detail screen
                isClickable = true
                setPaddingRelative(dp(context, 13f), 0, dp(context, 13f), dp(context, 6f))
                visibility = View.GONE
            }
        column.addView(
            list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(
            column, if (at < 0) 0 else at,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return list
    }

    /** [allowed]: the apps that may use the profile's local proxy, package name → label, by label. */
    private class Loaded(
        val rows: List<KojikiWgApps.Row>, val icons: Map<String, Drawable?>, val allowed: List<Pair<String, String>>)

    /**
     * Fill [list] for [config]. [onChanged] runs after a switch changed a binding; [enableProfile]
     * turns the profile on the way the card's own switch does.
     */
    fun bind(list: LinearLayout, config: WgConfigFiles, enableProfile: () -> Unit, onChanged: () -> Unit) {
        // A binding or an order changed under one card says something on the others too (“fallback
        // after …”, the order menu): every other card on screen is read again. On 0.5.8+066 the
        // card of the first profile kept its old line and offered no “Order of profiles”.
        lists.add(list)
        list.setTag(R.id.kojiki_wg_apps_refresh, onChanged)
        bindOne(list, config, enableProfile) {
            onChanged()
            for (other in lists.toList()) {
                if (other === list || !other.isAttachedToWindow) continue
                @Suppress("UNCHECKED_CAST")
                (other.getTag(R.id.kojiki_wg_apps_refresh) as? (() -> Unit))?.invoke()
            }
        }
    }

    // weak: a list view must not be kept alive by standing here
    private val lists: MutableSet<LinearLayout> =
        java.util.Collections.newSetFromMap(java.util.WeakHashMap<LinearLayout, Boolean>())

    private val cache = HashMap<String, Loaded>() // main thread only

    private fun bindOne(list: LinearLayout, config: WgConfigFiles, enableProfile: () -> Unit, onChanged: () -> Unit) {
        val context = list.context
        // how the card turns its profile on (with upstream's checks); read by the Lockdown question
        list.setTag(R.id.kojiki_wg_apps, enableProfile)
        // every app goes through a catch-all profile, and through the one profile of Simple mode
        if (config.isCatchAll || config.oneWireGuard || WireguardManager.oneWireGuardEnabled()) {
            list.tag = null
            list.removeAllViews()
            list.visibility = View.GONE
            return
        }
        val owner = context as? LifecycleOwner ?: return
        val proxyId = ProxyManager.ID_WG_BASE + config.id
        list.tag = proxyId
        // What was read last for this profile is shown at once, so that the card has its height
        // from the first frame; a row view that comes from another profile must not show that
        // profile's apps meanwhile. Filling only after the read made the page jump while
        // scrolling and at every refresh (0.5.8+060…+074).
        val known = cache[proxyId]
        if (known != null) {
            fill(list, config, proxyId, known, onChanged)
        } else {
            list.removeAllViews()
            list.visibility = View.GONE
        }
        owner.lifecycleScope.launch {
            val loaded =
                withContext(Dispatchers.IO) {
                    KojikiWgProxy.migrateAllowedOnce(context)
                    val rows = KojikiWgApps.rows(context, proxyId)
                    val icons = HashMap<String, Drawable?>()
                    for (r in rows.take(MAX_ROWS)) {
                        icons[r.packageName] =
                            if (r.installed) Utilities.getIcon(context, r.packageName, r.label) else null
                    }
                    val allowed =
                        KojikiWgProxy.allowed(context, config.id)
                            .map { pkg ->
                                pkg to (com.celzero.bravedns.service.FirewallManager.getAppInfoByPackage(pkg)
                                    ?.appName?.ifBlank { pkg } ?: pkg)
                            }
                            .sortedBy { it.second.lowercase() }
                    Loaded(rows, icons, allowed)
                }
            cache[proxyId] = loaded
            if (list.tag != proxyId) return@launch // the row view shows another profile by now
            fill(list, config, proxyId, loaded, onChanged)
        }
    }

    private fun fill(
        list: LinearLayout, config: WgConfigFiles, proxyId: String, loaded: Loaded, onChanged: () -> Unit
    ) {
        val context = list.context
        val rows = loaded.rows
        list.removeAllViews()
        list.visibility = View.VISIBLE
        val open = KojikiWgApps.isOpen(context, proxyId)

        // ---- header: "Apps · 1 of 3 on  ⌄" ............ [Add ›]
        val header =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(0, dp(context, 1f), 0, dp(context, 1f))
            }
        val on = rows.count { it.bound }
        val title =
            TextView(context).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                text =
                    (if (rows.isEmpty()) context.getString(R.string.kojiki_wgapps_header_none)
                    else context.getString(R.string.kojiki_wgapps_header, on, rows.size)) +
                        (if (open) "  ⌄" else "  ›")
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(textColor(context))
                setPaddingRelative(0, dp(context, 4f), dp(context, 8f), dp(context, 4f))
                setOnClickListener {
                    KojikiWgApps.setOpen(context, proxyId, !open)
                    fill(list, config, proxyId, loaded, onChanged)
                }
            }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(
            pill(context, context.getString(R.string.kojiki_wgapps_add) + "  ›") {
                showPicker(
                    context, context.getString(R.string.kojiki_wgapps_pick_title, config.name),
                    context.getString(R.string.kojiki_wgapps_pick_help),
                    context.getString(R.string.kojiki_wgapps_pick_listed),
                    loaded.rows.map { it.packageName }.toSet()
                ) { picked ->
                    KojikiWgApps.add(context, proxyId, picked)
                    KojikiWgApps.setOpen(context, proxyId, true)
                    onChanged()
                }
            })
        list.addView(header)
        if (!open) return

        for (r in rows.take(MAX_ROWS)) {
            list.addView(appRow(list, config, proxyId, r, loaded.icons[r.packageName], onChanged))
        }
        if (rows.size > MAX_ROWS) {
            list.addView(
                TextView(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    text = context.getString(R.string.kojiki_wgapps_more, rows.size - MAX_ROWS) + "  ›"
                    textSize = 13f
                    setTextColor(dimColor(context))
                    setPaddingRelative(dp(context, 40f), dp(context, 8f), 0, dp(context, 8f))
                    setOnClickListener {
                        context.startActivity(WgIncludeAppsActivity.newIntent(context, proxyId, config.name))
                    }
                })
        }
        list.addView(proxyRow(list, config, loaded.allowed, onChanged))
    }

    /** An outlined pill, thin frame: background first, then the padding (Feature 32). */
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

    private fun note(context: Context, text: String, warn: Boolean): TextView =
        TextView(context).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            this.text = text
            textSize = 12f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (warn) warnColor(context) else dimColor(context))
        }

    private fun switch(context: Context, checked: Boolean, enabled: Boolean): MaterialSwitch =
        MaterialSwitch(context).apply {
            isChecked = checked
            isEnabled = enabled
            if (CustomUi.customThemeActive) KojikiPills.switch(this)
            if (!enabled) alpha = 0.38f
        }

    private fun rowBox(context: Context): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(0, dp(context, 3f), 0, dp(context, 3f))
        }

    private fun appRow(
        list: LinearLayout, config: WgConfigFiles, proxyId: String, r: KojikiWgApps.Row,
        icon: Drawable?, onChanged: () -> Unit
    ): View {
        val context = list.context
        val row = rowBox(context)
        row.addView(
            ImageView(context).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                setImageDrawable(icon ?: Utilities.getDefaultIcon(context))
                if (!r.installed) alpha = 0.4f
            },
            LinearLayout.LayoutParams(dp(context, 28f), dp(context, 28f)).apply { marginEnd = dp(context, 12f) })

        // what really happens to the app's traffic
        var warn = false
        val line: String =
            when {
                !r.installed -> context.getString(R.string.kojiki_wgapps_not_installed)
                r.excluded -> { warn = r.bound; context.getString(R.string.kojiki_wgapps_excluded) }
                r.proxyExcluded -> { warn = r.bound; context.getString(R.string.kojiki_wgapps_proxy_excluded) }
                !r.bound -> context.getString(R.string.kojiki_wgapps_off)
                !config.isActive -> {
                    warn = true
                    context.getString(
                        if (config.isLockdown) R.string.kojiki_wgapps_profile_off_blocked
                        // under global WireGuard nothing goes out directly (KojikiWgGlobal)
                        else if (com.celzero.bravedns.service.KojikiWgGlobal.on()) R.string.kojiki_wgapps_profile_off_global
                        else R.string.kojiki_wgapps_profile_off_direct)
                }
                else -> {
                    val parts = ArrayList<String>()
                    parts.add(
                        if (r.destinations.isNotEmpty()) context.getString(R.string.kojiki_wgdest_only, r.destinations)
                        else context.getString(R.string.kojiki_wgapps_via))
                    if (r.order.size > 1) {
                        // bound to several: which one it uses first (KojikiWgOrder)
                        parts.add(
                            if (r.order.first().first == proxyId) {
                                context.getString(
                                    R.string.kojiki_wgorder_first, r.order.drop(1).joinToString(", ") { it.second })
                            } else context.getString(R.string.kojiki_wgorder_fallback, r.order.first().second))
                    } else if (r.others.isNotEmpty()) {
                        warn = true
                        parts.add(context.getString(R.string.kojiki_wgapps_also_on, r.others.joinToString(", ")))
                    }
                    parts.joinToString(" · ")
                }
            }
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            TextView(context).apply {
                text = r.label
                textSize = 15f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textColor(context))
                if (!r.installed) alpha = 0.5f
            })
        texts.addView(note(context, line, warn))
        // bound to several profiles: the order and the comparison are one visible tap away
        if (r.installed && r.bound && r.order.size > 1) {
            texts.addView(
                LinearLayout(context).apply {
                    setPaddingRelative(0, dp(context, 5f), 0, dp(context, 2f))
                    addView(
                        pill(context, context.getString(R.string.kojiki_wgorder_pill) + "  ›") {
                            showOrderDialog(context, r, onChanged)
                        })
                })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val usable = r.installed && !r.excluded && !(r.proxyExcluded && !r.bound)
        val sw = switch(context, r.bound, usable)
        if (usable) {
            sw.setOnClickListener {
                val want = sw.isChecked
                sw.isEnabled = false
                val owner = context as? LifecycleOwner ?: return@setOnClickListener
                fun apply(thenEnableProfile: Boolean) {
                    owner.lifecycleScope.launch {
                        val result =
                            withContext(Dispatchers.IO) {
                                KojikiWgApps.setBound(
                                    context, proxyId, config.name, r.packageName, want, "the profile's list")
                            }
                        if (result == KojikiWgApps.Result.PROXY_EXCLUDED) {
                            Utilities.showToastUiCentered(
                                context, context.getString(R.string.exclude_apps_from_proxy_failure_toast),
                                Toast.LENGTH_LONG)
                        }
                        if (thenEnableProfile && result == KojikiWgApps.Result.ON) {
                            @Suppress("UNCHECKED_CAST")
                            (list.getTag(R.id.kojiki_wg_apps) as? (() -> Unit))?.invoke()
                        }
                        onChanged()
                    }
                }
                // On a profile that is off and has Lockdown, "on" means "blocked until the
                // profile is on" — on 2026-12-06 an app added to such a profile lost all its
                // traffic with nothing said. So that is asked first.
                if (want && !config.isActive && config.isLockdown) {
                    var decided = false
                    val dialog =
                        KojikiDialog.show(
                            context,
                            context.getString(R.string.kojiki_wgapps_lockdown_title, r.label),
                            listOf(
                                KojikiDialog.Action(context.getString(R.string.lbl_cancel), leading = true),
                                KojikiDialog.Action(context.getString(R.string.kojiki_wgapps_lockdown_anyway)) {
                                    decided = true
                                    apply(false)
                                },
                                KojikiDialog.Action(
                                    context.getString(R.string.kojiki_wgapps_lockdown_enable), main = true) {
                                    decided = true
                                    apply(true)
                                })
                        ) { box, _ ->
                            box.addView(
                                KojikiDialog.helper(
                                    context, context.getString(R.string.kojiki_wgapps_lockdown_text, config.name)))
                        }
                    dialog.setOnDismissListener {
                        if (!decided) {
                            sw.isChecked = false
                            sw.isEnabled = true
                        }
                    }
                } else {
                    apply(false)
                }
            }
        }
        row.addView(sw)

        val menu = View.OnClickListener { appMenu(row, list, config, proxyId, r, onChanged) }
        row.setOnClickListener(
            if (usable || !r.installed) menu
            else View.OnClickListener {
                // a switch that cannot work says why, and still offers the menu
                Utilities.showToastUiCentered(context, line, Toast.LENGTH_LONG)
                appMenu(row, list, config, proxyId, r, onChanged)
            })
        row.setOnLongClickListener { appMenu(row, list, config, proxyId, r, onChanged); true }
        return row
    }

    private fun appMenu(
        anchor: View, list: LinearLayout, config: WgConfigFiles, proxyId: String, r: KojikiWgApps.Row,
        onChanged: () -> Unit
    ) {
        val context = anchor.context
        val items = ArrayList<CustomUi.MenuItem>()
        if (r.installed && r.bound) {
            items.add(
                CustomUi.MenuItem(
                    MENU_DESTINATIONS, context.getString(R.string.kojiki_wgapps_menu_destinations),
                    icon = R.drawable.ic_filter, opens = true))
        }
        if (r.installed && r.bound && r.order.size > 1) {
            items.add(
                CustomUi.MenuItem(
                    MENU_ORDER, context.getString(R.string.kojiki_wgorder_menu),
                    icon = R.drawable.ic_kojiki_sort, opens = true))
        }
        if (r.installed) {
            items.add(
                CustomUi.MenuItem(
                    MENU_RULES, context.getString(R.string.kojiki_wgapps_menu_rules),
                    icon = R.drawable.ic_firewall_shield, opens = true))
        }
        items.add(
            CustomUi.MenuItem(
                MENU_REMOVE, context.getString(R.string.kojiki_wgapps_menu_remove),
                icon = R.drawable.ic_delete, danger = true, dividerBefore = items.isNotEmpty()))
        CustomUi.showMenu(anchor, items) { id ->
            when (id) {
                MENU_DESTINATIONS ->
                    showDestinationsDialog(context, proxyId, config.name, r.packageName, r.label, null, onChanged)
                MENU_ORDER -> showOrderDialog(context, r, onChanged)
                MENU_RULES ->
                    context.startActivity(
                        Intent(context, AppInfoActivity::class.java).putExtra(AppInfoActivity.INTENT_UID, r.uid))
                MENU_REMOVE -> {
                    val owner = context as? LifecycleOwner ?: return@showMenu
                    owner.lifecycleScope.launch {
                        withContext(Dispatchers.IO) {
                            KojikiWgApps.drop(context, proxyId, config.name, r.packageName, "the profile's list")
                        }
                        onChanged()
                    }
                }
            }
        }
    }

    /**
     * The order in which an app bound to several profiles uses them: a tap on a profile makes it
     * the first choice; "Compare" measures each once (time to connect, download rate) and shows
     * the numbers — it changes nothing by itself.
     */
    private fun showOrderDialog(context: Context, r: KojikiWgApps.Row, onChanged: () -> Unit) {
        val owner = context as? LifecycleOwner ?: return
        val order = ArrayList(r.order)
        // the comparison belongs to the process, not to this dialog: it goes on when the dialog
        // or the app is left, and what it measured is here again when the dialog is opened
        val run = KojikiWgCompare.of(r.packageName)
        val results = run.results
        val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val stamp = note(context, "", false)
        // which ones "Compare" measures: with tens of profiles nobody wants them all. Up to
        // three start ticked; more start unticked and are picked by hand.
        val picked = HashSet<String>()
        if (results.isNotEmpty()) picked.addAll(results.keys.filter { id -> order.any { it.first == id } })
        else if (order.size <= 3) picked.addAll(order.map { it.first })
        // which of "All / None / The ones that are on" set the ticks as they stand: its frame is
        // thick. A tick changed by hand afterwards ends that.
        val tickPills = ArrayList<TextView>()
        var tickMode = -1
        fun paintTicks() {
            val accent = KojikiDialog.accentOf(context)
            tickPills.forEachIndexed { i, v ->
                val on = i == tickMode
                v.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                v.background =
                    GradientDrawable().apply {
                        cornerRadius = dp(context, 100f).toFloat()
                        setStroke(dp(context, if (on) 3f else 1.25f).coerceAtLeast(1), accent)
                    }
                v.setPaddingRelative(dp(context, 14f), dp(context, 5f), dp(context, 14f), dp(context, 5f))
            }
        }
        var compare: TextView? = null
        var stop: TextView? = null
        var nearLineRef: View? = null
        fun paintCompare() {
            // while a comparison runs there is one button, "Stop comparing"; the two that start
            // one are back when it has ended
            compare?.text = context.getString(R.string.kojiki_wgorder_compare_n, picked.size)
            compare?.alpha = if (picked.isEmpty()) 0.38f else 1f
            compare?.visibility = if (run.running) View.GONE else View.VISIBLE
            nearLineRef?.visibility = if (run.running) View.GONE else View.VISIBLE
            stop?.text = context.getString(R.string.kojiki_wgorder_stop, run.done, run.total)
            stop?.visibility = if (run.running) View.VISIBLE else View.GONE
        }

        var paintButtons: () -> Unit = {}

        fun paint() {
            paintButtons()
            rows.removeAllViews()
            stamp.visibility = if (run.at > 0L) View.VISIBLE else View.GONE
            if (run.at > 0L) {
                stamp.text =
                    context.getString(
                        R.string.kojiki_wgorder_measured,
                        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(run.at)))
            }
            // after "Nearest first" the list is shown by what was measured: the fastest on top,
            // then the ones still to come, the nearest first. The number stays the place in the order.
            val shown =
                if (!run.nearest && run.mbit.isEmpty()) order.toList()
                else order.sortedWith(
                    compareBy<Pair<String, String>> { if (run.mbit.containsKey(it.first)) 0 else 1 }
                        .thenByDescending { run.mbit[it.first] ?: 0.0 }
                        .thenBy { run.km[it.first] ?: Double.MAX_VALUE })
            shown.forEach { p ->
                val i = order.indexOf(p)
                val box =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPaddingRelative(0, dp(context, 8f), 0, dp(context, 8f))
                    }
                box.addView(
                    TextView(context).apply {
                        tag = CustomUi.NO_RESTYLE_TAG
                        text = "${i + 1}. ${p.second}"
                        textSize = 15f
                        typeface = if (i == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        setTextColor(if (i == 0) KojikiDialog.accentOf(context) else KojikiDialog.textOf(context))
                    })
                box.addView(
                    note(
                        context,
                        (if (i == 0) context.getString(R.string.kojiki_wgorder_row_first)
                        else context.getString(R.string.kojiki_wgorder_row_fallback)) +
                            (run.km[p.first]?.let { " · " + context.getString(R.string.kojiki_wgorder_km, it.toInt()) } ?: "") +
                            (results[p.first]?.let { " · $it" } ?: ""),
                        false))
                if (i > 0) {
                    box.setOnClickListener {
                        order.remove(p)
                        order.add(0, p)
                        paint()
                    }
                }
                val line =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                line.addView(box, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                // the profile's own switch: after a comparison the winner is turned on here, by hand
                val pid = p.first.removePrefix(ProxyManager.ID_WG_BASE).toIntOrNull()
                val isOn = pid?.let { WireguardManager.getConfigFilesById(it)?.isActive } == true
                val measuringNow = run.running && results[p.first] == context.getString(R.string.kojiki_wgorder_measuring)
                line.addView(
                    KojikiWgTreeAdapter.TriSwitch(context).apply {
                        tag = CustomUi.NO_RESTYLE_TAG
                        state = if (isOn) KojikiWgTreeAdapter.TriSwitch.ON else KojikiWgTreeAdapter.TriSwitch.OFF
                        alpha = if (measuringNow) 0.38f else 1f
                        setOnClickListener {
                            // not while it is being measured: the comparison holds it for its test
                            if (measuringNow || pid == null) return@setOnClickListener
                            owner.lifecycleScope.launch {
                                withContext(Dispatchers.IO) {
                                    val cfg = WireguardManager.getConfigFilesById(pid) ?: return@withContext
                                    val can =
                                        com.celzero.bravedns.service.VpnController.hasTunnel() &&
                                            !WireguardManager.oneWireGuardEnabled() && WireguardManager.canEnableProxy() &&
                                            WireguardManager.isValidConfig(pid) && WireguardManager.canEnableProxy(pid)
                                    if (!cfg.isActive && can) WireguardManager.enableConfig(cfg)
                                    else if (cfg.isActive && WireguardManager.canDisableConfig(cfg)) WireguardManager.disableConfig(cfg)
                                }
                                paint()
                                onChanged()
                            }
                        }
                    },
                    LinearLayout.LayoutParams(dp(context, 50f), dp(context, 28f)).apply { marginEnd = dp(context, 10f) })
                // the tick: measured by "Compare" or not; thick frame and a mark when ticked
                val on = picked.contains(p.first)
                line.addView(
                    pill(context, (if (on) "✓ " else "") + context.getString(R.string.kojiki_wgorder_tick)) {
                        if (run.running) return@pill
                        if (!picked.add(p.first)) picked.remove(p.first)
                        tickMode = -1
                        paintTicks()
                        paint()
                        paintCompare()
                    }.apply {
                        val accent = KojikiDialog.accentOf(context)
                        if (on) typeface = Typeface.DEFAULT_BOLD else setTextColor(dimColor(context))
                        background =
                            GradientDrawable().apply {
                                cornerRadius = dp(context, 100f).toFloat()
                                setStroke(dp(context, if (on) 3f else 1.25f), if (on) accent else dimColor(context))
                            }
                        setPaddingRelative(dp(context, 12f), dp(context, 5f), dp(context, 12f), dp(context, 5f))
                    })
                rows.addView(line)
            }
        }

        // The buttons say what there is to do (白い熊, 2026-12-08: "what's there to save when I made
        // no changes?"): "Close" while the order is as it was — a comparison that runs goes on,
        // "Stop comparing" is its own button — and "Cancel" / "Save" once a tap changed the order.
        val shownDialog = KojikiDialog.show(
            context,
            context.getString(R.string.kojiki_wgorder_title, r.label),
            listOf(
                KojikiDialog.Action(context.getString(R.string.lbl_cancel), leading = true),
                KojikiDialog.Action(context.getString(R.string.kojiki_wgorder_close)),
                KojikiDialog.Action(context.getString(R.string.lbl_save), main = true) {
                    // Save keeps the order and nothing else: which profile is on is decided with
                    // the switches of the rows, by hand (白い熊, 2026-12-08)
                    if (order.map { it.first } != r.order.map { it.first }) {
                        owner.lifecycleScope.launch {
                            withContext(Dispatchers.IO) {
                                KojikiWgApps.setOrder(
                                    context, r.packageName, order.map { it.first },
                                    order.joinToString(" > ") { it.second })
                            }
                            onChanged()
                        }
                    }
                }),
            maxContentFraction = 0.7f
        ) { box, dialog ->
            box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgorder_help)))
            // With tens of profiles the ticks are set in one go (白い熊, 2026-12-08): all, none,
            // only the profiles that are on. They and "Compare" stand above the list, where they
            // are in reach without scrolling to its end.
            fun tickAll(mode: Int, which: (Pair<String, String>) -> Boolean) {
                if (run.running) return
                tickMode = mode
                paintTicks()
                picked.clear()
                picked.addAll(order.filter(which).map { it.first })
                paint()
                paintCompare()
            }
            val ticks =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPaddingRelative(0, dp(context, 8f), 0, 0)
                }
            fun tickPill(label: Int, which: (Pair<String, String>) -> Boolean) {
                val mode = tickPills.size
                val v = pill(context, context.getString(label)) { tickAll(mode, which) }
                tickPills.add(v)
                ticks.addView(
                    v,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { marginEnd = dp(context, 8f) })
            }
            tickPill(R.string.kojiki_wgbatch_all) { true }
            tickPill(R.string.kojiki_wgbatch_none) { false }
            tickPill(R.string.kojiki_wgbatch_on_only) { p ->
                p.first.removePrefix(ProxyManager.ID_WG_BASE).toIntOrNull()
                    ?.let { WireguardManager.getConfigFilesById(it)?.isActive } == true
            }
            box.addView(ticks)
            val compareLine = LinearLayout(context).apply { setPaddingRelative(0, dp(context, 8f), 0, dp(context, 4f)) }
            box.addView(compareLine)
            box.addView(stamp)
            box.addView(rows)
            KojikiWgCompare.listener = {
                if (!dialog.isShowing) KojikiWgCompare.listener = null
                else {
                    paint()
                    paintCompare()
                }
            }
            val button =
                pill(context, "") {
                    if (run.running) KojikiWgCompare.stop(r.packageName)
                    else KojikiWgCompare.start(
                        context, r.packageName, order.map { it.first }.filter { picked.contains(it) })
                }
            compare = button
            compareLine.addView(button)
            // the stop button: thick frame, bold — it leaves the dialog open with what was measured
            stop =
                pill(context, "") { KojikiWgCompare.stop(r.packageName) }.apply {
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = 15f
                    background =
                        GradientDrawable().apply {
                            cornerRadius = dp(context, 100f).toFloat()
                            setStroke(dp(context, 3f), KojikiDialog.accentOf(context))
                        }
                    setPaddingRelative(dp(context, 18f), dp(context, 8f), dp(context, 18f), dp(context, 8f))
                }
            compareLine.addView(stop)
            // "Nearest first": the ticked ones by their distance from here, each one that is off
            // turned on for its test only; the list then sorts itself by rate
            val geo = com.celzero.bravedns.service.KojikiWgGeo
            val nearLine =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPaddingRelative(0, dp(context, 4f), 0, dp(context, 4f))
                }
            var from: TextView? = null
            fun paintFrom() {
                from?.text =
                    context.getString(
                        R.string.kojiki_wgorder_from,
                        geo.origin(context)?.label ?: context.getString(R.string.kojiki_wgorder_from_unknown))
            }
            fun pickFrom(then: (() -> Unit)? = null) {
                KojikiDialog.show(
                    context, context.getString(R.string.kojiki_wgorder_from_title),
                    listOf(KojikiDialog.Action(context.getString(R.string.lbl_cancel), main = true)),
                    maxContentFraction = 0.7f
                ) { list, picker ->
                    list.addView(KojikiDialog.row(context, context.getString(R.string.kojiki_wgorder_from_auto)) {
                        geo.choose(context, null)
                        picker.dismiss()
                        paintFrom()
                        then?.invoke()
                    })
                    for ((code, label) in geo.choices()) {
                        list.addView(KojikiDialog.row(context, label) {
                            geo.choose(context, code)
                            picker.dismiss()
                            paintFrom()
                            then?.invoke()
                        })
                    }
                }
            }
            fun startNearest() {
                val here = geo.origin(context)
                if (here == null) {
                    pickFrom { if (geo.origin(context) != null) startNearest() }
                    return
                }
                val km = HashMap<String, Double>()
                for (p in order) geo.km(here, p.second)?.let { km[p.first] = it }
                KojikiWgCompare.start(
                    context, r.packageName,
                    order.map { it.first }.filter { picked.contains(it) }.sortedBy { km[it] ?: Double.MAX_VALUE },
                    nearest = true, km = km)
            }
            nearLine.addView(
                pill(context, context.getString(R.string.kojiki_wgorder_nearest)) {
                    if (!run.running && picked.isNotEmpty()) startNearest()
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = dp(context, 8f) })
            from = pill(context, "") { if (!run.running) pickFrom() }
            paintFrom()
            nearLine.addView(from)
            box.addView(nearLine, box.indexOfChild(stamp))
            nearLineRef = nearLine
            paintCompare()
            box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgorder_nearest_help)))
            box.addView(
                KojikiDialog.helper(
                    context, context.getString(R.string.kojiki_wgorder_compare_help, KojikiWgProxy.SPEED_HOST)))
        }
        val buttons = ArrayList<android.widget.Button>()
        fun collect(v: View?) {
            if (v is android.widget.Button) buttons.add(v)
            else if (v is ViewGroup) for (k in 0 until v.childCount) collect(v.getChildAt(k))
        }
        collect(shownDialog.window?.decorView)
        fun button(label: Int) = buttons.firstOrNull { it.text?.toString() == context.getString(label) }
        val cancelButton = button(R.string.lbl_cancel)
        val closeButton = button(R.string.kojiki_wgorder_close)
        val saveButton = button(R.string.lbl_save)
        closeButton?.let { KojikiDialog.stylePill(it, true) }
        paintButtons = {
            val changed = order.map { it.first } != r.order.map { it.first }
            cancelButton?.visibility = if (changed) View.VISIBLE else View.GONE
            saveButton?.visibility = if (changed) View.VISIBLE else View.GONE
            closeButton?.visibility = if (changed) View.GONE else View.VISIBLE
        }
        paint()
    }

    private class Pick(val packageName: String, val uid: Int, val label: String)

    /**
     * The app picker: search by name, package id or uid; a tap picks, a second tap takes it back;
     * [onAdd] gets the picked packages. Two users: "Add" on the profile's list of apps — which puts
     * apps there **without binding them**, every row arriving with its switch off (upstream's full
     * apps list binds on a tick; it stays on the profile's detail screen) — and the local proxy's
     * list of apps that may use it. [listed] are shown dimmed with [listedMark].
     */
    internal fun showPicker(
        context: Context, title: String, help: String, listedMark: String, listed: Set<String>,
        only: Set<String>? = null, confirm: String? = null,
        onAdd: (Set<String>) -> Unit
    ) {
        val owner = context as? LifecycleOwner ?: return
        val picked = HashSet<String>()
        var all: List<Pick> = emptyList()
        val field = KojikiDialog.input(context, "", context.getString(R.string.kojiki_wgapps_pick_hint))
        field.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val results = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        // Fork filter look (KojikiFilterHead, 2026-12-15): search with "found / total" and 族
        var head: KojikiFilterHead? = null
        var query = ""
        var sisters: Set<String>? = null
        var found = 0

        fun show() {
            val q = query.trim().lowercase()
            val only = sisters
            val matching =
                all.asSequence()
                    .filter {
                        (q.isEmpty() || it.label.lowercase().contains(q) ||
                            it.packageName.lowercase().contains(q) || it.uid.toString().contains(q)) &&
                            (only == null || it.packageName in only)
                    }
                    .toList()
            found = matching.size
            head?.refresh()
            val hits = matching.take(PICK_ROWS)
            results.removeAllViews()
            if (hits.isEmpty()) {
                results.addView(note(context, context.getString(R.string.kojiki_wgapps_pick_none), false))
                return
            }
            for (a in hits) {
                val on = listed.contains(a.packageName)
                val row = rowBox(context)
                val icon = ImageView(context).apply { tag = CustomUi.NO_RESTYLE_TAG }
                row.addView(
                    icon,
                    LinearLayout.LayoutParams(dp(context, 28f), dp(context, 28f)).apply { marginEnd = dp(context, 12f) })
                owner.lifecycleScope.launch {
                    val d = withContext(Dispatchers.IO) { Utilities.getIcon(context, a.packageName, a.label) }
                    icon.setImageDrawable(d ?: Utilities.getDefaultIcon(context))
                }
                val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                texts.addView(
                    TextView(context).apply {
                        tag = CustomUi.NO_RESTYLE_TAG
                        text = a.label
                        textSize = 15f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(KojikiDialog.textOf(context))
                    })
                texts.addView(note(context, "${a.uid} · ${a.packageName}", false).apply { maxLines = 1 })
                row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val mark =
                    TextView(context).apply {
                        tag = CustomUi.NO_RESTYLE_TAG
                        textSize = 13f
                        setTextColor(KojikiDialog.accentOf(context))
                        setPaddingRelative(dp(context, 10f), 0, 0, 0)
                    }
                fun paint() {
                    mark.text =
                        when {
                            on -> listedMark
                            picked.contains(a.packageName) -> "✓"
                            else -> "+"
                        }
                    row.alpha = if (on) 0.5f else 1f
                }
                paint()
                row.addView(mark)
                if (!on) {
                    row.setOnClickListener {
                        if (!picked.add(a.packageName)) picked.remove(a.packageName)
                        paint()
                    }
                }
                results.addView(row)
            }
        }

        KojikiDialog.show(
            context,
            title,
            listOf(
                KojikiDialog.Action(context.getString(R.string.lbl_cancel), leading = true),
                KojikiDialog.Action(confirm ?: context.getString(R.string.kojiki_wgapps_pick_add), main = true) {
                    if (picked.isNotEmpty()) onAdd(picked)
                }),
            maxContentFraction = 0.7f
        ) { box, _ ->
            val host = android.widget.FrameLayout(context)
            box.addView(host)
            box.addView(KojikiDialog.helper(context, help))
            box.addView(results)
            val spec =
                object : KojikiFilterHead.Spec {
                    override val screen = "wg_app_picker"
                    override val searchHint: String = context.getString(R.string.kojiki_wgapps_pick_hint)

                    override fun onSearch(query0: String) {
                        query = query0
                        show()
                    }

                    override fun counts() = KojikiFilterHead.Counts(found, all.size)

                    override fun clearAll() {
                        sisters = null
                        show()
                    }

                    override val hasSisters = true
                    override fun sisters() = sisters != null
                    override fun setSisters(on: Boolean) {
                        sisters = if (on) KojikiSisterApps.packages(context) else null
                        show()
                    }
                }
            head = KojikiFilterHead.install(context, spec, host, null)
        }
        field.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) = show()
            })
        owner.lifecycleScope.launch {
            all =
                withContext(Dispatchers.IO) {
                    com.celzero.bravedns.service.FirewallManager.getAllApps()
                        .mapNotNull { t ->
                            val info =
                                com.celzero.bravedns.service.FirewallManager.getAppInfoByPackage(t.packageName)
                                    ?: return@mapNotNull null
                            if (info.tombstoneTs > 0) null
                            else Pick(info.packageName, info.uid, info.appName.ifBlank { info.packageName })
                        }
                        .distinctBy { it.packageName }
                        .filter { only == null || only.contains(it.packageName) }
                        .sortedBy { it.label.lowercase() }
                }
            show()
        }
    }

    /**
     * The dialog that edits a binding's destination list (Feature 28) — shared by the profile's
     * full apps list and the rows here. Text that does not parse is refused and nothing is stored.
     */
    fun showDestinationsDialog(
        context: Context, proxyId: String, proxyName: String, packageName: String, label: String,
        retryText: String?, onSaved: () -> Unit
    ) {
        val field =
            KojikiDialog.input(
                context, retryText ?: KojikiWgDestinations.text(context, proxyId, packageName),
                "10.9.0.0/24", multiLine = true)
        field.inputType =
            android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        field.typeface = Typeface.MONOSPACE
        KojikiDialog.show(
            context,
            context.getString(R.string.kojiki_wgdest_title, label),
            listOf(
                KojikiDialog.Action(context.getString(R.string.lbl_cancel), leading = true),
                KojikiDialog.Action(context.getString(R.string.kojiki_wgdest_save), main = true) {
                    val text = field.text?.toString().orEmpty()
                    val bad = KojikiWgDestinations.firstInvalid(text)
                    if (bad != null) {
                        // nothing is stored: a typing error must never turn into "the whole profile"
                        Utilities.showToastUiCentered(
                            context, context.getString(R.string.kojiki_wgdest_invalid, bad), Toast.LENGTH_LONG)
                        showDestinationsDialog(context, proxyId, proxyName, packageName, label, text, onSaved)
                    } else {
                        KojikiWgDestinations.set(context, proxyId, packageName, text)
                        onSaved()
                    }
                })
        ) { box, _ ->
            box.addView(field)
            box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgdest_help, proxyName)))
        }
    }

    // ---- the profile's local proxy ---------------------------------------------------------------

    private fun proxyRow(
        list: LinearLayout, config: WgConfigFiles, allowed: List<Pair<String, String>>, onChanged: () -> Unit
    ): View {
        val context = list.context
        val id = config.id
        val row = rowBox(context)
        row.addView(
            ImageView(context).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                setImageDrawable(KojikiPills.icon(context, R.drawable.ic_proxy, "icon_view", 22))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            },
            LinearLayout.LayoutParams(dp(context, 28f), dp(context, 28f)).apply { marginEnd = dp(context, 12f) })
        val state = KojikiWgProxy.state(id)
        val address = KojikiWgProxy.HOST + ":" + KojikiWgProxy.port(context, id)
        val line =
            when (state) {
                KojikiWgProxy.State.OFF -> context.getString(R.string.kojiki_wgproxy_off)
                KojikiWgProxy.State.UP -> context.getString(R.string.kojiki_wgproxy_up)
                KojikiWgProxy.State.PROFILE_OFF -> context.getString(R.string.kojiki_wgproxy_profile_off)
                KojikiWgProxy.State.NO_VPN -> context.getString(R.string.kojiki_wgproxy_no_vpn)
                KojikiWgProxy.State.FAILED ->
                    context.getString(R.string.kojiki_wgproxy_failed, KojikiWgProxy.error(id).ifEmpty { "?" })
            }
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            TextView(context).apply {
                text = context.getString(R.string.kojiki_wgproxy_row, address)
                textSize = 15f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textColor(context))
            })
        texts.addView(
            note(
                context, line,
                state == KojikiWgProxy.State.FAILED || state == KojikiWgProxy.State.PROFILE_OFF ||
                    state == KojikiWgProxy.State.NO_VPN))
        // who may use it: the proxy's own list — a proxy that is on for nobody says so
        if (state != KojikiWgProxy.State.OFF || allowed.isNotEmpty()) {
            texts.addView(
                if (allowed.isEmpty()) note(context, context.getString(R.string.kojiki_wgproxy_for_none), true)
                else note(
                    context,
                    context.getString(R.string.kojiki_wgproxy_for, allowed.joinToString(", ") { it.second }), false))
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val sw = switch(context, KojikiWgProxy.isOn(id), true)
        sw.setOnClickListener {
            val want = sw.isChecked
            sw.isEnabled = false
            val owner = context as? LifecycleOwner ?: return@setOnClickListener
            owner.lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    KojikiWgProxy.setOn(context, id, want)
                    KojikiWgProxy.apply(context, id, "the switch")
                }
                onChanged()
            }
        }
        row.addView(sw)
        val menu = { proxyMenu(row, config, allowed, onChanged) }
        row.setOnClickListener { menu() }
        row.setOnLongClickListener { menu(); true }
        return row
    }

    private fun proxyMenu(
        anchor: View, config: WgConfigFiles, allowed: List<Pair<String, String>>, onChanged: () -> Unit
    ) {
        val context = anchor.context
        val id = config.id
        val items =
            listOf(
                CustomUi.MenuItem(
                    MENU_ALLOW, context.getString(R.string.kojiki_wgproxy_menu_allow),
                    icon = R.drawable.ic_app_info, opens = true)) +
            allowed.mapIndexed { i, a ->
                CustomUi.MenuItem(
                    MENU_DISALLOW_BASE + i, context.getString(R.string.kojiki_wgproxy_menu_disallow, a.second),
                    icon = R.drawable.ic_delete, danger = true)
            } +
            listOf(
                CustomUi.MenuItem(
                    MENU_TEST, context.getString(R.string.kojiki_wgproxy_menu_test),
                    icon = R.drawable.ic_refresh_white, opens = true, dividerBefore = true),
                CustomUi.MenuItem(MENU_COPY, context.getString(R.string.kojiki_wgproxy_menu_copy), icon = R.drawable.ic_copy),
                CustomUi.MenuItem(
                    MENU_PASSWORD, context.getString(R.string.kojiki_wgproxy_menu_password),
                    icon = R.drawable.ic_about_key, dividerBefore = true))
        CustomUi.showMenu(anchor, items) { which ->
            val owner = context as? LifecycleOwner ?: return@showMenu
            if (which >= MENU_DISALLOW_BASE) {
                val pkg = allowed.getOrNull(which - MENU_DISALLOW_BASE)?.first ?: return@showMenu
                KojikiWgProxy.disallow(context, id, pkg)
                KojikiDiag.log(KojikiDiag.Group.VPN, "local proxy ${config.name}: no longer allowed for $pkg")
                onChanged()
                return@showMenu
            }
            when (which) {
                MENU_ALLOW ->
                    showPicker(
                        context, context.getString(R.string.kojiki_wgproxy_allow_title, config.name),
                        context.getString(R.string.kojiki_wgproxy_allow_help),
                        context.getString(R.string.kojiki_wgproxy_allow_listed),
                        allowed.map { it.first }.toSet()
                    ) { picked ->
                        KojikiWgProxy.allow(context, id, picked)
                        KojikiDiag.log(
                            KojikiDiag.Group.VPN,
                            "local proxy ${config.name}: allowed for ${picked.sorted().joinToString()}")
                        onChanged()
                    }
                MENU_TEST -> showTest(context, owner, config)
                MENU_COPY -> {
                    val text =
                        "http://${KojikiWgProxy.user(context, id)}:${KojikiWgProxy.password(context, id)}" +
                            "@${KojikiWgProxy.HOST}:${KojikiWgProxy.port(context, id)}"
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("proxy", text))
                    Utilities.showToastUiCentered(
                        context, context.getString(R.string.kojiki_wgproxy_copied), Toast.LENGTH_SHORT)
                }
                MENU_PASSWORD ->
                    owner.lifecycleScope.launch {
                        withContext(Dispatchers.IO) {
                            KojikiWgProxy.newPassword(context, id)
                            KojikiWgProxy.apply(context, id, "a new password")
                        }
                        Utilities.showToastUiCentered(
                            context, context.getString(R.string.kojiki_wgproxy_password_done), Toast.LENGTH_LONG)
                        onChanged()
                    }
            }
        }
    }

    private fun showTest(context: Context, owner: LifecycleOwner, config: WgConfigFiles) {
        var body: TextView? = null
        KojikiDialog.show(
            context,
            context.getString(R.string.kojiki_wgproxy_test_title, config.name),
            listOf(KojikiDialog.Action(context.getString(R.string.lbl_dismiss), main = true))
        ) { box, _ ->
            body = KojikiDialog.helper(context, context.getString(R.string.kojiki_wgproxy_test_running, KojikiWgProxy.TEST_HOST))
            box.addView(body)
        }
        owner.lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { KojikiWgProxy.test(context, config.id) }
            val verdict =
                when {
                    !r.viaOk -> context.getString(R.string.kojiki_wgproxy_test_refused)
                    !r.directOk -> ""
                    r.viaProxy == r.direct -> context.getString(R.string.kojiki_wgproxy_test_same)
                    else -> context.getString(R.string.kojiki_wgproxy_test_ok)
                }
            body?.text =
                context.getString(R.string.kojiki_wgproxy_test_via, r.viaProxy) + "\n" +
                    context.getString(R.string.kojiki_wgproxy_test_direct, r.direct) +
                    (if (verdict.isEmpty()) "" else "\n\n" + verdict)
        }
    }
}
