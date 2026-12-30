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

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.celzero.bravedns.R
import com.celzero.bravedns.databinding.FragmentConfigureBinding
import com.celzero.bravedns.ui.activity.KojikiUiActivity

/**
 * Fork (白い熊 考直): the Configure tab (2026-12-30) — three framed groups, each under a heading
 * with its icon, every row with an icon of its own colour, a bold title and a dim-gold line of
 * explanation, tight enough for all rows to fit one screen. Apps and Logs are not repeated here:
 * the bottom bar has them. Statistics and About, which the bar gave up for them, are.
 *
 * Built in code in the place of upstream's list, whose cards stay in the (hidden) tree: a tap here
 * is a tap on upstream's card, so where a row leads stays upstream's decision.
 */
object KojikiConfigureLook {

    private class Row(val icon: Int, val role: String, val title: String, val desc: Int, val open: () -> Unit)

    fun apply(fragment: Fragment, b: FragmentConfigureBinding) {
        val scroll = b.root as? NestedScrollView ?: return
        val theirs = scroll.getChildAt(0) as? ViewGroup ?: return
        val c = scroll.context
        fun s(id: Int) = c.getString(id).replaceFirstChar(Char::titlecase)
        fun go(destination: Int) {
            try {
                fragment.findNavController().navigate(
                    destination, null,
                    NavOptions.Builder().setPopUpTo(R.id.homeScreenFragment, false).build())
            } catch (_: Exception) {
            }
        }

        val page = KojikiLook.column(c)
        val side = KojikiLook.dp(c, 10f)
        page.setPaddingRelative(side, KojikiLook.dp(c, 4f), side, KojikiLook.dp(c, 16f))

        // our own page first (白い熊, 2026-12-30), under the app's shield
        group(
            page, c.getString(R.string.app_name), R.drawable.ic_launcher_foreground, "section_base",
            listOf(
                Row(R.drawable.ic_appearance, "section_frame", c.getString(R.string.kojiki_ui_title),
                    R.string.kojiki_cfg_ui_desc) {
                    c.startActivity(Intent(c, KojikiUiActivity::class.java))
                }))
        group(
            page, s(R.string.fs_configure_category_protection), R.drawable.ic_dns_firewall, "section_controls",
            listOf(
                Row(R.drawable.dns_home_screen, "section_words", s(R.string.dns_mode_info_title),
                    R.string.dns_mode_info_explanation_new) { b.fsDnsCard.performClick() },
                Row(R.drawable.ic_dns_firewall, "section_warning", s(R.string.firewall_mode_info_title),
                    R.string.firewall_mode_info_explanation_new) { b.fsFirewallCard.performClick() },
                Row(R.drawable.ic_proxy, "section_controls", s(R.string.cd_custom_dns_proxy_name_default),
                    R.string.fs_configure_proxy_desc) { b.fsProxyCard.performClick() },
                Row(R.drawable.ic_anti_dpi, "section_reach", s(R.string.anti_censorship_title),
                    R.string.anti_censorship_desc) { b.fsAntiCensorshipCard.performClick() }))
        group(
            page, c.getString(R.string.kojiki_cfg_activity), R.drawable.ic_logs, "section_words",
            listOf(
                Row(R.drawable.ic_statistics, "section_reach", s(R.string.title_statistics),
                    R.string.kojiki_cfg_stats_desc) { go(R.id.summaryStatisticsFragment) }))
        val system =
            mutableListOf(
                Row(R.drawable.ic_network_tunnel, "section_frame", s(R.string.lbl_network),
                    R.string.fs_configure_network_desc) { b.fsNetworkCard.performClick() },
                Row(R.drawable.ic_settings, "section_base", s(R.string.title_settings),
                    R.string.fs_configure_others_desc) { b.fsOthersCard.performClick() })
        if (b.fsAdvancedCard.visibility == View.VISIBLE) {
            system += Row(R.drawable.ic_advanced_settings, "section_controls", s(R.string.lbl_advanced),
                R.string.fs_configure_advanced_desc) { b.fsAdvancedCard.performClick() }
        }
        system += Row(R.drawable.ic_about, "section_words", s(R.string.title_about),
            R.string.kojiki_cfg_about_desc) { go(R.id.aboutFragment) }
        group(page, s(R.string.fs_configure_category_system), R.drawable.ic_settings, "section_base", system)

        // a scroll view holds one child: ours takes the place, theirs lives on below it, unseen
        scroll.removeView(theirs)
        theirs.visibility = View.GONE
        page.addView(theirs)
        scroll.addView(
            page,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun group(page: LinearLayout, title: String, icon: Int, role: String, rows: List<Row>) {
        val c = page.context
        val heading = KojikiLook.heading(c, title, icon, role).apply { textSize = 17f }
        val place = KojikiLook.wide(top = KojikiLook.dp(c, if (page.childCount == 0) 2f else 10f))
        if (icon == R.drawable.ic_launcher_foreground) {
            // a launcher foreground is drawn with a wide empty margin: larger, and moved out by it
            KojikiLook.startIcon(heading, icon, role, 34, gap = 1f)
            heading.setPaddingRelative(0, 0, 0, 0)
            place.marginStart = -KojikiLook.dp(c, 6f)
        }
        page.addView(heading, place)
        val box =
            KojikiLook.column(c).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                background =
                    GradientDrawable().apply {
                        cornerRadius = KojikiLook.dp(c, 12f).toFloat()
                        if (CustomUi.customThemeActive) setColor(KojikiRoles.color(c, "card_ground"))
                        setStroke(KojikiLook.dp(c, 1.25f), KojikiLook.lineColor(c))
                    }
                val edge = KojikiLook.dp(c, 2f)
                setPaddingRelative(edge, edge, edge, edge)
            }
        rows.forEachIndexed { i, r ->
            if (i > 0) {
                box.addView(
                    KojikiLook.divider(c),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, KojikiLook.dp(c, 1f))
                        .apply { marginStart = KojikiLook.dp(c, 10f); marginEnd = KojikiLook.dp(c, 10f) })
            }
            box.addView(row(c, r), KojikiLook.wide())
        }
        page.addView(box, KojikiLook.wide())
    }

    private fun row(c: android.content.Context, r: Row): View {
        val line = KojikiLook.line(c)
        val ripple = TypedValue()
        if (c.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
            line.setBackgroundResource(ripple.resourceId)
        }
        val h = KojikiLook.dp(c, 10f)
        val v = KojikiLook.dp(c, 6f)
        line.setPaddingRelative(h, v, h, v)
        line.addView(
            android.widget.ImageView(c).apply {
                setImageDrawable(KojikiPills.icon(c, r.icon, r.role, 26))
            },
            LinearLayout.LayoutParams(KojikiLook.dp(c, 26f), KojikiLook.dp(c, 26f))
                .apply { marginEnd = KojikiLook.dp(c, 12f) })
        val texts = KojikiLook.column(c)
        texts.addView(KojikiLook.text(c, r.title, 17f, KojikiDialog.textOf(c), bold = true))
        texts.addView(
            KojikiLook.text(c, c.getString(r.desc), 13f, KojikiLook.note(c)),
            KojikiLook.wide(top = KojikiLook.dp(c, 2f)))
        line.addView(texts, KojikiLook.wide(weight = 1f))
        line.addView(
            TextView(c).apply {
                text = "›"
                textSize = 22f
                includeFontPadding = false
                gravity = Gravity.CENTER
                setTextColor(KojikiDialog.accentOf(c))
            },
            KojikiLook.wrap().apply { marginStart = KojikiLook.dp(c, 8f) })
        line.contentDescription = r.title
        line.setOnClickListener { r.open() }
        return line
    }
}
