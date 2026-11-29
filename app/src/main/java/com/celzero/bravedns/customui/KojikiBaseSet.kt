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

import android.graphics.Typeface
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.database.AppInfo
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.service.FirewallManager.ConnectionStatus
import com.celzero.bravedns.service.FirewallManager.FirewallStatus
import com.celzero.bravedns.service.KojikiPendingFw
import com.celzero.bravedns.util.Utilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fork (白い熊 考直): the base rules of a new phone (白い熊, 2026-11-29). A fresh install blocks
 * everything — the Universal defaults block a locked device, any app not in use, a bypassed DNS,
 * newly installed apps and port 80 — so the few system parts a phone needs must be let through,
 * or push, downloads, updates and location stop the moment the screen locks.
 *
 * The list was agreed with 白い熊 from the export of a Samsung Galaxy (543 rows). Rules are per
 * uid, so one entry sets every package sharing its uid ("android" = all of uid 1000). An entry
 * that is not installed yet is parked by package name ([KojikiPendingFw]) and lands on install.
 * A stronger rule 白い熊 set by hand (Exclude, Isolate, Bypass DNS & Firewall) is never replaced,
 * and nothing outside the list is touched. A few entries (白い熊 Jami, Android Auto, …) are set
 * to Exclude: their peer-to-peer or local traffic stays outside the tunnel.
 *
 * 2026-11-29: the export of the Huawei (334 rows) added Huawei's own counterparts of the Google
 * parts (HMS Core, its services framework, its location service, its cloud), the phone uid, the
 * media server, Android Auto and the apps that hold a connection in the background.
 */
object KojikiBaseSet {

    /** [packages]: the first one installed is the entry (AOSP and Google builds name some differently). */
    private class Entry(
        val packages: List<String>,
        val name: String,
        val bypass: Boolean,
        @StringRes val why: Int,
        val parkable: Boolean = false,
        /** Exclude (outside the tunnel) instead of Bypass Universal / Allow. */
        val exclude: Boolean = false
    )

    private val ENTRIES =
        listOf(
            Entry(listOf("com.google.android.gms"), "Google Play services", true, R.string.kojiki_base_why_gms),
            Entry(listOf("com.google.android.gsf"), "Google Services Framework", true, R.string.kojiki_base_why_gsf),
            Entry(
                // the last two: a phone whose stack runs inside uid 1000 (Huawei) still has uid 1073
                listOf(
                    "com.google.android.networkstack", "com.android.networkstack",
                    "com.google.android.networkstack.permissionconfig",
                    "com.android.networkstack.permissionconfig"),
                "Network stack", true, R.string.kojiki_base_why_networkstack),
            Entry(listOf("com.android.providers.downloads"), "Download manager", true, R.string.kojiki_base_why_downloads),
            Entry(listOf("com.android.vending"), "Google Play Store", true, R.string.kojiki_base_why_vending),
            Entry(
                listOf("com.google.android.rkpdapp", "com.android.rkpdapp"),
                "Remote key provisioning", true, R.string.kojiki_base_why_rkpd),
            Entry(listOf("no_package_1021"), "GPS", true, R.string.kojiki_base_why_gps),
            Entry(listOf("com.qualcomm.location"), "Qualcomm location", true, R.string.kojiki_base_why_gps),
            Entry(
                listOf("com.google.android.captiveportallogin", "com.android.captiveportallogin"),
                "Captive portal login", true, R.string.kojiki_base_why_captive),
            Entry(listOf("android"), "Android system (uid 1000)", true, R.string.kojiki_base_why_system),
            Entry(listOf("com.android.phone"), "Phone (uid 1001)", true, R.string.kojiki_base_why_phone),
            Entry(listOf("no_package_1013"), "Media server", true, R.string.kojiki_base_why_media),
            // Huawei's counterparts of the Google parts above
            Entry(listOf("com.huawei.hwid"), "HMS Core", true, R.string.kojiki_base_why_hms),
            Entry(listOf("com.huawei.android.hsf"), "Huawei Services Framework", true, R.string.kojiki_base_why_hsf),
            Entry(listOf("com.huawei.lbs"), "Huawei location services", true, R.string.kojiki_base_why_hwlbs),
            Entry(listOf("com.huawei.hicloud"), "Huawei Cloud", true, R.string.kojiki_base_why_hicloud),
            Entry(
                listOf("com.microsoft.windowsintune.companyportal"),
                "Intune Company Portal", true, R.string.kojiki_base_why_intune, parkable = true),
            Entry(
                listOf("prod.com.pingidentity.pingid"),
                "PingID", false, R.string.kojiki_base_why_pingid, parkable = true),
            Entry(listOf("shiroikuma.kako"), "白い熊 火狐", false, R.string.kojiki_base_why_browser, parkable = true),
            // 白い熊, 2026-11-29: "not in use" refused its VirusTotal lookup while it was on screen
            Entry(
                listOf("shiroikuma.oyokanri"),
                "白い熊 応用管理", true, R.string.kojiki_base_why_oyokanri, parkable = true),
            // 白い熊, 2026-11-29: apps that hold a connection in the background are by definition
            // "not in use" — on a Slave the update to 0.5.8+054 cut Termux's ssh tunnel for 3 h
            Entry(listOf("com.termux"), "Termux", true, R.string.kojiki_base_why_termux, parkable = true),
            Entry(
                listOf("shiroikuma.jiyusagyoban"),
                "白い熊 自由作業盤", true, R.string.kojiki_base_why_jiyusagyoban, parkable = true),
            Entry(
                listOf("shiroikuma.jami"),
                "白い熊 Jami", false, R.string.kojiki_base_why_jami, parkable = true, exclude = true),
            Entry(
                listOf("shiroikuma.rindenwa"),
                "白い熊 輪電話", false, R.string.kojiki_base_why_rindenwa, parkable = true, exclude = true),
            Entry(
                listOf("shiroikuma.arcanechat"),
                "白い熊 ArcaneChat", false, R.string.kojiki_base_why_arcanechat, parkable = true, exclude = true),
            Entry(
                listOf("shiroikuma.simplex"),
                "白い熊 SimpleX", true, R.string.kojiki_base_why_simplex, parkable = true),
            Entry(
                listOf("shiroikuma.fairemail"),
                "白い熊 FairEmail", true, R.string.kojiki_base_why_fairemail, parkable = true),
            Entry(
                listOf("org.kde.kdeconnect_tp"),
                "KDE Connect", false, R.string.kojiki_base_why_kdeconnect, parkable = true, exclude = true),
            Entry(
                listOf("com.google.android.projection.gearhead"),
                "Android Auto", false, R.string.kojiki_base_why_auto, parkable = true, exclude = true),
        )

    private enum class State { SET, APPLY, PARK, ABSENT, KEPT }

    private class Plan(val entry: Entry, val app: AppInfo?, val state: State)

    private fun wanted(e: Entry) =
        when {
            e.exclude -> FirewallStatus.EXCLUDE
            e.bypass -> FirewallStatus.BYPASS_UNIVERSAL
            else -> FirewallStatus.NONE
        }

    @StringRes
    private fun ruleLabel(e: Entry) =
        when {
            e.exclude -> R.string.kojiki_base_rule_exclude
            e.bypass -> R.string.kojiki_base_rule_bypass
            else -> R.string.kojiki_base_rule_allow
        }

    private suspend fun plan(): List<Plan> =
        ENTRIES.map { e ->
            var app: AppInfo? = null
            for (p in e.packages) {
                app = FirewallManager.getAppInfoByPackage(p)
                if (app != null) break
            }
            val state =
                if (app == null) {
                    if (e.parkable) State.PARK else State.ABSENT
                } else {
                    val fw = app.firewallStatus
                    val allowed = app.connectionStatus == ConnectionStatus.ALLOW.id
                    when {
                        // an Exclude entry: set when excluded; only Isolate / Bypass DNS & Firewall
                        // are rules of 白い熊's own that it leaves alone
                        e.exclude && fw == FirewallStatus.EXCLUDE.id -> State.SET
                        e.exclude && fw != FirewallStatus.ISOLATE.id &&
                            fw != FirewallStatus.BYPASS_DNS_FIREWALL.id -> State.APPLY
                        fw == FirewallStatus.EXCLUDE.id || fw == FirewallStatus.ISOLATE.id ||
                            fw == FirewallStatus.BYPASS_DNS_FIREWALL.id -> State.KEPT
                        // a plain "Allow" entry never takes a bypass away
                        fw == FirewallStatus.BYPASS_UNIVERSAL.id && allowed -> State.SET
                        fw == wanted(e).id && allowed -> State.SET
                        else -> State.APPLY
                    }
                }
            Plan(e, app, state)
        }

    fun show(activity: AppCompatActivity) {
        activity.lifecycleScope.launch {
            val plans = withContext(Dispatchers.IO) { plan() }
            if (activity.isFinishing || activity.isDestroyed) return@launch
            dialog(activity, plans)
        }
    }

    private fun dialog(activity: AppCompatActivity, plans: List<Plan>) {
        val d = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val text = KojikiDialog.textOf(activity)
        val dim = CustomUiConfig(activity).noteColor
        val todo = plans.count { it.state == State.APPLY || it.state == State.PARK }
        KojikiDialog.show(
            activity,
            activity.getString(R.string.kojiki_base_title),
            listOf(
                KojikiDialog.Action(activity.getString(R.string.lbl_cancel), leading = true),
                KojikiDialog.Action(activity.getString(R.string.kojiki_base_apply), main = true) {
                    if (todo > 0) apply(activity, plans)
                }),
            maxContentFraction = 0.72f
        ) { box, _ ->
            box.addView(TextView(activity).apply {
                this.text = activity.getString(R.string.kojiki_base_intro)
                setTextColor(dim)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPaddingRelative(0, 0, 0, dp(8))
            })
            for (p in plans) {
                val rule = activity.getString(ruleLabel(p.entry))
                val state =
                    activity.getString(
                        when (p.state) {
                            State.SET -> R.string.kojiki_base_state_set
                            State.APPLY -> R.string.kojiki_base_state_apply
                            State.PARK -> R.string.kojiki_base_state_park
                            State.ABSENT -> R.string.kojiki_base_state_absent
                            State.KEPT -> R.string.kojiki_base_state_kept
                        })
                val block = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPaddingRelative(0, dp(5), 0, dp(5))
                    alpha = if (p.state == State.ABSENT) 0.5f else 1f
                }
                block.addView(TextView(activity).apply {
                    this.text = (p.app?.appName?.takeIf { it.isNotBlank() } ?: p.entry.name) + "  —  " + rule
                    setTextColor(text)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                block.addView(TextView(activity).apply {
                    this.text = (p.app?.packageName ?: p.entry.packages.first()) + "  ·  " + state
                    setTextColor(text)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.MONOSPACE
                })
                block.addView(TextView(activity).apply {
                    this.text = activity.getString(p.entry.why)
                    setTextColor(dim)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                })
                box.addView(block, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    private fun apply(activity: AppCompatActivity, plans: List<Plan>) {
        val app = activity.applicationContext
        activity.lifecycleScope.launch {
            var set = 0
            var parked = 0
            withContext(Dispatchers.IO) {
                for (p in plans) {
                    when (p.state) {
                        State.APPLY -> {
                            val info = p.app ?: continue
                            FirewallManager.updateFirewallStatus(info.uid, wanted(p.entry), ConnectionStatus.ALLOW)
                            set++
                        }
                        State.PARK -> {
                            KojikiPendingFw.put(
                                app, p.entry.packages.first(), wanted(p.entry).id, ConnectionStatus.ALLOW.id,
                                screenOffAllowed = false, backgroundAllowed = false, isProxyExcluded = false)
                            parked++
                        }
                        else -> Unit
                    }
                }
            }
            Utilities.showToastUiCentered(
                app, app.getString(R.string.kojiki_base_done, set, parked), Toast.LENGTH_LONG)
        }
    }
}
