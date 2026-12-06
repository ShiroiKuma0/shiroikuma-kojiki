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
                setPaddingRelative(dp(context, 13f), 0, dp(context, 13f), dp(context, 10f))
                visibility = View.GONE
            }
        column.addView(
            list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(
            column, if (at < 0) 0 else at,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return list
    }

    private class Loaded(val rows: List<KojikiWgApps.Row>, val icons: Map<String, Drawable?>)

    /**
     * Fill [list] for [config]. [onChanged] runs after a switch changed a binding; [enableProfile]
     * turns the profile on the way the card's own switch does.
     */
    fun bind(list: LinearLayout, config: WgConfigFiles, enableProfile: () -> Unit, onChanged: () -> Unit) {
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
        owner.lifecycleScope.launch {
            val loaded =
                withContext(Dispatchers.IO) {
                    val rows = KojikiWgApps.rows(context, proxyId)
                    val icons = HashMap<String, Drawable?>()
                    for (r in rows.take(MAX_ROWS)) {
                        icons[r.packageName] =
                            if (r.installed) Utilities.getIcon(context, r.packageName, r.label) else null
                    }
                    Loaded(rows, icons)
                }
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
                setPaddingRelative(0, dp(context, 4f), 0, dp(context, 4f))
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
                setPaddingRelative(0, dp(context, 6f), dp(context, 8f), dp(context, 6f))
                setOnClickListener {
                    KojikiWgApps.setOpen(context, proxyId, !open)
                    fill(list, config, proxyId, loaded, onChanged)
                }
            }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(
            pill(context, context.getString(R.string.kojiki_wgapps_add) + "  ›") {
                showPicker(context, config, proxyId, loaded.rows.map { it.packageName }.toSet(), onChanged)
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
        list.addView(proxyRow(list, config, onChanged))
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
            setPaddingRelative(0, dp(context, 5f), 0, dp(context, 5f))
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
                        else R.string.kojiki_wgapps_profile_off_direct)
                }
                else -> {
                    val parts = ArrayList<String>()
                    parts.add(
                        if (r.destinations.isNotEmpty()) context.getString(R.string.kojiki_wgdest_only, r.destinations)
                        else context.getString(R.string.kojiki_wgapps_via))
                    if (r.others.isNotEmpty()) {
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

    private class Pick(val packageName: String, val uid: Int, val label: String)

    /**
     * "Add": put apps on the profile's list **without binding them** — every row arrives with
     * its switch off. (Upstream's full apps list binds on a tick; it stays on the profile's detail
     * screen.) Search by name, package id or uid; a tap picks, a second tap takes it back.
     */
    private fun showPicker(
        context: Context, config: WgConfigFiles, proxyId: String, listed: Set<String>, onChanged: () -> Unit
    ) {
        val owner = context as? LifecycleOwner ?: return
        val picked = HashSet<String>()
        var all: List<Pick> = emptyList()
        val field = KojikiDialog.input(context, "", context.getString(R.string.kojiki_wgapps_pick_hint))
        field.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val results = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun show() {
            val q = field.text?.toString().orEmpty().trim().lowercase()
            val hits =
                all.asSequence()
                    .filter {
                        q.isEmpty() || it.label.lowercase().contains(q) ||
                            it.packageName.lowercase().contains(q) || it.uid.toString().contains(q)
                    }
                    .take(PICK_ROWS).toList()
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
                            on -> context.getString(R.string.kojiki_wgapps_pick_listed)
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
            context.getString(R.string.kojiki_wgapps_pick_title, config.name),
            listOf(
                KojikiDialog.Action(context.getString(R.string.lbl_cancel), leading = true),
                KojikiDialog.Action(context.getString(R.string.kojiki_wgapps_pick_add), main = true) {
                    if (picked.isNotEmpty()) {
                        KojikiWgApps.add(context, proxyId, picked)
                        KojikiWgApps.setOpen(context, proxyId, true)
                        onChanged()
                    }
                }),
            maxContentFraction = 0.7f
        ) { box, _ ->
            box.addView(field)
            box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_wgapps_pick_help)))
            box.addView(results)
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

    private fun proxyRow(list: LinearLayout, config: WgConfigFiles, onChanged: () -> Unit): View {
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
        val menu = { proxyMenu(row, config, onChanged) }
        row.setOnClickListener { menu() }
        row.setOnLongClickListener { menu(); true }
        return row
    }

    private fun proxyMenu(anchor: View, config: WgConfigFiles, onChanged: () -> Unit) {
        val context = anchor.context
        val id = config.id
        val items =
            listOf(
                CustomUi.MenuItem(MENU_TEST, context.getString(R.string.kojiki_wgproxy_menu_test), icon = R.drawable.ic_refresh_white, opens = true),
                CustomUi.MenuItem(MENU_COPY, context.getString(R.string.kojiki_wgproxy_menu_copy), icon = R.drawable.ic_copy),
                CustomUi.MenuItem(
                    MENU_PASSWORD, context.getString(R.string.kojiki_wgproxy_menu_password),
                    icon = R.drawable.ic_about_key, dividerBefore = true))
        CustomUi.showMenu(anchor, items) { which ->
            val owner = context as? LifecycleOwner ?: return@showMenu
            when (which) {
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
