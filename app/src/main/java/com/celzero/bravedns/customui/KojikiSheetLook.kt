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
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.celzero.bravedns.R
import com.celzero.bravedns.databinding.BottomSheetConnTrackBinding
import com.celzero.bravedns.databinding.BottomSheetDnsLogBinding
import com.celzero.bravedns.ui.custom.RuleStateSwitch

/**
 * Fork (白い熊 考直): the detail sheets of the two logs, arranged at run time (upstream's layouts and
 * view ids stay): the facts as a table — name at the left in dim gold, value beside it — the rule
 * as three choices ([KojikiRuleChoice]) instead of a switch that steps through three states, and
 * the engine's raw line behind "Technical details". Custom theme only.
 */
object KojikiSheetLook {

    fun dns(b: BottomSheetDnsLogBinding, app: (Int) -> Unit, everyone: (Int) -> Unit) {
        if (!CustomUi.customThemeActive) return
        val c = b.root.context
        val top = b.dnsBlockTopLayout
        val hero = b.dnsBlockHeroCard.getChildAt(0) as LinearLayout
        frameWork(top, b.dnsBlockHeroCard, hero)
        b.dnsBlockUrl.setTag(R.id.kojiki_text_level, KojikiTextLevel.TITLE)
        b.dnsBlockIpLatency.background = null
        b.dnsBlockInfoDetails.maxLines = 3
        table(hero)

        val rules = b.bsdlRulesCard.getChildAt(0) as LinearLayout
        gapAbove(b.bsdlRulesCard, 8f)
        b.bsdlRulesDomainLabel.visibility = View.GONE // the sheet's own heading names it
        rules.addView(ruleHeading(rules, c.getString(R.string.kojiki_sheet_rule)), 0)
        KojikiRuleChoice.attach(
            b.bsdlRuleRowApp, b.bsdlRuleAppTitle, b.bsdlAppRuleState, b.bsdlAppRuleSwitch,
            R.drawable.ic_app_info, "section_reach", app)
        KojikiRuleChoice.attach(
            b.bsdlRuleRowGlobal, (b.bsdlRuleRowGlobal.getChildAt(0) as ViewGroup).getChildAt(0) as TextView,
            b.bsdlGlobalRuleState, b.bsdlGlobalRuleSwitch, R.drawable.ic_website, "section_words", everyone)
        technical(top, b.dnsMessage)
    }

    fun connection(b: BottomSheetConnTrackBinding, ip: (Int) -> Unit, domain: (Int) -> Unit) {
        if (!CustomUi.customThemeActive) return
        val c = b.root.context
        val top = b.bsConnTopLayout
        val hero = b.bsConnHeroCard.getChildAt(0) as LinearLayout
        frameWork(top, b.bsConnHeroCard, hero)
        b.bsConnTrackAppName.setTag(R.id.kojiki_text_level, KojikiTextLevel.TITLE)
        unpack(b.bsConnSummaryDetailLl)
        table(hero)

        // the heading upstream sets between the cards goes into the card, with its icon
        val at = top.indexOfChild(b.bsConnRulesCard)
        (top.getChildAt(at - 1) as? TextView)?.takeIf { it.id == View.NO_ID }?.visibility = View.GONE
        gapAbove(b.bsConnRulesCard, 8f)
        val rules = b.bsConnRulesCard.getChildAt(0) as LinearLayout
        rules.addView(ruleHeading(rules, c.getString(R.string.lbl_rules)), 0)
        b.bsConnRuleRowApp.minimumHeight = 0
        b.bsConnRuleRowApp.setPaddingRelative(px(b.root, 12f), px(b.root, 6f), px(b.root, 10f), px(b.root, 6f))
        KojikiLook.startIcon(b.bsConnAppRuleHeading, R.drawable.ic_app_info, "section_reach", 20)
        KojikiRuleChoice.attach(
            b.bsConnRuleRowIp, b.bsConnIpRuleAddress, b.bsConnIpRuleState, b.bsConnIpRuleSwitch,
            R.drawable.ic_ip_address, "section_frame", ip)
        KojikiRuleChoice.attach(
            b.bsConnRuleRowDomain, b.bsConnDomainRuleAddress, b.bsConnDomainRuleState,
            b.bsConnDomainRuleSwitch, R.drawable.ic_website, "section_words", domain)
        technical(top, b.connectionMessage)
    }

    private fun px(v: View, dp: Float) = KojikiLook.dp(v.context, dp)

    private fun gapAbove(v: View, dp: Float) {
        (v.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = px(v, dp)
            v.layoutParams = it
        }
    }

    /** Less air: the grip close to the top, the box right below it, narrower sides. */
    private fun frameWork(top: LinearLayout, card: View, hero: LinearLayout) {
        top.setPaddingRelative(px(top, 10f), 0, px(top, 10f), px(top, 14f))
        (top.getChildAt(0).layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = px(top, 8f)
            it.bottomMargin = px(top, 8f)
        }
        gapAbove(card, 0f)
        hero.setPaddingRelative(px(top, 12f), px(top, 10f), px(top, 10f), px(top, 10f))
    }

    private fun ruleHeading(rules: LinearLayout, text: String): TextView =
        KojikiLook.heading(rules.context, text, R.drawable.ic_kojiki_ff_rule, "section_reach").apply {
            setPaddingRelative(px(rules, 12f), px(rules, 8f), px(rules, 12f), px(rules, 2f))
        }

    /** Upstream's caption: a text without an id, in capitals, above its value. */
    private fun isCaption(v: View?): Boolean = v is TextView && v.id == View.NO_ID && v.transformationMethod != null

    private fun caption(v: TextView) {
        v.tag = CustomUi.NO_RESTYLE_TAG
        v.isAllCaps = false
        v.alpha = 1f
        v.textSize = 13f
        v.typeface = KojikiLook.face(v.context, false)
        v.setTextColor(KojikiLook.note(v.context))
    }

    /** Every caption beside its value instead of above it. */
    private fun table(column: LinearLayout) {
        val c = column.context
        val nameWidth = KojikiLook.dp(c, 92f)
        fun nameParams() =
            LinearLayout.LayoutParams(nameWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginEnd = KojikiLook.dp(c, 8f) }
        fun valueParams() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val gap = KojikiLook.dp(c, 7f)

        var i = 0
        while (i < column.childCount) {
            val v = column.getChildAt(i)
            if (isCaption(v) && i + 1 < column.childCount) {
                val value = column.getChildAt(i + 1)
                val row = KojikiLook.line(c)
                caption(v as TextView)
                row.addView(KojikiLook.free(v), nameParams())
                row.addView(KojikiLook.free(value), valueParams())
                column.addView(row, i, KojikiLook.wide(top = gap))
                follow(row, value)
            } else if (v is LinearLayout && isCaption(v.getChildAt(0))) {
                val name = v.getChildAt(0) as TextView
                caption(name)
                val values = (1 until v.childCount).map { v.getChildAt(it) }
                v.removeAllViews()
                v.orientation = LinearLayout.HORIZONTAL
                v.gravity = if (values.size == 1) Gravity.CENTER_VERTICAL else Gravity.TOP
                v.addView(name, nameParams())
                if (values.size == 1) v.addView(values[0], valueParams())
                else {
                    val rest = KojikiLook.column(c)
                    values.forEach { rest.addView(it, KojikiLook.wide()) }
                    v.addView(rest, valueParams())
                }
                gapAbove(v, 7f)
            }
            i++
        }
    }

    /** [row] shows when [value] does — a name without a value says nothing. */
    private fun follow(row: View, value: View) {
        fun set() { if (row.visibility != value.visibility) row.visibility = value.visibility }
        set()
        row.viewTreeObserver.addOnGlobalLayoutListener { set() }
        // the observer of a detached view is merged into the window's when it is attached
    }

    /** Four equal columns cut their texts on the folded screen: let them wrap instead. */
    private fun unpack(line: LinearLayout) {
        val c = line.context
        val parts = (0 until line.childCount).map { line.getChildAt(it) }
        line.removeAllViews()
        val flow = KojikiLook.flow(c).apply { tag = null }
        for (p in parts) {
            flow.addView(
                p,
                com.google.android.flexbox.FlexboxLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = KojikiLook.dp(c, 12f) })
        }
        line.addView(flow, KojikiLook.wide(weight = 1f))
    }

    /** The engine's raw line, folded behind a pill. */
    private fun technical(top: LinearLayout, message: TextView) {
        val c = top.context
        if (message.text.isNullOrBlank()) {
            message.visibility = View.GONE
            return
        }
        val label = c.getString(R.string.kojiki_sheet_technical)
        val pill = KojikiLook.pill(c, "$label ›", R.drawable.ic_proc, "section_base", height = 30f, sp = 14f)
        message.visibility = View.GONE
        message.tag = CustomUi.NO_RESTYLE_TAG
        message.alpha = 1f
        message.gravity = Gravity.START
        message.maxLines = 12
        message.textSize = 12f
        message.typeface = Typeface.MONOSPACE
        message.setTextColor(KojikiLook.note(c))
        pill.setOnClickListener {
            val open = message.visibility != View.VISIBLE
            message.visibility = if (open) View.VISIBLE else View.GONE
            pill.text = if (open) "$label ⌄" else "$label ›"
        }
        top.addView(
            pill, top.indexOfChild(message),
            KojikiLook.wrap().apply { topMargin = KojikiLook.dp(c, 8f) })
        gapAbove(message, 4f)
    }
}

/**
 * Fork (白い熊 考直): the rule of one row as three small pills — No rule · Block · Trust — the one in
 * force with a thick frame in its own colour. One tap sets it. The state is read off upstream's
 * [RuleStateSwitch] and its text, which stay in the row unseen, so upstream's drawing code is the
 * one source: a state the sheet only shows (Bypass Universal, set on the IP rules' own screen) has
 * its text shown and no choices.
 */
object KojikiRuleChoice {
    const val NONE = 0
    const val BLOCK = 1
    const val TRUST = 2

    fun attach(
        row: LinearLayout, title: TextView, state: TextView, switch: RuleStateSwitch,
        icon: Int, role: String, choose: (Int) -> Unit
    ) {
        val c = row.context
        val d = { v: Float -> KojikiLook.dp(c, v) }
        val head = row.getChildAt(0)
        row.setOnClickListener(null)
        row.isClickable = false
        row.background = null
        row.minimumHeight = 0
        row.orientation = LinearLayout.VERTICAL
        row.gravity = Gravity.START
        row.setPaddingRelative(d(12f), d(6f), d(10f), d(4f))
        head.layoutParams = KojikiLook.wide()
        KojikiLook.startIcon(title, icon, role, 20)
        switch.visibility = View.GONE
        state.layoutParams = KojikiLook.wrap().apply { topMargin = d(4f) }

        class Choice(val state: RuleStateSwitch.SwitchState, val role: String, val pill: TextView)
        fun make(id: Int, s: RuleStateSwitch.SwitchState, label: Int, icon: Int, role: String) =
            Choice(
                s, role,
                KojikiLook.pill(c, c.getString(label), icon, role, height = 32f, sp = 15f) {
                    if (row.isEnabled) choose(id)
                })
        val choices =
            listOf(
                make(NONE, RuleStateSwitch.SwitchState.NEUTRAL, R.string.kojiki_rule_none,
                    R.drawable.ic_kojiki_rf_norule, "rule_none"),
                make(BLOCK, RuleStateSwitch.SwitchState.OFF, R.string.kojiki_rule_block,
                    R.drawable.ic_block_accent, "rule_block"),
                make(TRUST, RuleStateSwitch.SwitchState.ON, R.string.kojiki_rule_trust,
                    R.drawable.ic_tick_normal, "rule_trust"))
        val flow = KojikiLook.flow(c)
        choices.forEach { KojikiLook.add(flow, it.pill) }
        row.addView(flow, KojikiLook.wide(top = d(6f)))

        val none = setOf(c.getString(R.string.ci_no_rule), c.getString(R.string.bsdl_rule_status_none))
        fun draw() {
            val now = switch.switchState
            val foreign =
                now == RuleStateSwitch.SwitchState.NEUTRAL && state.text.toString() !in none
            state.visibility = if (foreign) View.VISIBLE else View.GONE
            flow.visibility = if (foreign) View.GONE else View.VISIBLE
            for (it in choices) {
                val on = it.state == now
                KojikiLook.style(
                    it.pill, on, if (on) KojikiRoles.color(c, it.role) else KojikiDialog.accentOf(c))
            }
        }
        switch.onRuleState = { draw() }
        draw()
    }
}
