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
import android.content.res.ColorStateList
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.celzero.bravedns.R
import com.celzero.bravedns.database.AppInfo
import com.celzero.bravedns.databinding.ActivityAppDetailsBinding
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.ui.fragment.ConnectionTrackerFragment
import com.celzero.bravedns.ui.fragment.DnsLogFragment
import com.google.android.material.chip.Chip

/**
 * Fork (白い熊 考直): the page of one app under three house tabs — Rules · Logs · Statistics —
 * below a head that stays in view (2026-12-30).
 *
 * Arranged at run time out of upstream's views: the head, the two switch rows and the whole
 * statistics part are moved with their ids and listeners; upstream's grid of rule buttons stays
 * in the hidden part, and the pills here press those buttons, so what a rule change does is still
 * upstream's code (AppInfoActivity). The activity tells this page every new state ([paint],
 * [roaming], [loaded], [noted]).
 */
class KojikiAppPage(
    private val activity: FragmentActivity,
    private val b: ActivityAppDetailsBinding,
    private val uid: Int,
    /** The rule goes, the blocks of the single networks stay. */
    private val noRule: () -> Unit
) {
    private val c: Context = activity
    private val prefs = c.getSharedPreferences("kojiki_ui", Context.MODE_PRIVATE)

    private fun dp(v: Float) = KojikiLook.dp(c, v)

    private val state = KojikiLook.text(c, "", 14f, KojikiDialog.accentOf(c), bold = true)
    private val note = ImageView(c)
    private val pages = ArrayList<View>()
    private val bar = KojikiTabBar(c)
    private val logBar = KojikiTabBar(c, small = true)
    private val logs = FrameLayout(c).apply { id = R.id.kojiki_app_logs; fitsSystemWindows = false }
    private val nothing =
        KojikiLook.text(c, c.getString(R.string.kojiki_app_no_stats), 14f, KojikiLook.note(c)).apply {
            setPaddingRelative(dp(12f), dp(16f), dp(12f), dp(16f))
            visibility = View.GONE
        }

    private val wifi = network(R.string.kojiki_fwh_wifi, R.drawable.ic_firewall_wifi_on, "app_wifi", b.aadAppSettingsBlockWifi, KojikiFirewallHelp.Rule.WIFI)
    private val data = network(R.string.kojiki_fwh_data, R.drawable.ic_firewall_data_on, "app_data", b.aadAppSettingsBlockMd, KojikiFirewallHelp.Rule.DATA)
    private val roam = network(R.string.kojiki_roaming, R.drawable.ic_kojiki_roaming_on, "app_roaming", b.aadAppSettingsBlockRoaming, KojikiFirewallHelp.Rule.ROAMING)

    private var rule = FirewallManager.FirewallStatus.NONE
    private val rules: Map<FirewallManager.FirewallStatus, TextView> =
        linkedMapOf(
            FirewallManager.FirewallStatus.NONE to
                KojikiLook.pill(c, c.getString(R.string.kojiki_rule_none), R.drawable.ic_kojiki_rf_norule, "app_norule") {
                    if (rule != FirewallManager.FirewallStatus.NONE) noRule()
                },
            FirewallManager.FirewallStatus.EXCLUDE to
                choice(FirewallManager.FirewallStatus.EXCLUDE, R.string.ada_app_exclude, R.drawable.ic_firewall_exclude_on, "app_exclude", b.aadAppSettingsExclude, KojikiFirewallHelp.Rule.EXCLUDE),
            FirewallManager.FirewallStatus.BYPASS_UNIVERSAL to
                choice(FirewallManager.FirewallStatus.BYPASS_UNIVERSAL, R.string.ada_app_bypass_univ, R.drawable.ic_firewall_bypass_on, "app_bypass", b.aadAppSettingsBypassUniv, KojikiFirewallHelp.Rule.BYPASS_UNIVERSAL),
            FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL to
                choice(FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL, R.string.ada_app_bypass_dns_firewall, R.drawable.ic_bypass_dns_firewall_on, "app_bypass_dns", b.aadAppSettingsBypassDnsFirewall, KojikiFirewallHelp.Rule.BYPASS_DNS_FIREWALL),
            FirewallManager.FirewallStatus.ISOLATE to
                choice(FirewallManager.FirewallStatus.ISOLATE, R.string.ada_app_isolate, R.drawable.ic_firewall_lockdown_on, "app_isolate", b.aadAppSettingsIsolate, KojikiFirewallHelp.Rule.ISOLATE))

    private fun network(label: Int, icon: Int, role: String, press: View, help: KojikiFirewallHelp.Rule): TextView =
        KojikiLook.pill(c, c.getString(label), icon, role) { press.performClick() }.also { explain(it, help) }

    private fun choice(
        status: FirewallManager.FirewallStatus, label: Int, icon: Int, role: String, press: View,
        help: KojikiFirewallHelp.Rule
    ): TextView =
        // exactly one rule holds: a tap on the one that does changes nothing, "No rule" takes it off
        KojikiLook.pill(c, c.getString(label), icon, role) { if (rule != status) press.performClick() }
            .also { explain(it, help) }

    private fun explain(v: View, help: KojikiFirewallHelp.Rule) {
        v.setOnLongClickListener { KojikiFirewallHelp.show(c, help); true }
    }

    // ---- building ------------------------------------------------------------------------------

    private fun build() {
        val content = b.root.parent as? ViewGroup ?: return
        val scroll = b.root
        content.removeView(scroll)
        ViewCompat.setOnApplyWindowInsetsListener(scroll, null)
        scroll.fitsSystemWindows = false
        scroll.setPaddingRelative(0, 0, 0, 0)

        val page = KojikiLook.column(c)
        page.id = R.id.kojiki_page
        page.setBackgroundColor(KojikiRoles.color(c, "background"))
        ViewCompat.setOnApplyWindowInsetsListener(page) { v, insets ->
            val bars =
                insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED // the parts of the page would pad themselves once more
        }
        head(page)
        page.addView(bar, KojikiLook.wide(top = dp(4f)))

        val holder = FrameLayout(c).apply { fitsSystemWindows = false }
        pages.add(rulesPage())
        pages.add(logsPage())
        pages.add(statisticsPage(scroll))
        for (p in pages) holder.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
        page.addView(holder, LinearLayout.LayoutParams(MATCH, 0, 1f))
        content.addView(page, ViewGroup.LayoutParams(MATCH, MATCH))
        ViewCompat.requestApplyInsets(page)

        logBar.setTabs(
            listOf(
                KojikiTabBar.Tab(c.getString(R.string.kojiki_app_log_network), R.drawable.ic_network, "section_frame"),
                KojikiTabBar.Tab(c.getString(R.string.kojiki_app_log_dns), R.drawable.ic_website, "section_words")),
            prefs.getInt(KEY_LOG, 0).coerceIn(0, 1))
        logBar.onSelect = { showLog(it) }
        val first = prefs.getInt(KEY_TAB, 0).coerceIn(0, 2)
        bar.setTabs(
            listOf(
                KojikiTabBar.Tab(c.getString(R.string.kojiki_app_tab_rules), R.drawable.ic_dns_firewall, "section_controls"),
                KojikiTabBar.Tab(c.getString(R.string.kojiki_app_tab_logs), R.drawable.ic_logs, "section_words"),
                KojikiTabBar.Tab(c.getString(R.string.kojiki_app_tab_stats), R.drawable.ic_statistics, "section_reach")),
            first)
        bar.onSelect = { show(it) }
        show(first)
    }

    private fun show(i: Int) {
        bar.select(i)
        prefs.edit().putInt(KEY_TAB, i).apply()
        pages.forEachIndexed { n, p -> p.visibility = if (n == i) View.VISIBLE else View.GONE }
        if (i == 1) showLog(prefs.getInt(KEY_LOG, 0).coerceIn(0, 1))
    }

    private fun head(page: LinearLayout) {
        val row = KojikiLook.free(b.aadAppDetailRl)
        row.setPaddingRelative(dp(12f), dp(8f), dp(6f), dp(4f))
        b.aadAppDetailIcon.layoutParams =
            (b.aadAppDetailIcon.layoutParams).apply { width = dp(48f); height = dp(48f) }
        (b.aadAppDetailLl.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = dp(10f)
        b.aadAppDetailName.setTag(R.id.kojiki_text_level, KojikiTextLevel.TITLE)
        b.aadPkgName.setTag(R.id.kojiki_text_level, KojikiTextLevel.NOTE)
        (b.aadPkgName.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin = 0
        // upstream's sentence ("This app is allowed 2 min. ago.") gives way to a coloured state
        val ll = b.aadAppDetailLl
        val at = ll.indexOfChild(b.aadFirewallStatus)
        b.aadFirewallStatus.visibility = View.GONE
        ll.addView(state, at + 1, ViewGroup.MarginLayoutParams(MATCH, WRAP).apply { topMargin = dp(2f) })
        KojikiGlyphs.watch(b.aadDataUsageStatus)
        page.addView(row, KojikiLook.wide())

        note.apply {
            tag = CustomUi.NO_RESTYLE_TAG
            contentDescription = c.getString(R.string.kojiki_note)
            setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
            setOnClickListener { b.aadNotesChip.performClick() }
            setOnLongClickListener { KojikiFirewallHelp.show(c, KojikiFirewallHelp.Rule.NOTE); true }
        }
        noted("")
        row.addView(note, row.indexOfChild(b.aadAppInfoIcon), LinearLayout.LayoutParams(dp(42f), dp(42f)))
        b.aadAppInfoIcon.apply {
            tag = CustomUi.NO_RESTYLE_TAG
            imageTintList = null
            setImageDrawable(KojikiPills.icon(c, R.drawable.ic_info_white, "icon_view", 24))
            (layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = 0
        }
    }

    private fun rulesPage(): View {
        val column = KojikiLook.column(c)
        column.setPaddingRelative(dp(12f), dp(4f), dp(12f), dp(24f))

        fun block(label: Int, icon: Int, role: String, hint: Int = 0) {
            if (column.childCount > 0) {
                column.addView(
                    KojikiLook.divider(c),
                    LinearLayout.LayoutParams(MATCH, dp(1f)).apply { topMargin = dp(2f); bottomMargin = dp(2f) })
            }
            val line = KojikiLook.line(c)
            line.addView(KojikiLook.heading(c, c.getString(label), icon, role), KojikiLook.wide(weight = 1f))
            if (hint != 0) line.addView(KojikiLook.text(c, c.getString(hint), 12f, KojikiLook.note(c)), KojikiLook.wrap())
            column.addView(line, KojikiLook.wide())
        }

        block(R.string.kojiki_app_networks, R.drawable.ic_network, "section_controls", R.string.kojiki_app_networks_hint)
        column.addView(KojikiLook.flow(c).also { f -> listOf(wifi, data, roam).forEach { KojikiLook.add(f, it) } }, KojikiLook.wide())

        block(R.string.kojiki_app_rule, R.drawable.ic_kojiki_ff_rule, "section_reach", R.string.kojiki_app_rule_hint)
        column.addView(KojikiLook.flow(c).also { f -> rules.values.forEach { KojikiLook.add(f, it) } }, KojikiLook.wide())

        block(R.string.kojiki_app_own_rules, R.drawable.ic_kojiki_ff_blocklist, "section_words")
        column.addView(
            KojikiLook.flow(c).also { f ->
                KojikiLook.add(f, counted(R.string.lbl_ip_rules, R.drawable.ic_ip_address, "section_frame", b.aadIpBlockHeader, b.aadIpBlockCard))
                KojikiLook.add(f, counted(R.string.lbl_domain_rules, R.drawable.ic_website, "section_words", b.aadDomainBlockHeader, b.aadDomainBlockCard))
            },
            KojikiLook.wide())

        block(R.string.kojiki_app_more, R.drawable.ic_other_settings, "section_base")
        switchRow(column, b.excludeProxyRl, b.excludeProxyIcon, R.drawable.ic_proxy_white, "section_frame", b.excludeProxyTxt, b.aadProxyDetails)
        switchRow(column, b.tempAllowRl, b.tempAllowIcon, R.drawable.ic_timer, "section_reach", b.tempAllowTxt, b.tempAllowDesc)

        return NestedScrollView(c).apply {
            fitsSystemWindows = false
            isFillViewport = true
            addView(column, FrameLayout.LayoutParams(MATCH, WRAP))
        }
    }

    /** "IP rules 3 ›": the number is read off upstream's own label, wherever it comes from. */
    private fun counted(label: Int, icon: Int, role: String, number: TextView, press: View): TextView {
        val pill = KojikiLook.pill(c, "", icon, role) { press.performClick() }
        fun tell() {
            val n = number.text.toString().ifBlank { "0" }
            pill.text = c.getString(R.string.kojiki_app_counted, c.getString(label), n)
        }
        number.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) = Unit
                override fun afterTextChanged(s: Editable?) = tell()
            })
        tell()
        return pill
    }

    private fun switchRow(
        column: LinearLayout, row: ViewGroup, icon: ImageView, res: Int, role: String, title: TextView, desc: TextView
    ) {
        KojikiLook.free(row)
        row.minimumHeight = 0
        row.setPaddingRelative(0, dp(5f), 0, dp(5f))
        icon.tag = CustomUi.NO_RESTYLE_TAG
        icon.alpha = 1f
        icon.imageTintList = null
        icon.setImageDrawable(KojikiPills.icon(c, res, role, 22))
        (icon.layoutParams as ViewGroup.MarginLayoutParams).apply { width = dp(22f); height = dp(22f); marginEnd = dp(10f) }
        title.setTag(R.id.kojiki_text_level, KojikiTextLevel.TITLE)
        desc.setTag(R.id.kojiki_text_level, KojikiTextLevel.NOTE)
        column.addView(row, KojikiLook.wide())
    }

    // ---- logs ----------------------------------------------------------------------------------

    private fun logsPage(): View =
        KojikiLook.column(c).apply {
            addView(logBar, KojikiLook.wide(top = dp(4f)))
            addView(logs, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }

    private fun showLog(i: Int) {
        logBar.select(i)
        prefs.edit().putInt(KEY_LOG, i).apply()
        val fm = activity.supportFragmentManager
        if (fm.isStateSaved || fm.isDestroyed) return
        val t = fm.beginTransaction()
        TAGS.forEachIndexed { n, tag ->
            val f = fm.findFragmentByTag(tag)
            if (n == i) {
                if (f == null) t.add(R.id.kojiki_app_logs, log(n), tag) else t.show(f)
            } else if (f != null) t.hide(f)
        }
        t.commit()
    }

    private fun log(n: Int): Fragment {
        val of = "U:$uid" // NetworkLogsActivity.RULES_SEARCH_ID_UID
        return if (n == 0) ConnectionTrackerFragment.newInstance(of) else DnsLogFragment.newInstance(of)
    }

    // ---- statistics ----------------------------------------------------------------------------

    private fun statisticsPage(scroll: View): View {
        for (v in listOf<View>(b.aadAapFirewallNewCard, b.aadAppSettingsCard, b.aadKojikiLogsRl)) v.visibility = View.GONE
        val header = KojikiLook.free(b.aadStatsHeaderLl)
        header.setPaddingRelative(0, dp(4f), 0, 0)
        val blocks =
            listOf(
                Block(b.aadActiveConnsRl, b.aadIaActiveConnsLl, R.drawable.ic_kojiki_ff_time, "section_base"),
                Block(b.aadMostContactedCountriesRl, b.aadIaCountriesLl, R.drawable.ic_kojiki_g_all, "section_words"),
                Block(b.aadAsnRl, b.aadIaAsnLl, R.drawable.ic_kojiki_ff_server, "section_controls"),
                Block(b.aadBlockedAsnRl, b.aadIaBlockedAsnLl, R.drawable.ic_kojiki_ff_server, "section_warning"),
                Block(b.aadBlocklistRl, b.aadIaBlocklistLl, R.drawable.ic_kojiki_ff_blocklist, "section_flash"),
                Block(b.aadMostContactedDomainRl, b.aadIaDomainsLl, R.drawable.ic_website, "section_reach"),
                Block(b.aadBlockedDomainsRl, b.aadIaBlockedDomainsLl, R.drawable.ic_website, "section_warning"),
                Block(b.aadMostContactedIpsRl, b.aadIaIpsLl, R.drawable.ic_ip_address, "section_frame"),
                Block(b.aadBlockedIpsRl, b.aadIaBlockedIpsLl, R.drawable.ic_ip_address, "section_warning"))
        for (k in blocks) {
            blockHead(k.list, k)
            k.list.setPaddingRelative(dp(12f), dp(6f), dp(12f), 0)
            (k.charts.getChildAt(0) as? ViewGroup)?.let { blockHead(it, k) }
            k.charts.setPaddingRelative(dp(12f), dp(8f), dp(12f), 0)
        }
        return KojikiLook.column(c).apply {
            addView(header, KojikiLook.wide())
            addView(nothing, KojikiLook.wide())
            addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }
    }

    private class Block(val list: ViewGroup, val charts: ViewGroup, val icon: Int, val role: String)

    private fun blockHead(line: ViewGroup, k: Block) {
        for (i in 0 until line.childCount) {
            when (val v = line.getChildAt(i)) {
                is Chip -> if (v.id != R.id.aad_close_conns_chip) all(v)
                is TextView -> {
                    v.setTag(R.id.kojiki_text_level, KojikiTextLevel.TITLE)
                    v.gravity = Gravity.CENTER_VERTICAL
                    KojikiLook.startIcon(v, k.icon, k.role, 20)
                }
            }
        }
    }

    /** Upstream's "see more" chip as the thin pill "All ›". */
    private fun all(chip: Chip) {
        chip.tag = CustomUi.NO_RESTYLE_TAG
        chip.text = c.getString(R.string.kojiki_app_all)
        chip.chipBackgroundColor = ColorStateList.valueOf(KojikiRoles.color(c, "button_ground"))
        chip.chipStrokeColor = ColorStateList.valueOf(KojikiRoles.color(c, "button_frame"))
        chip.chipStrokeWidth = dp(1.25f).toFloat()
        chip.chipCornerRadius = dp(100f).toFloat()
        chip.setTextColor(KojikiRoles.color(c, "button_label"))
        chip.typeface = KojikiLook.face(c, false)
    }

    // ---- what the activity tells ---------------------------------------------------------------

    fun loaded(app: AppInfo) {
        b.aadPkgName.text = c.getString(R.string.kojiki_app_id, app.packageName, app.uid)
        noted(app.notes)
    }

    fun noted(text: String?) {
        val has = !text.isNullOrBlank()
        note.setImageDrawable(
            KojikiPills.icon(c, if (has) R.drawable.ic_kojiki_note else R.drawable.ic_kojiki_note_add, "filter_note", 24))
    }

    fun excludable(can: Boolean) {
        rules[FirewallManager.FirewallStatus.EXCLUDE]?.let { it.isEnabled = can; it.alpha = if (can) 1f else 0.38f }
    }

    /** Nothing was recorded of this app yet: say so instead of an empty page. */
    fun empty(is_: Boolean) {
        nothing.visibility = if (is_) View.VISIBLE else View.GONE
    }

    fun paint(status: FirewallManager.FirewallStatus, conn: FirewallManager.ConnectionStatus, since: CharSequence?) {
        rule = status
        for ((s, pill) in rules) KojikiLook.style(pill, s == status)
        // an untracked app has no rule of its own
        if (status !in rules) rules[FirewallManager.FirewallStatus.NONE]?.let { KojikiLook.style(it, true) }
        val passes = status == FirewallManager.FirewallStatus.EXCLUDE || status == FirewallManager.FirewallStatus.ISOLATE
        val wifiOff = !passes && (conn.wifi() || conn.blocked())
        val dataOff = !passes && (conn.mobileData() || conn.blocked())
        net(wifi, !wifiOff, R.drawable.ic_firewall_wifi_on, R.drawable.ic_firewall_wifi_off, "app_wifi")
        net(data, !dataOff, R.drawable.ic_firewall_data_on, R.drawable.ic_firewall_data_off, "app_data")

        val block =
            when {
                wifiOff && dataOff -> R.string.kojiki_app_state_blocked
                wifiOff -> R.string.kojiki_app_state_no_wifi
                dataOff -> R.string.kojiki_app_state_no_data
                else -> 0
            }
        val (label, role) =
            when (status) {
                FirewallManager.FirewallStatus.EXCLUDE -> R.string.kojiki_app_state_excluded to "app_exclude"
                FirewallManager.FirewallStatus.BYPASS_UNIVERSAL -> R.string.ada_app_bypass_univ to "app_bypass"
                FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL -> R.string.ada_app_bypass_dns_firewall to "app_bypass_dns"
                FirewallManager.FirewallStatus.ISOLATE -> R.string.kojiki_app_state_isolated to "app_isolate"
                else -> if (block != 0) block to "log_blocked" else R.string.kojiki_app_state_allowed to "log_allowed"
            }
        val parts = arrayListOf(c.getString(label))
        if (block != 0 && block != label) parts.add(c.getString(block))
        since?.let { parts.add(it.toString()) }
        state.text = parts.joinToString(" · ")
        state.setTextColor(KojikiRoles.color(c, role))
    }

    fun roaming(off: Boolean, dataOff: Boolean) {
        net(roam, !off, R.drawable.ic_kojiki_roaming_on, R.drawable.ic_kojiki_roaming_off, "app_roaming")
        roam.alpha = if (dataOff) 0.45f else 1f
    }

    private fun net(pill: TextView, on: Boolean, lit: Int, struck: Int, role: String) {
        KojikiLook.startIcon(pill, if (on) lit else struck, role, 21, if (c.resources.configuration.screenWidthDp < 480) 6f else 8f)
        KojikiLook.style(pill, strong = on)
    }

    companion object {
        private const val KEY_TAB = "app_page_tab"
        private const val KEY_LOG = "app_page_log"
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private val TAGS = arrayOf("kojiki_app_log_net", "kojiki_app_log_dns")

        /**
         * The page, or null when the theme is not ours: then upstream's page stays, and log
         * fragments a former instance left behind are taken out, since their place is gone.
         */
        fun build(activity: FragmentActivity, b: ActivityAppDetailsBinding, uid: Int, noRule: () -> Unit): KojikiAppPage? {
            if (CustomUi.customThemeActive) return KojikiAppPage(activity, b, uid, noRule).apply { build() }
            val fm = activity.supportFragmentManager
            val left = TAGS.mapNotNull { fm.findFragmentByTag(it) }
            if (left.isNotEmpty() && !fm.isStateSaved) {
                fm.beginTransaction().apply { left.forEach { remove(it) } }.commitNow()
            }
            return null
        }

        /** The colour of a statistics block (its bars and its ring), by the block's kind. */
        fun blockColor(context: Context, kind: String): Int =
            KojikiRoles.color(
                context,
                when (kind) {
                    "COUNTRIES" -> "section_words"
                    "ASN" -> "section_controls"
                    "DOMAINS" -> "section_reach"
                    "IPS" -> "section_frame"
                    "BLOCKLISTS" -> "section_flash"
                    "BLOCKED_ASN", "BLOCKED_DOMAINS", "BLOCKED_IPS" -> "section_warning"
                    else -> "section_base"
                })
    }
}
