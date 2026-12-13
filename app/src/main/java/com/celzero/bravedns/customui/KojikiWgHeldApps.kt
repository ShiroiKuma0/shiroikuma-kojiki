/*
 * Fork (白い熊 考直): "Apps on hold" — the apps bound to a WireGuard profile of their own.
 */
package com.celzero.bravedns.customui

import android.app.Dialog
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.service.KojikiWgApps
import com.celzero.bravedns.service.ProxyManager
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.service.WireguardManager
import com.celzero.bravedns.util.UIUtils
import com.celzero.bravedns.util.Utilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A hold for some apps only is the binding that exists already (Feature 34): such an app uses
 * its own profile first and the global one when that fails. This is the same bindings, seen from
 * the home screen: every app bound to a profile, one row per binding, "Release" to unbind, and
 * "Add ›" — pick apps, pick a profile; the profile is turned on if it is off, and
 * KojikiWgGlobal.release leaves a profile on while an app is bound to it.
 */
object KojikiWgHeldApps {
    private class Row(val packageName: String, val label: String, val proxyId: String, val profile: String, val on: Boolean, val lockdown: Boolean)

    private fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    private fun dimColor(context: Context) =
        if (CustomUi.customThemeActive) CustomUiConfig(context).noteColor
        else UIUtils.fetchColor(context, R.attr.primaryLightColorText)

    /** How many apps (uids) are bound to a WireGuard profile. */
    suspend fun count(): Int =
        ProxyManager.getAllSelectedApps().filter { it.proxyId.startsWith(ProxyManager.ID_WG_BASE) }.map { it.uid }.distinct().size

    private suspend fun rows(): List<Row> {
        val profiles = WireguardManager.getAllMappings().associateBy { ProxyManager.ID_WG_BASE + it.id }
        return ProxyManager.getAllSelectedApps()
            .filter { it.proxyId.startsWith(ProxyManager.ID_WG_BASE) }
            // one row per app and profile: packages that share a uid are bound together
            .groupBy { it.uid to it.proxyId }
            .mapNotNull { (key, list) ->
                val p = profiles[key.second] ?: return@mapNotNull null
                val pkg = list.map { it.packageName }.sorted().first()
                val label = FirewallManager.getAppInfoByPackage(pkg)?.appName?.takeIf { it.isNotBlank() } ?: pkg
                Row(pkg, label, key.second, p.name, p.isActive, p.isLockdown)
            }
            .sortedWith(compareBy({ it.label.lowercase() }, { it.profile }))
    }

    fun show(context: Context, owner: LifecycleOwner, onChange: () -> Unit) {
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var dialog: Dialog? = null

        fun load() {
            owner.lifecycleScope.launch {
                val rows = withContext(Dispatchers.IO) { rows() }
                list.removeAllViews()
                if (rows.isEmpty()) {
                    list.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_gw_apps_none)))
                }
                for (r in rows) {
                    val row =
                        LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPaddingRelative(0, dp(context, 8f), 0, dp(context, 8f))
                        }
                    val icon = ImageView(context).apply { tag = CustomUi.NO_RESTYLE_TAG }
                    row.addView(icon, LinearLayout.LayoutParams(dp(context, 28f), dp(context, 28f)).apply { marginEnd = dp(context, 12f) })
                    owner.lifecycleScope.launch {
                        val d = withContext(Dispatchers.IO) { Utilities.getIcon(context, r.packageName, r.label) }
                        icon.setImageDrawable(d ?: Utilities.getDefaultIcon(context))
                    }
                    val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                    texts.addView(
                        TextView(context).apply {
                            tag = CustomUi.NO_RESTYLE_TAG
                            text = r.label
                            textSize = 15f
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            setTextColor(KojikiDialog.textOf(context))
                        })
                    texts.addView(
                        TextView(context).apply {
                            tag = CustomUi.NO_RESTYLE_TAG
                            textSize = 12f
                            maxLines = 2
                            setTextColor(dimColor(context))
                            text =
                                context.getString(
                                    when {
                                        r.on -> R.string.kojiki_gw_apps_row_on
                                        r.lockdown -> R.string.kojiki_gw_apps_row_off_blocked
                                        else -> R.string.kojiki_gw_apps_row_off
                                    },
                                    r.profile)
                        })
                    row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(
                        KojikiHomeWgCard.pill(context, context.getString(R.string.kojiki_gw_apps_release), main = false, help = context.getString(R.string.kojiki_gwh_release), icon = R.drawable.ic_block, iconRole = "section_warning") {
                            owner.lifecycleScope.launch {
                                withContext(Dispatchers.IO) {
                                    KojikiWgApps.setBound(context, r.proxyId, r.profile, r.packageName, false, "apps on hold")
                                }
                                onChange()
                                load()
                            }
                        })
                    list.addView(row)
                }
            }
        }

        fun add() {
            KojikiWgAppRows.showPicker(
                context,
                context.getString(R.string.kojiki_gw_apps_add_title),
                context.getString(R.string.kojiki_gw_apps_add_help),
                "",
                emptySet()
            ) { packages ->
                if (packages.isEmpty()) return@showPicker
                KojikiWgPicker.show(
                    context, owner, null,
                    title = context.getString(R.string.kojiki_gw_apps_profile_title),
                    help = context.getString(R.string.kojiki_gw_apps_profile_help),
                    noneRow = false
                ) { id ->
                    if (id == null) return@show
                    owner.lifecycleScope.launch {
                        val refused =
                            withContext(Dispatchers.IO) {
                                val cfg = WireguardManager.getConfigFilesById(id) ?: return@withContext -1
                                if (!cfg.isActive && VpnController.hasTunnel() && WireguardManager.canEnableProxy() &&
                                    WireguardManager.isValidConfig(id) && WireguardManager.canEnableProxy(id)
                                ) {
                                    WireguardManager.enableConfig(cfg)
                                }
                                var no = 0
                                for (pkg in packages) {
                                    val res = KojikiWgApps.setBound(context, ProxyManager.ID_WG_BASE + id, cfg.name, pkg, true, "apps on hold")
                                    if (res != KojikiWgApps.Result.ON) no++
                                }
                                no
                            }
                        if (refused != 0) {
                            Toast.makeText(context, context.getString(R.string.kojiki_gw_apps_refused), Toast.LENGTH_LONG).show()
                        }
                        onChange()
                        load()
                    }
                }
            }
        }

        dialog =
            KojikiDialog.show(
                context,
                context.getString(R.string.kojiki_gw_apps),
                listOf(
                    KojikiDialog.Action(context.getString(R.string.kojiki_gw_apps_add), leading = true) { add() },
                    KojikiDialog.Action(context.getString(R.string.kojiki_gw_apps_close))),
                maxContentFraction = 0.7f
            ) { box, _ ->
                box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_gw_apps_help)))
                box.addView(list)
            }
        load()
    }
}
