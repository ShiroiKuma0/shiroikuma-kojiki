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

import android.content.res.ColorStateList
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import com.celzero.bravedns.R
import com.google.android.flexbox.AlignItems
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * Fork (白い熊 考直): the head of a WireGuard card and of the WireGuard page (2026-12-30), arranged
 * out of upstream's own views at run time — the layouts and every id stay for the adapters.
 *
 * Card, line 1: flag · name in bold · small badges (IPv4, IPv6, lock …) · the switch, on the same
 * right edge as the switches of the apps below. Line 2: the state with a dot in the colour of the
 * card's frame · since · traffic. The number in brackets and the "2 apps" line are gone: the head
 * of the app list says how many are on.
 */
object KojikiWgCard {

    fun arrange(card: MaterialCardView, title: View) {
        if (!CustomUi.customThemeActive) return
        val holder = title as? ViewGroup ?: return
        val c = card.context
        val d = { v: Float -> KojikiLook.dp(c, v) }
        fun <T : View> v(id: Int): T? = card.findViewById(id)
        val flag = v<TextView>(R.id.interface_flag_text) ?: return
        val name = v<TextView>(R.id.interface_name_text) ?: return
        val chips = v<ChipGroup>(R.id.protocol_info_chip_group) ?: return
        val toggle = v<View>(R.id.interface_switch) ?: v<View>(R.id.one_wg_check) ?: return
        val status = v<TextView>(R.id.interface_status) ?: return
        val active = v<RelativeLayout>(R.id.interface_active_layout) ?: return
        val uptime = v<TextView>(R.id.interface_active_uptime) ?: return
        val traffic = v<TextView>(R.id.interface_active_rx_tx) ?: return
        val count = v<TextView>(R.id.interface_apps_count) ?: return
        val number = v<View>(R.id.interface_id_text)
        val marks = v<TextView>(R.id.chip_properties)

        for (x in listOfNotNull(flag, name, toggle, status, uptime, traffic, count)) {
            x.setPaddingRelative(0, 0, 0, 0)
        }
        for (x in listOfNotNull(flag, name, chips, toggle, status, active, count, number, marks)) KojikiLook.free(x)
        holder.removeAllViews()
        holder.setPaddingRelative(d(13f), d(7f), d(13f), d(2f))
        val column = KojikiLook.column(c)

        val first = KojikiLook.line(c)
        first.addView(flag, KojikiLook.wrap().apply { marginEnd = d(8f) })
        flag.minWidth = 0
        flag.textSize = 22f
        name.setTag(R.id.kojiki_text_level, KojikiTextLevel.TITLE)
        first.addView(name, KojikiLook.wide(weight = 1f))
        chips.setPaddingRelative(0, 0, 0, 0)
        chips.chipSpacingVertical = 0
        chips.chipSpacingHorizontal = d(4f)
        first.addView(chips, KojikiLook.wrap().apply { marginStart = d(6f) })
        // upstream writes the profile's marks (lock, mobile only, network name) into a chip as
        // emoji; a chip cannot draw a glyph in their place, a text can
        val badge =
            KojikiLook.text(c, "", 14f, KojikiDialog.accentOf(c)).apply {
                visibility = View.GONE
                KojikiGlyphs.watch(this)
            }
        first.addView(badge, KojikiLook.wrap().apply { marginStart = d(6f) })
        first.addView(toggle, KojikiLook.wrap().apply { marginStart = d(8f) })
        column.addView(first, KojikiLook.wide())
        marks?.let { m ->
            fun mirror() {
                val t = m.text.toString().trim()
                if (badge.text.toString() == t) return
                badge.text = t
                badge.visibility = if (t.isEmpty()) View.GONE else View.VISIBLE
                KojikiGlyphs.explainOnLongTap(badge)
            }
            onText(m) { mirror() }
            mirror()
        }

        val second = KojikiLook.flow(c).apply { tag = null; alignItems = AlignItems.CENTER }
        fun item(v: View) =
            second.addView(
                v,
                FlexboxLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = d(12f); topMargin = d(2f) })
        item(status)
        item(active)
        uptime.layoutParams =
            RelativeLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        traffic.layoutParams =
            RelativeLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply {
                    addRule(RelativeLayout.END_OF, uptime.id)
                    marginStart = d(12f)
                }
        KojikiGlyphs.watch(traffic)
        column.addView(second, KojikiLook.wide())
        // the dot has the colour of the card's frame, which says the same thing
        fun dot() {
            val color = card.strokeColorStateList?.defaultColor ?: return
            val icon = KojikiPills.icon(c, R.drawable.ic_kojiki_g_dot, "glyph_live", 14) ?: return
            icon.setTint(color)
            status.setCompoundDrawablesRelative(icon, null, null, null)
            status.compoundDrawablePadding = d(4f)
        }
        onText(status) { status.post { dot() } }
        status.post { dot() }

        // "2 apps" goes, "Routing remaining apps" of a catch-all profile has no other place
        val rest = FrameLayout(c)
        rest.addView(count)
        val catchAll = setOf(c.getString(R.string.routing_remaining_apps), c.getString(R.string.one_wg_apps_added))
        fun told() { rest.visibility = if (count.text.toString() in catchAll) View.VISIBLE else View.GONE }
        onText(count) { told() }
        told()
        column.addView(rest, KojikiLook.wide(top = d(2f)))

        val unseen = FrameLayout(c).apply { visibility = View.GONE }
        listOfNotNull(number, marks).forEach { unseen.addView(it) }
        column.addView(unseen, LinearLayout.LayoutParams(0, 0))
        holder.addView(
            column,
            RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        for (i in 0 until chips.childCount) (chips.getChildAt(i) as? Chip)?.let { badge(it) }
    }

    private fun onText(v: TextView, then: () -> Unit) {
        v.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) = Unit
                override fun afterTextChanged(s: Editable?) = then()
            })
    }

    /** A chip that only says something: low, thinly framed, never filled. */
    private fun badge(chip: Chip) {
        val c = chip.context
        val ink = KojikiDialog.accentOf(c)
        chip.tag = CustomUi.NO_RESTYLE_TAG
        chip.alpha = 1f
        chip.isCheckable = false
        chip.isClickable = false
        chip.setEnsureMinTouchTargetSize(false)
        chip.chipMinHeight = KojikiLook.dp(c, 20f).toFloat()
        chip.chipBackgroundColor = ColorStateList.valueOf(KojikiRoles.color(c, "background"))
        chip.chipStrokeColor = ColorStateList.valueOf(KojikiLook.lineColor(c))
        chip.chipStrokeWidth = KojikiLook.dp(c, 1f).toFloat()
        chip.isCheckedIconVisible = false
        chip.chipStartPadding = 0f
        chip.chipEndPadding = 0f
        chip.textStartPadding = KojikiLook.dp(c, 6f).toFloat()
        chip.textEndPadding = KojikiLook.dp(c, 6f).toFloat()
        chip.setPaddingRelative(0, 0, 0, 0)
        chip.gravity = Gravity.CENTER
        chip.textSize = 12f
        chip.setTextColor(ink)
        chip.typeface = KojikiLook.face(c, false)
    }

    /**
     * The line under the tabs: the DNS note, "Select ›" ([select], already in the page) and the
     * page's main pill "Add ›", whose menu taps upstream's own floating buttons, which are gone
     * from sight.
     */
    fun head(root: ConstraintLayout, note: TextView, select: View?, group: Int, fab: View, add: Map<Int, View>) {
        if (!CustomUi.customThemeActive) return
        val c = root.context
        val d = { v: Float -> KojikiLook.dp(c, v) }
        fab.visibility = View.GONE
        lateinit var pill: TextView
        pill =
            KojikiLook.pill(c, c.getString(R.string.lbl_add) + " ›", R.drawable.ic_add, "section_base", height = 32f, sp = 14f) {
                CustomUi.showMenu(
                    pill,
                    listOf(
                        CustomUi.MenuItem(CREATE, c.getString(R.string.lbl_create), icon = R.drawable.ic_add,
                            role = "icon_view", opens = true),
                        CustomUi.MenuItem(SCAN, c.getString(R.string.kojiki_wg_scan), icon = R.drawable.ic_qr_code_scanner,
                            role = "icon_contact", opens = true),
                        CustomUi.MenuItem(IMPORT, c.getString(R.string.lbl_import), icon = R.drawable.ic_import_conf,
                            role = "icon_share", opens = true),
                        CustomUi.MenuItem(DELETE_ALL, c.getString(R.string.config_delete_all_dialog_title),
                            icon = R.drawable.ic_delete, role = "icon_delete", opens = true, danger = true,
                            dividerBefore = true))) { add[it]?.performClick() }
            }
        KojikiLook.style(pill, strong = true)
        pill.id = View.generateViewId()
        root.addView(
            pill,
            ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply {
                    topToBottom = group
                    endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
                    topMargin = d(6f)
                    marginEnd = d(10f)
                })
        select?.let {
            val lp = it.layoutParams as ConstraintLayout.LayoutParams
            lp.topToTop = pill.id
            lp.bottomToBottom = pill.id
            lp.endToEnd = ConstraintLayout.LayoutParams.UNSET
            lp.endToStart = pill.id
            lp.marginEnd = d(8f)
            it.layoutParams = lp
        }
        note.minHeight = d(44f)
        note.gravity = Gravity.CENTER_VERTICAL
        note.setPaddingRelative(d(10f), d(4f), d(200f), d(4f))
        // the note ends where the pills begin, whichever of them show
        root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val room =
                pill.width + d(18f) +
                    if (select != null && select.visibility == View.VISIBLE) select.width + d(8f) else 0
            if (v.width > 0 && kotlin.math.abs(note.paddingEnd - room) > d(1f)) {
                note.post { note.setPaddingRelative(d(10f), d(4f), room, d(4f)) }
            }
        }
    }

    const val CREATE = 1
    const val SCAN = 2
    const val IMPORT = 3
    const val DELETE_ALL = 4
}
