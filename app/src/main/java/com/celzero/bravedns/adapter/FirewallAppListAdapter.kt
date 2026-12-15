/*
 * Copyright 2021 RethinkDNS and its authors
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
package com.celzero.bravedns.adapter

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.celzero.bravedns.customui.CustomUi
import com.celzero.bravedns.customui.KojikiAppGroups
import com.celzero.bravedns.customui.KojikiAppNotes
import com.celzero.bravedns.customui.KojikiAppSort
import com.celzero.bravedns.customui.KojikiFirewallHelp
import com.celzero.bravedns.customui.KojikiFrozenApps
import com.celzero.bravedns.customui.KojikiSharedUid
import com.celzero.bravedns.customui.KojikiToggleBadge
import com.celzero.bravedns.database.AppInfo
import com.celzero.bravedns.database.EventSource
import com.celzero.bravedns.database.EventType
import com.celzero.bravedns.database.Severity
import com.celzero.bravedns.databinding.ListItemFirewallAppBinding
import com.celzero.bravedns.service.EventLogger
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.service.KojikiRoaming
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.service.FirewallManager.updateFirewallStatus
import com.celzero.bravedns.service.ProxyManager
import com.celzero.bravedns.service.ProxyManager.ID_NONE
import com.celzero.bravedns.ui.activity.AppInfoActivity
import com.celzero.bravedns.ui.activity.AppInfoActivity.Companion.INTENT_PACKAGE_NAME
import com.celzero.bravedns.ui.activity.AppInfoActivity.Companion.INTENT_UID
import com.celzero.bravedns.ui.activity.AppListActivity
import com.celzero.bravedns.util.Utilities
import com.celzero.bravedns.util.Utilities.getIcon
import com.simplecityapps.recyclerview_fastscroll.views.FastScrollRecyclerView.SectionedAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import com.celzero.bravedns.database.AppInfoRepository.Companion.NO_PACKAGE_PREFIX

class FirewallAppListAdapter(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val eventLogger: EventLogger
) : PagingDataAdapter<AppInfo, FirewallAppListAdapter.AppListViewHolder>(DIFF_CALLBACK), SectionedAdapter {

    private val packageManager: PackageManager = context.packageManager
    // private val systemAppColor: Int by lazy { UIUtils.fetchColor(context, R.attr.textColorAccentBad) }
    // private val userAppColor: Int by lazy { UIUtils.fetchColor(context, R.attr.primaryTextColor) }

    companion object {
        private const val ALPHA_FULL = 1f
        private const val ALPHA_DISABLED = 0.38f

        private val DIFF_CALLBACK =
            object : DiffUtil.ItemCallback<AppInfo>() {
                override fun areItemsTheSame(
                    newConnection: AppInfo,
                    oldConnection: AppInfo
                ): Boolean {
                    return oldConnection.uid == newConnection.uid &&
                            oldConnection.packageName == newConnection.packageName
                }

                override fun areContentsTheSame(
                    oldConnection: AppInfo,
                    newConnection: AppInfo
                ): Boolean {
                    return oldConnection == newConnection
                }
            }

        private val rethinkUid = android.os.Process.myUid()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppListViewHolder {
        val itemBinding =
            ListItemFirewallAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppListViewHolder(itemBinding)
    }

    override fun onBindViewHolder(holder: AppListViewHolder, position: Int) {
        val appInfo: AppInfo = getItem(position) ?: return
        holder.update(appInfo)
    }

    inner class AppListViewHolder(private val b: ListItemFirewallAppBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun update(appInfo: AppInfo) {
            displayDetails(appInfo)
            setupClickListeners(appInfo)
        }

        private fun displayDetails(appInfo: AppInfo) {
            io {
                val appStatus = FirewallManager.appStatus(appInfo.uid)
                val connStatus = FirewallManager.connectionStatus(appInfo.uid)
                // Fork (白い熊 考直): how many packages share this row's uid — the row marker.
                val shared = KojikiSharedUid.count(appInfo.uid)
                uiCtx {
                    // setting the appname with different color for system and user apps
                    // causes conflict with the firewall status like blocked and isolated
                    // so removing the color change for now
                    /* if (appInfo.isSystemApp) {
                        b.firewallAppLabelTv.setTextColor(systemAppColor)
                    } else {
                        b.firewallAppLabelTv.setTextColor(userAppColor)
                    } */
                    b.firewallAppLabelTv.text = appInfo.appName
                    /*b.firewallAppInfo.text = if (appInfo.packageName.startsWith(NO_PACKAGE_PREFIX)) {
                        context.getString(R.string.app_id_uid_only, appInfo.uid)
                    } else {
                        context.getString(R.string.app_id_package, appInfo.uid, appInfo.packageName)
                    }*/
                    b.firewallAppToggleOther.text = getFirewallText(appStatus, connStatus)
                    displayIcon(
                        getIcon(context, appInfo.packageName, appInfo.appName), b.firewallAppIconIv)
                    // Fork (白い熊 考直): apply the Custom-theme row styling here (reliable at bind time —
                    // the runtime tree-walk races with this async bind) and type-aware (user vs system
                    // app name colour). No-op unless the Custom theme is active.
                    CustomUi.applyFirewallRow(context, b, appInfo.isSystemApp)
                    // Fork (白い熊 考直): the label line is composed *after* the theme pass, since it
                    // derives the package id's colour from the label's final (themed) colour.
                    displayLabel(appInfo, shared)
                    // Fork (白い熊 考直): the per-app note glyph + the group-membership pills.
                    bindNote(appInfo)
                    bindGroups(appInfo)
                    // set the alpha based on internet permission
                    if (appInfo.hasInternetPermission(packageManager)) {
                        b.firewallAppLabelTv.alpha = ALPHA_FULL
                        b.firewallAppIconIv.alpha = ALPHA_FULL
                    } else {
                        b.firewallAppLabelTv.alpha = ALPHA_DISABLED
                        b.firewallAppIconIv.alpha = ALPHA_DISABLED
                    }
                    b.firewallAppToggleWifi.visibility = View.VISIBLE
                    b.firewallAppToggleMobileData.visibility = View.VISIBLE
                    // Fork (白い熊 考直): a hidden / frozen app is dimmed like one without
                    // internet permission — it cannot reach the network until it is woken.
                    if (KojikiFrozenApps.stateOf(appInfo.packageName) != null) {
                        b.firewallAppLabelTv.alpha = ALPHA_DISABLED
                        b.firewallAppIconIv.alpha = ALPHA_DISABLED
                    }
                    // strike through the app name if the app is tombstoned
                    if (appInfo.tombstoneTs > 0) {
                        b.firewallAppLabelTv.paint.isStrikeThruText = true
                        b.firewallAppLabelTv.alpha = ALPHA_DISABLED
                        b.firewallAppIconIv.alpha = ALPHA_DISABLED
                    } else {
                        b.firewallAppLabelTv.paint.isStrikeThruText = false
                    }
                    if (appInfo.uid == rethinkUid) {
                        // do not show the wi-fi and mobile data icons for RethinkDNS
                        b.firewallAppToggleWifi.visibility = View.GONE
                        b.firewallAppToggleMobileData.visibility = View.GONE
                        b.firewallAppToggleRoaming.visibility = View.GONE
                        b.firewallAppRules.visibility = View.GONE
                    } else {
                        b.firewallAppRules.visibility = View.VISIBLE
                        // show the wi-fi and mobile data icons for other apps
                        b.firewallAppToggleWifi.visibility = View.VISIBLE
                        b.firewallAppToggleMobileData.visibility = View.VISIBLE
                        b.firewallAppToggleRoaming.visibility = View.VISIBLE
                        displayConnectionStatus(appStatus, connStatus)
                        displayRoaming(appInfo)
                        bindRules(appInfo, appStatus)
                    }
                    displayDataUsage(appInfo)
                }
            }
        }

        /**
         * Fork (白い熊 考直): the one-tap rule icons above the toggles — Exclude, Bypass Universal,
         * Bypass DNS & Firewall, Isolate. The lit one is the row's current rule; a tap sets that
         * rule, a tap on the lit one returns the app to None. Same glyphs as the bulk toolbar and the
         * toggle badges; same code path as the app screen (status + ALLOW on the row's own toggles).
         */
        private fun bindRules(appInfo: AppInfo, status: FirewallManager.FirewallStatus) {
            val rules =
                listOf(
                    Triple(
                        b.firewallAppRuleExclude,
                        FirewallManager.FirewallStatus.EXCLUDE,
                        R.drawable.ic_firewall_exclude_on to R.drawable.ic_firewall_exclude_off),
                    Triple(
                        b.firewallAppRuleBypass,
                        FirewallManager.FirewallStatus.BYPASS_UNIVERSAL,
                        R.drawable.ic_firewall_bypass_on to R.drawable.ic_firewall_bypass_off),
                    Triple(
                        b.firewallAppRuleBypassDns,
                        FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL,
                        R.drawable.ic_bypass_dns_firewall_on to R.drawable.ic_bypass_dns_firewall_off),
                    Triple(
                        b.firewallAppRuleIsolate,
                        FirewallManager.FirewallStatus.ISOLATE,
                        R.drawable.ic_firewall_lockdown_on to R.drawable.ic_firewall_lockdown_off))
            for ((v, rule, res) in rules) {
                val lit = status == rule
                v.setImageResource(if (lit) res.first else res.second)
                // lit = the "allowed" colour of the Custom theme, unlit = the same, dimmed by the
                // _off drawable's own alpha; never filled
                CustomUi.tintToggle(context, v, CustomUi.ToggleState.ALLOWED)
                v.isSelected = lit
                v.setOnClickListener {
                    enableAfterDelay(TimeUnit.SECONDS.toMillis(1L), v)
                    io { setRule(appInfo, rule) }
                }
                val help =
                    when (rule) {
                        FirewallManager.FirewallStatus.EXCLUDE ->
                            KojikiFirewallHelp.Rule.EXCLUDE
                        FirewallManager.FirewallStatus.BYPASS_UNIVERSAL ->
                            KojikiFirewallHelp.Rule.BYPASS_UNIVERSAL
                        FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL ->
                            KojikiFirewallHelp.Rule.BYPASS_DNS_FIREWALL
                        else -> KojikiFirewallHelp.Rule.ISOLATE
                    }
                v.setOnLongClickListener {
                    KojikiFirewallHelp.show(context, help)
                    true
                }
            }
        }

        /** Set [rule] on the row's uid, or None when it already is [rule]. */
        private suspend fun setRule(appInfo: AppInfo, rule: FirewallManager.FirewallStatus) {
            val current = FirewallManager.appStatus(appInfo.uid)
            val target =
                if (current == rule) FirewallManager.FirewallStatus.NONE else rule
            if (rule == FirewallManager.FirewallStatus.EXCLUDE) {
                if (VpnController.isVpnLockdown()) {
                    uiCtx {
                        Utilities.showToastUiCentered(
                            context,
                            context.getString(R.string.hsf_exclude_error),
                            Toast.LENGTH_SHORT)
                    }
                    return
                }
                if (FirewallManager.isUnknownPackage(appInfo.uid) && current == rule) {
                    uiCtx {
                        Utilities.showToastUiCentered(
                            context,
                            context.getString(R.string.exclude_no_package_err_toast),
                            Toast.LENGTH_LONG)
                    }
                    return
                }
            }
            val names = FirewallManager.getAppNamesByUid(appInfo.uid)
            if (names.count() > 1) {
                // a rule binds to the uid: say so before it moves every package of it
                uiCtx {
                    KojikiSharedUid.confirm(
                        context,
                        appInfo.appName,
                        appInfo.uid,
                        names,
                        context.getString(ruleLabel(rule))) {
                        io { applyRule(appInfo, target) }
                    }
                }
                return
            }
            applyRule(appInfo, target)
        }

        private suspend fun applyRule(appInfo: AppInfo, target: FirewallManager.FirewallStatus) {
            // a bypass, Exclude or Isolate stores the row's own toggles as allowed, as the app
            // screen does — a block stored next to a bypass would still win (appBlocked first)
            updateFirewallStatus(appInfo.uid, target, FirewallManager.ConnectionStatus.ALLOW)
            logEvent(
                "UID: ${appInfo.uid}, App: ${appInfo.appName}, one-tap rule: $target")
        }

        private fun ruleLabel(rule: FirewallManager.FirewallStatus): Int =
            when (rule) {
                FirewallManager.FirewallStatus.EXCLUDE -> R.string.ada_app_exclude
                FirewallManager.FirewallStatus.BYPASS_UNIVERSAL -> R.string.ada_app_bypass_univ
                FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL ->
                    R.string.ada_app_bypass_dns_firewall
                else -> R.string.ada_app_isolate
            }

        private fun displayDataUsage(appInfo: AppInfo) {
            val u = Utilities.humanReadableByteCount(appInfo.uploadBytes, true)
            val uploadBytes = context.getString(R.string.symbol_upload, u)
            val d = Utilities.humanReadableByteCount(appInfo.downloadBytes, true)
            val downloadBytes = context.getString(R.string.symbol_download, d)
            b.firewallAppDataUsage.text =
                context.getString(R.string.two_argument, uploadBytes, downloadBytes)
        }

        /**
         * Fork (白い熊 考直): the label line = app name + the proxy key + the package id. Composed by
         * [CustomUi.applyFirewallLabel], which owns the id's style (settable on the 白い熊 考直 UI
         * page). Must run after [CustomUi.applyFirewallRow] — the id's size and colour fall back to
         * the label's own.
         */
        private fun displayLabel(appInfo: AppInfo, shared: Int) {
            val key = if (isProxied(appInfo)) context.getString(R.string.symbol_key) else ""
            // Fork (白い熊 考直): the uid leads the id line. It is the number every adb command,
            // connection log and firewall rule speaks in, and it is the *only* identifier the
            // synthetic "no_package_<uid>" rows have — their package name is a placeholder, so they
            // print the uid alone rather than the empty line they used to.
            val pkg = if (Utilities.isNonApp(appInfo.packageName)) "" else appInfo.packageName
            val uid = appInfo.uid.toString()
            val base =
                if (pkg.isEmpty()) uid
                else context.getString(R.string.kojiki_app_id_line, uid, pkg)
            // Fork (白い熊 考直): a uid shared by several packages is one firewall principal, not
            // several — the "×N" marker says so on the line that carries the uid, so the row stops
            // implying a per-app decision the model cannot make. See [KojikiSharedUid].
            // Fork (白い熊 考直): "· hidden" / "· suspended" / "· disabled" for an app frozen by
            // 白い熊 応用管理, whose row (and rules) now stay put while it sleeps.
            val id =
                TextUtils.concat(
                    base,
                    KojikiSharedUid.marker(context, shared),
                    KojikiFrozenApps.marker(context, appInfo.packageName))
            CustomUi.applyFirewallLabel(
                context,
                b.firewallAppLabelTv,
                b.firewallAppIdTv,
                appInfo.appName,
                key,
                id,
                appInfo.isSystemApp)
        }

        /**
         * Fork (白い熊 考直): the per-app note affordance at the end of the label line — the note
         * glyph when this app has a note, a dim "+" when it does not. Tap opens the view/edit dialog
         * (saving a blank note deletes it); long-press opens the help page. Synthetic
         * "no_package_<uid>" rows have no package to key a note on, so they carry no glyph.
         */
        private fun bindNote(appInfo: AppInfo) {
            // Synthetic "no_package_<uid>" rows (root, SYSTEM, unattributable uids) get notes and
            // groups too — they are exactly the rows that most need a "do not block" annotation.
            // Their key is a uid in package clothing, so it is device-local; Export/Import carries it
            // but flags it on the way in (KojikiExport.markImportedNonApp).
            b.firewallAppNotePill.visibility = View.VISIBLE
            val hasNote =
                KojikiAppNotes.bindRow(
                    context,
                    b.firewallAppNotePill,
                    b.firewallAppNoteIv,
                    b.firewallAppNoteTv,
                    appInfo)
            // With a note the pill wraps its content, so it grows leftward for as much of the note's
            // first line as fits — the label carries the line's only weight and therefore gives up
            // the space, ellipsizing. Empty, the pill is fixed to exactly the group "+" pill's width
            // and the label's weight pushes it out to the right edge, so the two add controls align.
            val pillLp = b.firewallAppNotePill.layoutParams as LinearLayout.LayoutParams
            val addWidth =
                (KojikiAppGroups.ADD_PILL_WIDTH_DP * context.resources.displayMetrics.density).toInt()
            val wantedPill = if (hasNote) ViewGroup.LayoutParams.WRAP_CONTENT else addWidth
            if (pillLp.width != wantedPill) {
                pillLp.width = wantedPill
                b.firewallAppNotePill.layoutParams = pillLp
            }
            b.firewallAppNotePill.setOnClickListener {
                KojikiAppNotes.showNoteDialog(context, appInfo) { bindNote(appInfo) }
            }
            // long-press = the help page, as on the four rule icons beside it; the note itself is
            // read on the pill and in the dialog a tap opens (bindRow set a platform tooltip)
            androidx.appcompat.widget.TooltipCompat.setTooltipText(b.firewallAppNotePill, null)
            b.firewallAppNotePill.setOnLongClickListener {
                KojikiFirewallHelp.show(context, KojikiFirewallHelp.Rule.NOTE)
                true
            }
        }

        /**
         * Fork (白い熊 考直): the group (profile) line at the bottom of the row — 応用管理's format: a
         * filled pill per group the app belongs to, then a trailing "+" pill. Tapping a pill filters
         * the whole list to that group (which also aims the bulk-rule toolbar at it, since the
         * toolbar acts on the current filter); long-pressing one drops this app from that group. The
         * "+" opens the membership checklist, and long-pressing it manages the group list itself.
         */
        private fun bindGroups(appInfo: AppInfo) {
            val row = b.firewallAppGroupsLl
            row.removeAllViews()
            val pkg = appInfo.packageName
            b.firewallAppGroupsSv.visibility = View.VISIBLE
            for (group in KojikiAppGroups.groupsOf(context, pkg)) {
                val pill = KojikiAppGroups.pill(context, group)
                pill.setOnClickListener { filterByGroup(group) }
                pill.setOnLongClickListener {
                    KojikiAppGroups.removeFrom(context, group, pkg)
                    bindGroups(appInfo)
                    Utilities.showToastUiCentered(
                        context,
                        context.getString(R.string.kojiki_group_removed, appInfo.appName, group),
                        Toast.LENGTH_SHORT)
                    true
                }
                row.addView(pill)
            }
            val add =
                KojikiAppGroups.pill(
                    context, context.getString(R.string.kojiki_group_add_pill), add = true)
            add.setOnClickListener {
                KojikiAppGroups.showMembershipDialog(context, pkg, appInfo.appName) {
                    refreshGroupPills()
                }
            }
            add.setOnLongClickListener {
                KojikiAppGroups.showManageDialog(context) { refreshGroupPills() }
                true
            }
            row.addView(add)
        }

        /** Filter the whole app list down to one group — the row-level shortcut for what the filter
         *  sheet's group chips do. */
        private fun filterByGroup(group: String) {
            val f = AppListActivity.filters.value ?: AppListActivity.Filters().loadSort(context)
            f.setGroups(context, setOf(group))
            AppListActivity.filters.postValue(f)
        }

        /** Whether the app is routed through a proxy — drives the key symbol on the label. */
        private fun isProxied(appInfo: AppInfo): Boolean {
            if (appInfo.isProxyExcluded) return false

            val proxy = ProxyManager.getProxyIdForApp(appInfo.uid)
            return proxy.isNotEmpty() && !(proxy.size == 1 && proxy[0] == ID_NONE)
        }

        private fun getFirewallText(
            aStat: FirewallManager.FirewallStatus,
            cStat: FirewallManager.ConnectionStatus
        ): String {
            // Fork (白い熊 考直): a bypass with one network blocked says both
            if (KojikiToggleBadge.isBypass(aStat) && cStat != FirewallManager.ConnectionStatus.ALLOW) {
                return getFirewallText(aStat, FirewallManager.ConnectionStatus.ALLOW) + " · " +
                    getFirewallText(FirewallManager.FirewallStatus.NONE, cStat)
            }
            return when (aStat) {
                FirewallManager.FirewallStatus.NONE ->
                    when (cStat) {
                        FirewallManager.ConnectionStatus.ALLOW ->
                            context.getString(R.string.firewall_status_allow)
                        FirewallManager.ConnectionStatus.METERED ->
                            context.getString(R.string.firewall_status_block_metered)
                        FirewallManager.ConnectionStatus.UNMETERED ->
                            context.getString(R.string.firewall_status_block_unmetered)
                        FirewallManager.ConnectionStatus.BOTH ->
                            context.getString(R.string.firewall_status_blocked)
                    }
                FirewallManager.FirewallStatus.EXCLUDE ->
                    context.getString(R.string.firewall_status_excluded)
                FirewallManager.FirewallStatus.ISOLATE ->
                    context.getString(R.string.firewall_status_isolate)
                FirewallManager.FirewallStatus.BYPASS_UNIVERSAL ->
                    context.getString(R.string.firewall_status_whitelisted)
                FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL ->
                    context.getString(R.string.firewall_status_bypass_dns_firewall)
            }
        }

        private fun displayConnectionStatus(
            firewallStatus: FirewallManager.FirewallStatus,
            connStatus: FirewallManager.ConnectionStatus
        ) {
            // Fork (白い熊 考直): a bypassed app's toggles are allowed, not greyed — drawn lit with
            // the bypass's badge. The drawable tints its own layers, so no view filter goes over it.
            if (KojikiToggleBadge.isBadged(firewallStatus)) {
                // ... unless the app's own toggle blocks that network: a bypass does not lift it,
                // so that side is drawn struck, like any blocked app's.
                if (KojikiToggleBadge.wifiOff(firewallStatus, connStatus)) {
                    showWifiDisabled()
                    CustomUi.tintToggle(context, b.firewallAppToggleWifi, CustomUi.ToggleState.DENIED)
                } else {
                    b.firewallAppToggleWifi.setImageDrawable(
                        KojikiToggleBadge.wifi(context, firewallStatus))
                    b.firewallAppToggleWifi.clearColorFilter()
                }
                if (KojikiToggleBadge.dataOff(firewallStatus, connStatus)) {
                    showMobileDataDisabled()
                    CustomUi.tintToggle(
                        context, b.firewallAppToggleMobileData, CustomUi.ToggleState.DENIED)
                } else {
                    b.firewallAppToggleMobileData.setImageDrawable(
                        KojikiToggleBadge.data(context, firewallStatus))
                    b.firewallAppToggleMobileData.clearColorFilter()
                }
                return
            }
            when (firewallStatus) {
                FirewallManager.FirewallStatus.NONE -> {
                    when (connStatus) {
                        FirewallManager.ConnectionStatus.ALLOW -> {
                            showWifiEnabled()
                            showMobileDataEnabled()
                        }
                        FirewallManager.ConnectionStatus.UNMETERED -> {
                            showWifiDisabled()
                            showMobileDataEnabled()
                        }
                        FirewallManager.ConnectionStatus.METERED -> {
                            showWifiEnabled()
                            showMobileDataDisabled()
                        }
                        FirewallManager.ConnectionStatus.BOTH -> {
                            showWifiDisabled()
                            showMobileDataDisabled()
                        }
                    }
                }
                FirewallManager.FirewallStatus.EXCLUDE -> {
                    showMobileDataUnused()
                    showWifiUnused()
                }
                FirewallManager.FirewallStatus.BYPASS_UNIVERSAL -> {
                    showMobileDataUnused()
                    showWifiUnused()
                }
                FirewallManager.FirewallStatus.ISOLATE -> {
                    showMobileDataUnused()
                    showWifiUnused()
                }
                FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL -> {
                    showMobileDataUnused()
                    showWifiUnused()
                }
            }
            // Fork (白い熊 考直): colour the toggle icons by state under the Custom theme — recycle-safe
            // (state is known here) and per-state (allowed / blocked / excluded / bypass-dns / bypass-univ).
            CustomUi.tintToggle(context, b.firewallAppToggleWifi, wifiToggleState(firewallStatus, connStatus))
            CustomUi.tintToggle(context, b.firewallAppToggleMobileData, dataToggleState(firewallStatus, connStatus))
        }

        /**
         * Fork (白い熊 考直): the Roaming toggle — lit or struck through, the same under every
         * firewall status, since it is the one rule no status lifts (KojikiRoaming). The drawable
         * tints itself, so no view filter goes over it.
         */
        private fun displayRoaming(appInfo: AppInfo) {
            b.firewallAppToggleRoaming.setImageDrawable(
                KojikiToggleBadge.roaming(
                    context,
                    KojikiRoaming.dataBlocked(appInfo.connectionStatus) ||
                        KojikiRoaming.isBlocked(context, appInfo.packageName)))
            b.firewallAppToggleRoaming.clearColorFilter()
            // struck because mobile data is: dimmed, to tell it from a roaming toggle set off
            b.firewallAppToggleRoaming.alpha =
                if (KojikiRoaming.dataBlocked(appInfo.connectionStatus)) 0.45f else 1f
        }

        private suspend fun toggleRoaming(appInfo: AppInfo) {
            // a rule binds to the uid, so every package of it moves together
            val pkgs = FirewallManager.getPackageNamesByUid(appInfo.uid).ifEmpty {
                listOf(appInfo.packageName)
            }
            val block = !KojikiRoaming.isBlocked(context, appInfo.packageName)
            KojikiRoaming.setBlocked(context, pkgs + appInfo.packageName, block)
            if (block && KojikiRoaming.onRoamingData) {
                VpnController.closeConnectionsIfNeeded(appInfo.uid, "roaming-blocked")
            }
            logEvent("UID: ${appInfo.uid}, App: ${appInfo.appName}, roaming blocked: $block")
            uiCtx {
                // the store is not the paged table, so nothing re-renders the rows for us — and
                // a shared uid has other rows on screen
                if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
            }
        }

        private fun wifiToggleState(
            fs: FirewallManager.FirewallStatus, cs: FirewallManager.ConnectionStatus
        ) = when (fs) {
            FirewallManager.FirewallStatus.NONE ->
                if (cs == FirewallManager.ConnectionStatus.UNMETERED || cs == FirewallManager.ConnectionStatus.BOTH)
                    CustomUi.ToggleState.DENIED else CustomUi.ToggleState.ALLOWED
            FirewallManager.FirewallStatus.EXCLUDE -> CustomUi.ToggleState.EXCLUDED
            FirewallManager.FirewallStatus.BYPASS_UNIVERSAL -> CustomUi.ToggleState.BYPASS_UNIV
            FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL -> CustomUi.ToggleState.BYPASS_DNS
            FirewallManager.FirewallStatus.ISOLATE -> CustomUi.ToggleState.NEUTRAL
            else -> CustomUi.ToggleState.ALLOWED
        }

        private fun dataToggleState(
            fs: FirewallManager.FirewallStatus, cs: FirewallManager.ConnectionStatus
        ) = when (fs) {
            FirewallManager.FirewallStatus.NONE ->
                if (cs == FirewallManager.ConnectionStatus.METERED || cs == FirewallManager.ConnectionStatus.BOTH)
                    CustomUi.ToggleState.DENIED else CustomUi.ToggleState.ALLOWED
            FirewallManager.FirewallStatus.EXCLUDE -> CustomUi.ToggleState.EXCLUDED
            FirewallManager.FirewallStatus.BYPASS_UNIVERSAL -> CustomUi.ToggleState.BYPASS_UNIV
            FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL -> CustomUi.ToggleState.BYPASS_DNS
            FirewallManager.FirewallStatus.ISOLATE -> CustomUi.ToggleState.NEUTRAL
            else -> CustomUi.ToggleState.ALLOWED
        }

        private fun showMobileDataDisabled() {
            b.firewallAppToggleMobileData.setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.ic_firewall_data_off))
        }

        private fun showMobileDataEnabled() {
            b.firewallAppToggleMobileData.setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.ic_firewall_data_on))
        }

        private fun showWifiDisabled() {
            b.firewallAppToggleWifi.setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.ic_firewall_wifi_off))
        }

        private fun showWifiEnabled() {
            b.firewallAppToggleWifi.setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.ic_firewall_wifi_on))
        }

        private fun showMobileDataUnused() {
            b.firewallAppToggleMobileData.setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.ic_firewall_data_on_grey))
        }

        private fun showWifiUnused() {
            b.firewallAppToggleWifi.setImageDrawable(
                ContextCompat.getDrawable(context, R.drawable.ic_firewall_wifi_on_grey))
        }

        private fun displayIcon(drawable: Drawable?, mIconImageView: ImageView) {
            val target = drawable ?: Utilities.getDefaultIcon(context) ?: return
            val current = mIconImageView.drawable?.constantState
            if (current != null && current == target.constantState) return
            mIconImageView.setImageDrawable(target)
        }

        private fun setupClickListeners(appInfo: AppInfo) {

            b.firewallAppTextLl.setOnClickListener {
                enableAfterDelay(TimeUnit.SECONDS.toMillis(1L), b.firewallAppTextLl)
                openAppDetailActivity(appInfo.uid, appInfo.packageName)
            }

            b.firewallAppIconIv.setOnClickListener {
                enableAfterDelay(TimeUnit.SECONDS.toMillis(1L), b.firewallAppIconIv)
                openAppDetailActivity(appInfo.uid, appInfo.packageName)
            }

            b.firewallAppDetailsLl.setOnClickListener {
                enableAfterDelay(TimeUnit.SECONDS.toMillis(1L), b.firewallAppIconIv)
                openAppDetailActivity(appInfo.uid, appInfo.packageName)
            }

            // long-press on a toggle = the help page, as on the rule icons above them
            for ((v, help) in
                listOf(
                    b.firewallAppToggleWifi to KojikiFirewallHelp.Rule.WIFI,
                    b.firewallAppToggleMobileData to KojikiFirewallHelp.Rule.DATA,
                    b.firewallAppToggleRoaming to KojikiFirewallHelp.Rule.ROAMING)) {
                v.setOnLongClickListener {
                    KojikiFirewallHelp.show(context, help)
                    true
                }
            }

            b.firewallAppToggleWifi.setOnClickListener {
                enableAfterDelay(TimeUnit.SECONDS.toMillis(1L), b.firewallAppToggleWifi)
                io {
                    val appNames = FirewallManager.getAppNamesByUid(appInfo.uid)
                    val connStatus = FirewallManager.connectionStatus(appInfo.uid)
                    uiCtx {
                        if (appNames.count() > 1) {
                            showDialog(appNames, appInfo, isWifi = true, connStatus)
                            return@uiCtx
                        }
                        ioCtx { toggleWifi(appInfo, connStatus) }
                    }
                }
            }

            b.firewallAppToggleRoaming.setOnClickListener {
                if (KojikiRoaming.dataBlocked(appInfo.connectionStatus)) {
                    Utilities.showToastUiCentered(
                        context,
                        context.getString(R.string.kojiki_roaming_needs_data),
                        android.widget.Toast.LENGTH_SHORT)
                    return@setOnClickListener
                }
                enableAfterDelay(TimeUnit.SECONDS.toMillis(1L), b.firewallAppToggleRoaming)
                io {
                    val appNames = FirewallManager.getAppNamesByUid(appInfo.uid)
                    uiCtx {
                        if (appNames.count() > 1) {
                            KojikiSharedUid.confirm(
                                context,
                                appInfo.appName,
                                appInfo.uid,
                                appNames,
                                context.getString(R.string.lbl_proceed)) {
                                io { toggleRoaming(appInfo) }
                            }
                            return@uiCtx
                        }
                        ioCtx { toggleRoaming(appInfo) }
                    }
                }
            }

            b.firewallAppToggleMobileData.setOnClickListener {
                enableAfterDelay(TimeUnit.SECONDS.toMillis(1L), b.firewallAppToggleMobileData)
                io {
                    val appNames = FirewallManager.getAppNamesByUid(appInfo.uid)
                    val connStatus = FirewallManager.connectionStatus(appInfo.uid)
                    uiCtx {
                        if (appNames.count() > 1) {
                            showDialog(appNames, appInfo, isWifi = false, connStatus)
                            return@uiCtx
                        }
                        ioCtx { toggleMobileData(appInfo, connStatus) }
                    }
                }
            }
        }

        private suspend fun toggleMobileData(
            appInfo: AppInfo,
            connStatus: FirewallManager.ConnectionStatus
        ) {
            if (appInfo.packageName == context.packageName) {
                return
            }
            // Fork (白い熊 考直): a bypass survives the toggle (KojikiToggleBadge.keptStatus)
            val kept = KojikiToggleBadge.keptStatus(FirewallManager.appStatus(appInfo.uid))
            when (connStatus) {
                FirewallManager.ConnectionStatus.METERED -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.ALLOW)
                }
                FirewallManager.ConnectionStatus.UNMETERED -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.BOTH)
                }
                FirewallManager.ConnectionStatus.BOTH -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.UNMETERED)
                }
                FirewallManager.ConnectionStatus.ALLOW -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.METERED)
                }
            }
            logEvent("UID: ${appInfo.uid}, App: ${appInfo.appName}, New FW status: ${FirewallManager.connectionStatus(appInfo.uid)}")
        }

        private suspend fun toggleWifi(
            appInfo: AppInfo,
            connStatus: FirewallManager.ConnectionStatus
        ) {
            // Fork (白い熊 考直): a bypass survives the toggle (KojikiToggleBadge.keptStatus)
            val kept = KojikiToggleBadge.keptStatus(FirewallManager.appStatus(appInfo.uid))
            when (connStatus) {
                FirewallManager.ConnectionStatus.METERED -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.BOTH)
                }
                FirewallManager.ConnectionStatus.UNMETERED -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.ALLOW)
                }
                FirewallManager.ConnectionStatus.BOTH -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.METERED)
                }
                FirewallManager.ConnectionStatus.ALLOW -> {
                    updateFirewallStatus(
                        appInfo.uid,
                        kept,
                        FirewallManager.ConnectionStatus.UNMETERED)
                }
            }
            logEvent("UID: ${appInfo.uid}, App: ${appInfo.appName}, New FW status: ${FirewallManager.connectionStatus(appInfo.uid)}")
        }

        private fun openAppDetailActivity(uid: Int, packageName: String) {
            val intent = Intent(context, AppInfoActivity::class.java)
            intent.putExtra(INTENT_UID, uid)
            intent.putExtra(INTENT_PACKAGE_NAME, packageName)
            context.startActivity(intent)
        }

        /**
         * The uid this toggle would rule holds more than one package, so say so before applying it.
         *
         * Fork (白い熊 考直): upstream's version is a Material alert whose title carries the count and
         * whose body is a bare `setItems` list — borderless under the Custom theme (Feature 6d), and
         * silent on *why* one tap moves eleven apps. [KojikiSharedUid.confirm] states the mechanism
         * and offers the way out (rule the destinations), in the fork's own bordered dialog.
         */
        private fun showDialog(
            packageList: List<String>,
            appInfo: AppInfo,
            isWifi: Boolean,
            connStatus: FirewallManager.ConnectionStatus
        ) {
            KojikiSharedUid.confirm(
                context,
                appInfo.appName,
                appInfo.uid,
                packageList,
                context.getString(R.string.lbl_proceed)) {
                io {
                    if (isWifi) toggleWifi(appInfo, connStatus)
                    else toggleMobileData(appInfo, connStatus)
                }
            }
        }
    }

    /**
     * Fork (白い熊 考直): re-render every visible row's group pills. A group rename/delete, or adding
     * an app to a group, changes rows other than the one that was tapped — so the whole visible range
     * is rebound rather than just the calling holder.
     */
    fun refreshGroupPills() {
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
    }

    private fun enableAfterDelay(delay: Long, vararg views: View) {
        for (v in views) v.isEnabled = false

        Utilities.delay(delay, lifecycleOwner.lifecycleScope) {
            for (v in views) v.isEnabled = true
        }
    }

    private fun logEvent(details: String) {
        eventLogger.log(EventType.FW_RULE_MODIFIED, Severity.LOW, "App list, rule change", EventSource.UI, false, details)
    }

    private suspend fun uiCtx(f: suspend () -> Unit) {
        val owner = context as? LifecycleOwner ?: return

        withContext(Dispatchers.Main.immediate) {
            if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                return@withContext
            }

            f()
        }
    }

    private fun io(f: suspend () -> Unit) {
        lifecycleOwner.lifecycleScope.launch { withContext(Dispatchers.IO) { f() } }
    }

    private suspend fun ioCtx(f: suspend () -> Unit) {
        withContext(Dispatchers.IO) { f() }
    }

    override fun getSectionName(position: Int): String {
        // Check if position is valid to prevent IndexOutOfBoundsException
        if (position !in 0..<itemCount) {
            return ""
        }
        
        val appInfo = getItem(position) ?: return ""

        // Fork (白い熊 考直): the fast-scroll bubble has to speak the same language as the list's
        // order — an "A" while the list runs by uid tells the thumb nothing about where it is.
        return when (KojikiAppSort.sortBy(context)) {
            KojikiAppSort.By.NAME -> appInfo.appName.take(1)
            KojikiAppSort.By.PACKAGE -> appInfo.packageName.take(1)
            KojikiAppSort.By.UID -> appInfo.uid.toString()
            KojikiAppSort.By.DATA ->
                Utilities.humanReadableByteCount(
                    appInfo.uploadBytes + appInfo.downloadBytes, true)
        }
    }
}
