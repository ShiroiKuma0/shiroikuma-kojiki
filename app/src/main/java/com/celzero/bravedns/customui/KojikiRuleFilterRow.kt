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

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import com.celzero.bravedns.R
import com.celzero.bravedns.databinding.ActivityAppListBinding
import com.celzero.bravedns.ui.activity.AppListActivity
import com.celzero.bravedns.ui.activity.AppListActivity.FirewallFilter

/**
 * Fork (白い熊 考直): the filter row of the apps view.
 *
 * Upstream's row under the pill bar was a bulk toolbar: each icon applied a rule — Exclude, Bypass,
 * Isolate, block WiFi … — to **every app the list showed**. One stray tap on a long list rewrote the
 * firewall. These icons only **filter**; nothing they do changes a rule (a rule is set by the four
 * icons on an app's own row, [FirewallAppListAdapter.bindRules]).
 *
 * Order = the order a row shows its own icons: the four rules, then WiFi, data, roaming — with
 * "no rule" added at the left of them. Lit = the filter is on; unlit = dim; never filled. The four
 * rules and WiFi / data are one family (one at a time — they ride on [AppListActivity.Filters.firewallFilter],
 * the same filter the pill bar's matching pills use); roaming is its own toggle and combines with
 * them. A clear icon shows while any of them is on. The ids keep their old `ffa_toggle_all_*`
 * names, so the binding stays.
 */
object KojikiRuleFilterRow {

    private enum class Kind(val firewall: FirewallFilter?) {
        NO_RULE(FirewallFilter.NO_RULE),
        EXCLUDE(FirewallFilter.EXCLUDED),
        BYPASS(FirewallFilter.BYPASS_UNIVERSAL),
        BYPASS_DNS(FirewallFilter.BYPASS_DNS),
        ISOLATE(FirewallFilter.LOCKDOWN),
        WIFI(FirewallFilter.BLOCKED_WIFI),
        DATA(FirewallFilter.BLOCKED_MOBILE_DATA),
        ROAMING(null)
    }

    private fun views(b: ActivityAppListBinding): List<Pair<Kind, ImageView>> =
        listOf(
            Kind.NO_RULE to b.ffaToggleAllNorule,
            Kind.EXCLUDE to b.ffaToggleAllExclude,
            Kind.BYPASS to b.ffaToggleAllBypass,
            Kind.BYPASS_DNS to b.ffaToggleAllBypassDnsFirewall,
            Kind.ISOLATE to b.ffaToggleAllLockdown,
            Kind.WIFI to b.ffaToggleAllWifi,
            Kind.DATA to b.ffaToggleAllMobileData,
            Kind.ROAMING to b.ffaToggleAllRoaming)

    private fun label(activity: Activity, k: Kind): String =
        if (k == Kind.ROAMING) activity.getString(R.string.kojiki_filter_roaming)
        else k.firewall!!.getLabel(activity)

    private fun isOn(f: AppListActivity.Filters?, k: Kind): Boolean =
        when {
            f == null -> false
            k == Kind.ROAMING -> f.roamingOnly
            else -> f.firewallFilter == k.firewall
        }

    /** Wire the taps once; [refresh] then keeps the lit states current. */
    fun bind(activity: Activity, b: ActivityAppListBinding) {
        for ((k, v) in views(b)) {
            v.setOnClickListener {
                val f = AppListActivity.filters.value ?: AppListActivity.Filters()
                if (k == Kind.ROAMING) f.setRoaming(activity, !f.roamingOnly)
                else f.firewallFilter = if (isOn(f, k)) FirewallFilter.ALL else k.firewall!!
                AppListActivity.filters.value = f
                AppListActivity.filters.postValue(f)
            }
            TooltipCompat.setTooltipText(v, label(activity, k))
            v.setOnLongClickListener {
                // the platform tooltip is the long-press; the click handler above stays a filter
                false
            }
        }
        b.ffaRuleFilterClear.setOnClickListener {
            val f = AppListActivity.filters.value ?: return@setOnClickListener
            if (f.firewallFilter in rowFilters) f.firewallFilter = FirewallFilter.ALL
            f.setRoaming(activity, false)
            AppListActivity.filters.value = f
            AppListActivity.filters.postValue(f)
        }
        TooltipCompat.setTooltipText(
            b.ffaRuleFilterClear, activity.getString(R.string.kojiki_rowfilter_clear))
        b.ffaAppInfoIcon.setOnClickListener { showInfo(activity) }
    }

    private val rowFilters =
        setOf(
            FirewallFilter.NO_RULE, FirewallFilter.EXCLUDED, FirewallFilter.BYPASS_UNIVERSAL,
            FirewallFilter.BYPASS_DNS, FirewallFilter.LOCKDOWN, FirewallFilter.BLOCKED_WIFI,
            FirewallFilter.BLOCKED_MOBILE_DATA)

    /** Light the icons of the filters that are on; show the clear icon while any is. */
    fun refresh(activity: Activity, b: ActivityAppListBinding, f: AppListActivity.Filters?) {
        var any = false
        for ((k, v) in views(b)) {
            val on = isOn(f, k)
            any = any || on
            v.alpha = if (on) 1f else 0.45f
            CustomUi.tintToggle(activity, v, CustomUi.ToggleState.ALLOWED)
        }
        CustomUi.tintToggle(activity, b.ffaRuleFilterClear, CustomUi.ToggleState.ALLOWED)
        b.ffaRuleFilterClear.visibility = if (any) View.VISIBLE else View.GONE
    }

    /**
     * What the icons are — in the fork's own bordered box (Feature 6d). Upstream's info dialog was
     * a Material alert whose surface came out with cut corners, and its text described the bulk
     * buttons this row no longer has.
     */
    private fun showInfo(activity: Activity) {
        val d = activity.resources.displayMetrics.density
        KojikiDialog.show(
            activity,
            activity.getString(R.string.kojiki_rowfilter_info_title),
            listOf(KojikiDialog.Action(activity.getString(R.string.fapps_info_dialog_positive_btn)))) {
                box, _ ->
            box.addView(text(activity, activity.getString(R.string.kojiki_rowfilter_info_intro)))
            val lines =
                listOf(
                    Triple(R.drawable.ic_kojiki_rf_norule, Kind.NO_RULE,
                        activity.getString(R.string.kojiki_rowfilter_info_none)),
                    rule(activity, R.drawable.ic_firewall_exclude_on, Kind.EXCLUDE),
                    rule(activity, R.drawable.ic_firewall_bypass_on, Kind.BYPASS),
                    rule(activity, R.drawable.ic_bypass_dns_firewall_on, Kind.BYPASS_DNS),
                    rule(activity, R.drawable.ic_firewall_lockdown_on, Kind.ISOLATE),
                    Triple(R.drawable.ic_firewall_wifi_off, Kind.WIFI,
                        activity.getString(R.string.kojiki_rowfilter_info_wifi)),
                    Triple(R.drawable.ic_firewall_data_off, Kind.DATA,
                        activity.getString(R.string.kojiki_rowfilter_info_data)),
                    Triple(R.drawable.ic_kojiki_roaming_off, Kind.ROAMING,
                        activity.getString(R.string.kojiki_rowfilter_info_roaming)))
            for ((icon, k, desc) in lines) {
                val row =
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPaddingRelative(0, (6 * d).toInt(), 0, (6 * d).toInt())
                    }
                row.addView(
                    ImageView(activity).apply {
                        setImageResource(icon)
                        CustomUi.tintToggle(activity, this, CustomUi.ToggleState.ALLOWED)
                        layoutParams = LinearLayout.LayoutParams((28 * d).toInt(), (28 * d).toInt())
                        setPadding((3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt())
                    })
                row.addView(
                    TextView(activity).apply {
                        this.text = "${label(activity, k)} — $desc"
                        textSize = 14f
                        setTextColor(KojikiDialog.textOf(activity))
                        setPaddingRelative((10 * d).toInt(), 0, 0, 0)
                    })
                box.addView(row)
            }
            box.addView(KojikiDialog.helper(activity, activity.getString(R.string.kojiki_rowfilter_info_footer)))
        }
    }

    private fun rule(activity: Activity, icon: Int, k: Kind) =
        Triple(icon, k, activity.getString(R.string.kojiki_rowfilter_info_rule, label(activity, k)))

    private fun text(activity: Activity, t: CharSequence): TextView =
        TextView(activity).apply {
            text = t
            textSize = 14f
            setTextColor(KojikiDialog.textOf(activity))
            setPaddingRelative(0, 0, 0, (8 * activity.resources.displayMetrics.density).toInt())
        }
}
