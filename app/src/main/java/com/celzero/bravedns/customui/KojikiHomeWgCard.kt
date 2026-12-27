/*
 * Fork (白い熊 考直): the home screen's card for global WireGuard (KojikiWgGlobal).
 */
package com.celzero.bravedns.customui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.service.KojikiWgGlobal
import com.celzero.bravedns.service.KojikiWgTree
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.service.WireguardManager
import com.celzero.bravedns.util.UIUtils
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One box, built in code and hung into the empty host `fhs_kojiki_host` of both home layouts —
 * upstream's cards stay as they are. It holds the switch that turns global WireGuard on and off,
 * the profile in use, a line that says what happens to the traffic right now, "Hold a location ›"
 * and, when nothing gets out, the one-tap "Go direct".
 *
 * The box draws itself (tag [CustomUi.NO_RESTYLE_TAG]): its frame carries the state — thin in the
 * accent while protected or off, thick in the warning colour while blocked or direct. Backgrounds
 * are set before paddings, and paddings as start/end (Feature 32).
 */
object KojikiHomeWgCard {
    private const val POLL_MS = 5000L

    private class Views(
        val box: LinearLayout,
        val switch: MaterialSwitch,
        val icon: android.widget.ImageView,
        val profile: TextView,
        val state: TextView,
        val extra: TextView,
        val pills: LinearLayout
    )

    private class Shown(
        val state: KojikiWgGlobal.State,
        val profile: String,
        val place: String,
        val held: Boolean,
        // picked with "use ›" and not held
        val chosen: Boolean,
        val hasProfile: Boolean,
        val vpn: Boolean,
        val directApps: Int,
        // blocked because the profile does not respond, not because it is off
        val dead: Boolean,
        // the profile a failover moved away from, or ""
        val preferred: String,
        // apps bound to a profile of their own
        val heldApps: Int
    )

    private fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    private fun dimColor(context: Context) =
        if (CustomUi.customThemeActive) CustomUiConfig(context).noteColor
        else UIUtils.fetchColor(context, R.attr.primaryLightColorText)

    private fun warnColor(context: Context) = UIUtils.fetchColor(context, R.attr.accentBad)

    /** Once per view of the home screen: build the box and keep it fresh while the screen shows. */
    fun attach(host: LinearLayout, owner: LifecycleOwner) {
        val context = host.context
        host.removeAllViews()
        val accent = KojikiDialog.accentOf(context)

        val box =
            LinearLayout(context).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                orientation = LinearLayout.VERTICAL
            }
        val head =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
        val icon = icon(context, R.drawable.ic_shield_check, section(context, "section_controls"))
        head.addView(icon)
        head.addView(
            TextView(context).apply {
                text = context.getString(R.string.kojiki_gw_title)
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(accent)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val switch =
            MaterialSwitch(context).apply {
                if (CustomUi.customThemeActive) KojikiPills.switch(this)
            }
        head.addView(switch)
        box.addView(head)

        fun line(size: Float, lines: Int) =
            TextView(context).apply {
                textSize = size
                maxLines = lines
                ellipsize = TextUtils.TruncateAt.END
            }
        val profile = line(15f, 1).apply { setTextColor(KojikiDialog.textOf(context)) }
        val state = line(13f, 2)
        val extra = line(12f, 2).apply { setTextColor(dimColor(context)) }
        box.addView(profile)
        box.addView(state)
        box.addView(extra)
        // rows of pills, one under the other: three pills side by side do not fit the folded screen
        val pills =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(0, dp(context, 4f), 0, 0)
            }
        box.addView(pills)

        host.addView(
            box,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val v = Views(box, switch, icon, profile, state, extra, pills)
        host.tag = v

        owner.lifecycleScope.launch {
            while (isActive) {
                if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) refresh(host, owner)
                delay(POLL_MS)
            }
        }
    }

    /** Read the state off the main thread and paint it. */
    fun refresh(host: LinearLayout, owner: LifecycleOwner) {
        val v = host.tag as? Views ?: return
        val context = host.context
        owner.lifecycleScope.launch {
            val shown =
                withContext(Dispatchers.IO) {
                    val id = KojikiWgGlobal.currentId()
                    val cfg = id?.let { i -> WireguardManager.getAllMappings().firstOrNull { it.id == i } }
                    val own = context.packageName
                    val directApps =
                        try {
                            FirewallManager.getAllApps().count {
                                it.packageName != own && FirewallManager.isAppExcludedFromProxy(it.uid)
                            }
                        } catch (_: Exception) {
                            0
                        }
                    Shown(
                        KojikiWgGlobal.state(),
                        cfg?.name.orEmpty(),
                        if (cfg == null) "" else KojikiWgTree.pathOf(context, cfg.id).lastOrNull().orEmpty(),
                        id != null && KojikiWgGlobal.holdId() == id,
                        KojikiWgGlobal.pickedByHand(),
                        cfg != null,
                        VpnController.hasTunnel(),
                        directApps,
                        KojikiWgGlobal.dead(),
                        KojikiWgGlobal.preferredId()
                            ?.let { i -> WireguardManager.getAllMappings().firstOrNull { it.id == i }?.name }
                            .orEmpty(),
                        try { KojikiWgHeldApps.count() } catch (_: Exception) { 0 })
                }
            paint(host, owner, v, shown)
        }
    }

    private fun paint(host: LinearLayout, owner: LifecycleOwner, v: Views, s: Shown) {
        val context = host.context
        val accent = KojikiDialog.accentOf(context)
        val warn = warnColor(context)
        val alarm = s.state == KojikiWgGlobal.State.BLOCKED || s.state == KojikiWgGlobal.State.DIRECT

        v.box.background =
            GradientDrawable().apply {
                cornerRadius = dp(context, 24f).toFloat()
                setStroke(dp(context, if (alarm) 3f else 1.25f).coerceAtLeast(1), if (alarm) warn else accent)
            }
        v.box.setPaddingRelative(dp(context, 18f), dp(context, 10f), dp(context, 14f), dp(context, 12f))

        v.switch.setOnLongClickListener {
            showHelp(context, context.getString(R.string.kojiki_gw_title), context.getString(R.string.kojiki_gwh_switch))
            true
        }
        v.switch.setOnCheckedChangeListener(null)
        v.switch.isChecked = s.state != KojikiWgGlobal.State.OFF
        v.switch.setOnCheckedChangeListener { _, on ->
            act(host, owner) { if (on) KojikiWgGlobal.turnOn(context, "by hand") else { KojikiWgGlobal.turnOff(context, "by hand"); null } }
        }

        v.profile.visibility = if (s.hasProfile && s.state != KojikiWgGlobal.State.OFF) View.VISIBLE else View.GONE
        v.profile.text =
            buildString {
                if (s.place.isNotEmpty()) append(s.place).append(" · ")
                append(s.profile)
                if (s.held) append(" · ").append(context.getString(R.string.kojiki_gw_held))
                else if (s.chosen) append(" · ").append(context.getString(R.string.kojiki_gw_chosen))
            }

        v.state.setTextColor(if (alarm) warn else dimColor(context))
        val good = section(context, "section_controls")
        v.icon.setColorFilter(if (alarm) warn else if (s.state == KojikiWgGlobal.State.OFF) dimColor(context) else good)
        val stateText =
            if (s.dead) context.getString(R.string.kojiki_gw_state_dead)
            else context.getString(
                when (s.state) {
                    KojikiWgGlobal.State.OFF -> R.string.kojiki_gw_state_off
                    KojikiWgGlobal.State.PROTECTED -> R.string.kojiki_gw_state_protected
                    KojikiWgGlobal.State.DIRECT -> R.string.kojiki_gw_state_direct
                    KojikiWgGlobal.State.BLOCKED ->
                        if (s.hasProfile) R.string.kojiki_gw_state_blocked else R.string.kojiki_gw_state_blocked_none
                })
        // a dot that says it in colour: green while protected, red while blocked or direct
        v.state.text =
            if (s.state == KojikiWgGlobal.State.OFF) stateText
            else
                android.text.SpannableString("● $stateText").apply {
                    setSpan(
                        android.text.style.ForegroundColorSpan(if (alarm) warn else good),
                        0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

        val notes = ArrayList<String>()
        if (!s.vpn) notes.add(context.getString(R.string.kojiki_gw_vpn_off))
        if (s.preferred.isNotEmpty() && s.state == KojikiWgGlobal.State.PROTECTED) {
            notes.add(context.getString(R.string.kojiki_gw_instead_of, s.preferred))
        }
        if (s.directApps > 0 && s.state != KojikiWgGlobal.State.OFF) {
            notes.add(context.getString(R.string.kojiki_gw_direct_apps, s.directApps))
        }
        v.extra.text = notes.joinToString(" · ")
        v.extra.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE

        v.pills.removeAllViews()
        var row: LinearLayout? = null
        fun newRow() {
            row =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPaddingRelative(0, dp(context, 6f), 0, 0)
                }
            v.pills.addView(row)
        }
        fun add(view: View) {
            if (row == null) newRow()
            row?.addView(
                view,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = dp(context, 8f) })
        }
        add(
            pill(context, context.getString(R.string.kojiki_gw_hold), main = false, help = context.getString(R.string.kojiki_gwh_hold), icon = R.drawable.ic_ip_network, iconRole = "section_frame") {
                KojikiWgPicker.show(context, owner, KojikiWgGlobal.holdId()) { id ->
                    act(host, owner) { KojikiWgGlobal.setHold(context, id, "by hand") }
                }
            })
        add(
            pill(
                context,
                if (s.heldApps > 0) context.getString(R.string.kojiki_gw_apps_n, s.heldApps)
                else context.getString(R.string.kojiki_gw_apps),
                main = false, help = context.getString(R.string.kojiki_gwh_apps), icon = R.drawable.ic_app_info, iconRole = "section_reach") {
                KojikiWgHeldApps.show(context, owner) { refresh(host, owner) }
            })
        if (s.state == KojikiWgGlobal.State.BLOCKED || s.state == KojikiWgGlobal.State.DIRECT) newRow()
        when (s.state) {
            KojikiWgGlobal.State.BLOCKED -> {
                if (s.dead) {
                    add(
                        pill(context, context.getString(R.string.kojiki_gw_retry), main = false, help = context.getString(R.string.kojiki_gwh_retry), icon = R.drawable.ic_refresh, iconRole = "section_words") {
                            com.celzero.bravedns.service.KojikiWgGlobalProbe.retryNow()
                            Toast.makeText(context, context.getString(R.string.kojiki_gw_retrying), Toast.LENGTH_SHORT).show()
                        })
                } else if (s.hasProfile) {
                    add(
                        pill(context, context.getString(R.string.kojiki_gw_turn_profile_on), main = false, help = context.getString(R.string.kojiki_gwh_turn_on), icon = R.drawable.ic_tick, iconRole = "section_controls") {
                            act(host, owner) { KojikiWgGlobal.back(context, "by hand") }
                        })
                }
                newRow()
                add(
                    pill(context, context.getString(R.string.kojiki_gw_go_direct), main = true, help = context.getString(R.string.kojiki_gwh_direct), icon = R.drawable.ic_no_network, iconRole = "section_warning") {
                        act(host, owner) { KojikiWgGlobal.goDirect(context, "by hand"); null }
                    })
            }
            KojikiWgGlobal.State.DIRECT ->
                add(
                    pill(context, context.getString(R.string.kojiki_gw_back), main = true, help = context.getString(R.string.kojiki_gwh_back), icon = R.drawable.ic_shield_check, iconRole = "section_controls") {
                        act(host, owner) { KojikiWgGlobal.back(context, "by hand") }
                    })
            else -> {}
        }
    }

    /** Run [what] off the main thread, say why if it could not be done, and paint again. */
    private fun act(host: LinearLayout, owner: LifecycleOwner, what: suspend () -> String?) {
        val context = host.context
        owner.lifecycleScope.launch {
            val err = withContext(Dispatchers.IO) { try { what() } catch (e: Exception) { e.message ?: "error" } }
            if (err == "no-profile") {
                // nothing to choose by itself (the place is unknown): ask which one
                KojikiWgPicker.show(context, owner, null) { id ->
                    if (id != null) {
                        act(host, owner) {
                            KojikiWgGlobal.setHold(context, id, "by hand") ?: KojikiWgGlobal.turnOn(context, "by hand")
                        }
                    }
                }
            } else if (err != null) {
                Toast.makeText(context, errText(context, err), Toast.LENGTH_LONG).show()
            }
            refresh(host, owner)
        }
    }

    private fun errText(context: Context, err: String): String =
        when (err) {
            "simple mode is on" -> context.getString(R.string.kojiki_gw_err_simple)
            "another proxy is on" -> context.getString(R.string.kojiki_gw_err_other_proxy)
            "no such profile" -> context.getString(R.string.kojiki_gw_err_gone)
            "off" -> context.getString(R.string.kojiki_gw_state_off)
            else -> context.getString(R.string.kojiki_gw_err_cannot, KojikiWgGlobal.currentName().ifEmpty { "WireGuard" })
        }

    /** A section colour of the UI page; the accent outside the Custom theme. */
    internal fun section(context: Context, key: String): Int =
        if (CustomUi.customThemeActive) KojikiRoles.color(context, key) else KojikiDialog.accentOf(context)

    /** A card's title icon, in its own colour. */
    internal fun icon(context: Context, res: Int, color: Int): android.widget.ImageView =
        android.widget.ImageView(context).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            setImageDrawable(androidx.appcompat.content.res.AppCompatResources.getDrawable(context, res))
            setColorFilter(color)
            val s = dp(context, 20f)
            layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = dp(context, 8f) }
        }

    /** An outlined pill, never filled: thick frame and bold for the block's main action. */
    internal fun pill(
        context: Context, label: String, main: Boolean, help: String? = null,
        icon: Int = 0, iconRole: String = "", onClick: () -> Unit
    ): TextView =
        TextView(context).apply {
            text = label
            textSize = 13f
            val accent = KojikiDialog.accentOf(context)
            setTextColor(accent)
            if (main) typeface = Typeface.DEFAULT_BOLD
            background =
                GradientDrawable().apply {
                    cornerRadius = dp(context, 100f).toFloat()
                    setStroke(dp(context, if (main) 3f else 1.25f).coerceAtLeast(1), accent)
                }
            setPaddingRelative(dp(context, if (icon != 0) 11f else 14f), dp(context, 6f), dp(context, 14f), dp(context, 6f))
            // the pill's icon, inside at the start, in a colour of its own
            if (icon != 0) {
                androidx.appcompat.content.res.AppCompatResources.getDrawable(context, icon)?.mutate()?.let { d ->
                    d.setTint(section(context, iconRole))
                    val s = dp(context, 16f)
                    d.setBounds(0, 0, s, s)
                    setCompoundDrawablesRelative(d, null, null, null)
                    compoundDrawablePadding = dp(context, 6f)
                    gravity = Gravity.CENTER_VERTICAL
                }
            }
            setOnClickListener { onClick() }
            if (help != null) setOnLongClickListener { showHelp(context, label, help); true }
        }

    /** What a pill does, on a long tap (白い熊, 2026-12-13: every pill explains itself). */
    internal fun showHelp(context: Context, title: String, help: String) {
        KojikiDialog.show(
            context, title.removeSuffix(" ›"),
            listOf(KojikiDialog.Action(context.getString(R.string.kojiki_gw_apps_close)))
        ) { box, _ ->
            box.addView(
                TextView(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    text = help
                    textSize = 15f
                    setLineSpacing(0f, 1.15f)
                    setTextColor(KojikiDialog.textOf(context))
                })
        }
    }
}
