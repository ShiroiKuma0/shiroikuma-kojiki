/*
 * Fork (白い熊 考直): colour and explanations for upstream's cards on the home screen.
 */
package com.celzero.bravedns.customui

import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import com.celzero.bravedns.R

/**
 * Upstream's home layout is not edited for this. Each card gets
 *  - a small icon in a section colour, drawn in the card's **overlay** at its top end corner —
 *    the theme pass tints a TextView's compound drawables in the label colour, so an icon set
 *    there would lose its own; an overlay is not touched. From +098 the icon stands at the card's top start corner,
 *    22 dp, and the card's content is moved aside by start padding added once;
 *  - a long tap that opens a dialog saying what the card shows and what a tap does (白い熊,
 *    2026-12-13), as the pills of the fork's own cards do.
 */
object KojikiHomeLook {
    private class Card(val id: Int, val icon: Int, val role: String, val title: Int, val help: Int)

    private val cards =
        listOf(
            Card(R.id.fhs_card_dns_ll, R.drawable.ic_split_dns, "section_frame", R.string.kojiki_home_dns, R.string.kojiki_homeh_dns),
            Card(R.id.fhs_throughput_ll, 0, "", R.string.kojiki_home_rate, R.string.kojiki_homeh_rate),
            Card(R.id.fhs_card_firewall_rules_card, R.drawable.ic_firewall_shield, "section_reach", R.string.kojiki_home_rules, R.string.kojiki_homeh_rules),
            Card(R.id.fhs_card_logs_ll, R.drawable.ic_logs, "section_words", R.string.kojiki_home_logs, R.string.kojiki_homeh_logs),
            Card(R.id.fhs_card_proxy_ll, R.drawable.ic_wireguard_icon, "section_controls", R.string.kojiki_home_wg, R.string.kojiki_homeh_wg),
            Card(R.id.fhs_card_apps_cv, R.drawable.ic_app_info, "section_base", R.string.kojiki_home_apps, R.string.kojiki_homeh_apps),
            Card(R.id.fhs_card_snoop_ll, 0, "", R.string.kojiki_home_snoop, R.string.kojiki_homeh_snoop))

    fun apply(root: View) {
        val context = root.context
        val d = context.resources.displayMetrics.density
        val size = (22 * d).toInt()
        val margin = (12 * d).toInt()
        val shift = (28 * d).toInt()
        for (c in cards) {
            val v = root.findViewById<View>(c.id) ?: continue
            v.setOnLongClickListener {
                KojikiHomeWgCard.showHelp(context, context.getString(c.title), context.getString(c.help))
                true
            }
            if (c.icon == 0 || !CustomUi.customThemeActive) continue
            // once per view: the content moves aside by the icon's column
            if (v.getTag(R.id.kojiki_home_icon) != null) continue
            v.setTag(R.id.kojiki_home_icon, true)
            // a card view ignores its own padding: its one child takes it
            val inner = if (v is androidx.cardview.widget.CardView) (v as ViewGroup).getChildAt(0) ?: v else v
            inner.setPaddingRelative(inner.paddingStart + shift, inner.paddingTop, inner.paddingEnd, inner.paddingBottom)
            val icon: Drawable = AppCompatResources.getDrawable(context, c.icon)?.mutate() ?: continue
            icon.setTint(KojikiRoles.color(context, c.role))
            fun place() {
                val rtl = v.layoutDirection == View.LAYOUT_DIRECTION_RTL
                val left = if (rtl) v.width - margin - size else margin
                val top = (14 * d).toInt()
                icon.setBounds(left, top, left + size, top + size)
            }
            v.overlay.add(icon)
            v.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
            place()
        }
    }
}
