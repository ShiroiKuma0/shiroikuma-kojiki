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

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.celzero.bravedns.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.tabs.TabLayout
import kotlin.math.abs

/**
 * Fork (白い熊 考直): the house tab bar (black-yellow skill, "Tabs"; ported from 白い熊 天気's
 * `TenkiLocationTabBar`). One line runs along the bottom of the bar, wraps the active tab and
 * slants down on its right; the tabs behind stand lower and are drawn at reduced strength; nothing
 * is filled. A bar wider than the screen scrolls, keeps sideways swipes for itself and shows a ‹ ›
 * where there is more.
 *
 * [over] puts the bar in the place of one of upstream's own controls — a `TabLayout` or a toggle
 * group that switches a page's view — and drives it: upstream's control stays in the tree at no
 * height, with its listeners, and the bar follows its selection. The theme pass calls it
 * ([CustomUi]), so upstream's layouts and screens are not edited.
 */
@SuppressLint("ViewConstructor")
class KojikiTabBar(context: Context, private val small: Boolean = false) : FrameLayout(context) {

    class Tab(val label: String, val icon: Int = 0, val role: String = "section_base")

    private val d = resources.displayMetrics.density
    private val row = Row(context)
    private val scroller = Scroller(context)
    private val before = mark("‹")
    private val after = mark("›")
    private var signature = ""
    private var tabs: List<Tab> = emptyList()

    var selected = -1
        private set

    var onSelect: (Int) -> Unit = {}

    init {
        tag = CustomUi.NO_RESTYLE_TAG
        fitsSystemWindows = false
        scroller.addView(
            row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(scroller, LayoutParams(LayoutParams.MATCH_PARENT, dp(if (small) 35f else 42f)))
        val h = dp(if (small) 35f else 42f)
        addView(before, LayoutParams(dp(16f), h, Gravity.START))
        addView(after, LayoutParams(dp(16f), h, Gravity.END))
    }

    private fun dp(v: Float) = (v * d + 0.5f).toInt()

    private fun mark(sign: String) =
        TextView(context).apply {
            text = sign
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(KojikiRoles.color(context, "tab_label"))
            setBackgroundColor(KojikiRoles.color(context, "background"))
            visibility = View.GONE
        }

    fun setTabs(tabs: List<Tab>, selected: Int) {
        val s =
            tabs.joinToString("\n") { "${it.label}\t${it.icon}\t${it.role}" } +
                "\n$selected\n${KojikiRoles.generation()}"
        if (s == signature) return
        signature = s
        this.tabs = tabs
        this.selected = selected
        rebuild()
    }

    fun select(index: Int) = setTabs(tabs, index)

    private fun rebuild() {
        row.removeAllViews()
        row.active = null
        row.plain = tabs.size < 2 // nothing to switch to: a heading, not a tab
        val cfg = CustomUiConfig(context)
        val g = cfg.globalStyle()
        val label = KojikiRoles.color(context, "tab_label")
        val dim = KojikiRoles.color(context, "tab_dim")
        row.paintFor(KojikiRoles.color(context, "tab_frame"))
        tabs.forEachIndexed { i, tab ->
            val on = i == selected
            val v =
                TextView(context).apply {
                    fitsSystemWindows = false
                    includeFontPadding = false
                    text = tab.label
                    maxLines = 1
                    gravity = Gravity.CENTER_VERTICAL
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (small) 13f else 15f)
                    setTextColor(if (on) label else dim)
                    val base = CustomUi.typefaceFor(context, g.family, g.weight, g.italic)
                    typeface = if (on) Typeface.create(base, Typeface.BOLD) else base
                    if (tab.icon != 0) {
                        KojikiPills.icon(context, tab.icon, tab.role, if (small) 15 else 18)?.let {
                            it.alpha = if (on) 255 else 224
                            setCompoundDrawablesRelative(it, null, null, null)
                            compoundDrawablePadding = dp(6f)
                        }
                    }
                    setPaddingRelative(dp(12f), 0, dp(8f), 0)
                    contentDescription = tab.label
                    isSelected = on
                    if (tabs.size > 1) setOnClickListener { if (i != this@KojikiTabBar.selected) onSelect(i) }
                }
            val lp =
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    if (on) LinearLayout.LayoutParams.MATCH_PARENT else dp(if (small) 28f else 34f))
            lp.marginEnd = dp(10f)
            if (i == 0) lp.marginStart = dp(6f)
            if (on) lp.topMargin = dp(if (small) 3f else 4f)
            row.addView(v, lp)
            if (on) row.active = v
        }
        row.invalidate()
        post {
            row.active?.let { scroller.scrollTo((it.left - scroller.width / 4).coerceAtLeast(0), 0) }
            marks()
        }
    }

    private fun marks() {
        val l = if (scroller.canScrollHorizontally(-1)) View.VISIBLE else View.GONE
        val r = if (scroller.canScrollHorizontally(1)) View.VISIBLE else View.GONE
        if (before.visibility != l) before.visibility = l
        if (after.visibility != r) after.visibility = r
    }

    private inner class Scroller(context: Context) : HorizontalScrollView(context) {
        private var downX = 0f
        private var downY = 0f

        init {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            fitsSystemWindows = false
            KojikiLook.clipSideways(this)
        }

        /** A bar wider than the screen keeps a sideways swipe from the pager around it. */
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            val scrollable = canScrollHorizontally(1) || canScrollHorizontally(-1)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    if (scrollable) parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = abs(ev.y - downY)
                    if (scrollable && dy > abs(ev.x - downX) && dy > 8 * d) {
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
            }
            return super.dispatchTouchEvent(ev)
        }

        override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
            super.onScrollChanged(l, t, oldl, oldt)
            marks()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            post { marks() }
        }
    }

    private class Row(context: Context) : LinearLayout(context) {
        private val d = resources.displayMetrics.density
        private val slant = 10 * d
        private val line =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * d
                pathEffect = CornerPathEffect(8 * d)
            }
        private val shaded = Paint(line)
        private val path = Path()
        var active: View? = null
        var plain = false

        init {
            orientation = HORIZONTAL
            gravity = Gravity.BOTTOM
            fitsSystemWindows = false
            setWillNotDraw(false)
        }

        fun paintFor(color: Int) {
            line.color = color
            shaded.color = KojikiRoles.al(color, 0.65f)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (plain) return
            val half = line.strokeWidth / 2
            val bottom = height - half
            val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
            fun tab(v: View) {
                val top = v.top + half
                if (rtl) {
                    path.lineTo(v.right.toFloat(), bottom)
                    path.lineTo(v.right.toFloat(), top)
                    path.lineTo(v.left.toFloat(), top)
                    path.lineTo(v.left - slant, bottom)
                } else {
                    path.lineTo(v.left.toFloat(), bottom)
                    path.lineTo(v.left.toFloat(), top)
                    path.lineTo(v.right.toFloat(), top)
                    path.lineTo(v.right + slant, bottom)
                }
            }
            for (i in 0 until childCount) {
                val v = getChildAt(i)
                if (v === active) continue
                path.reset()
                path.moveTo(if (rtl) v.right.toFloat() else v.left.toFloat(), bottom)
                tab(v)
                canvas.drawPath(path, shaded)
            }
            path.reset()
            path.moveTo(if (rtl) width.toFloat() else 0f, bottom)
            active?.let { tab(it) }
            path.lineTo(if (rtl) 0f else width.toFloat(), bottom)
            canvas.drawPath(path, line)
        }
    }

    /** The bar standing in for [original], which keeps its place in the tree at no height. */
    @SuppressLint("ViewConstructor")
    class Host(context: Context, private val original: View, small: Boolean) : ViewGroup(context) {
        val bar = KojikiTabBar(context, small)
        private var shown: List<Int> = emptyList()

        init {
            fitsSystemWindows = false
            isSaveEnabled = false // it bears the id of the control it holds, whose state is the one to keep
            addView(bar)
        }

        fun adopt() {
            addView(original, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            when (original) {
                is TabLayout -> {
                    bar.onSelect = { original.getTabAt(it)?.select() }
                    original.addOnTabSelectedListener(
                        object : TabLayout.OnTabSelectedListener {
                            override fun onTabSelected(tab: TabLayout.Tab) = sync()
                            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
                            override fun onTabReselected(tab: TabLayout.Tab) = Unit
                        })
                }
                is MaterialButtonToggleGroup -> {
                    bar.onSelect = { i ->
                        shown.getOrNull(i)?.let { original.getChildAt(it).performClick() }
                        post { sync() }
                    }
                    original.addOnButtonCheckedListener { _, _, _ -> post { sync() } }
                }
            }
            sync()
        }

        fun sync() {
            when (original) {
                is TabLayout -> {
                    val tabs =
                        (0 until original.tabCount).map { i ->
                            tabFor(context, original.getTabAt(i)?.text?.toString().orEmpty())
                        }
                    shown = tabs.indices.toList()
                    bar.setTabs(tabs, original.selectedTabPosition)
                }
                is MaterialButtonToggleGroup -> {
                    val buttons =
                        (0 until original.childCount)
                            .filter { original.getChildAt(it).visibility == View.VISIBLE }
                    val list = buttons.map { original.getChildAt(it) as MaterialButton }
                    // a screen that drives its selection by hand says so with a tag on the button
                    // (CustomUi.styleToggleButton): there the group's own check follows the tap even
                    // when the screen refused it
                    val byHand = list.indexOfFirst { it.getTag(R.id.kojiki_tab_selected) == true }
                    val at =
                        if (byHand >= 0) byHand
                        else list.indexOfFirst { it.id == original.checkedButtonId }
                    shown = buttons
                    bar.setTabs(list.map { tabFor(it) }, at)
                }
            }
        }

        private fun wanted(): Boolean =
            original.visibility == View.VISIBLE && bar.tabs.isNotEmpty()

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val exact = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
            val room = MeasureSpec.getSize(widthMeasureSpec)
            val zero = MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY)
            if (!wanted()) {
                original.measure(zero, zero)
                setMeasuredDimension(if (exact) room else 0, 0)
                return
            }
            bar.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            original.measure(MeasureSpec.makeMeasureSpec(bar.measuredWidth, MeasureSpec.EXACTLY), zero)
            setMeasuredDimension(if (exact) room else bar.measuredWidth, bar.measuredHeight)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            bar.layout(0, 0, r - l, b - t)
            // no height: drawn nowhere, touched by nothing, its listeners alive
            original.layout(0, 0, r - l, 0)
        }
    }

    companion object {
        /** The toggle groups that switch the view of a page, and whether their bar is a small one.
         *  A group in a sheet or a dialog chooses a value: it stays a selection mark. */
        private val GROUPS =
            mapOf(
                R.id.wg_list_toggle_group to false,
                R.id.lb_list_toggle_group to false,
                R.id.toggle_group to true,
                R.id.fss_view_mode_toggle_group to true,
                R.id.aad_view_mode_toggle_group to true,
                R.id.automation_ref_toggle_group to false)

        /** Put the house bar in the place of [v] when it is a tab bar; the host, or null. */
        fun over(v: View): Host? {
            val small =
                when (v) {
                    is TabLayout -> false
                    is MaterialButtonToggleGroup -> GROUPS[v.id] ?: return null
                    else -> return null
                }
            val parent = v.parent as? ViewGroup ?: return null
            if (parent is Host) return null
            val at = parent.indexOfChild(v)
            val lp = v.layoutParams
            val host = Host(v.context, v, small)
            // siblings are laid out by this id (ConstraintLayout, RelativeLayout); upstream holds
            // the control itself by reference, never by a later look-up
            host.id = v.id
            parent.removeViewAt(at)
            if (v.id == R.id.toggle_group || v.id == R.id.wg_list_toggle_group || v.id == R.id.lb_list_toggle_group) {
                (lp as? MarginLayoutParams)?.let {
                    it.marginStart = 0
                    it.marginEnd = 0
                    it.topMargin = (4 * v.resources.displayMetrics.density).toInt()
                }
            }
            parent.addView(host, at, lp)
            host.adopt()
            return host
        }

        /** Icon and colour of a tab, told by its text — one of upstream's strings. */
        private fun tabFor(context: Context, text: String): Tab {
            val (icon, role) =
                when (text) {
                    context.getString(R.string.firewall_act_network_monitor_tab) ->
                        R.drawable.ic_network to "section_frame"
                    context.getString(R.string.dns_mode_info_title) ->
                        R.drawable.ic_website to "section_words"
                    context.getString(R.string.title_statistics) ->
                        R.drawable.ic_statistics to "section_reach"
                    context.getString(R.string.dc_custom_block_heading) ->
                        R.drawable.ic_website to "section_words"
                    context.getString(R.string.univ_view_blocked_ip) ->
                        R.drawable.ic_ip_address to "section_frame"
                    context.getString(R.string.firewall_act_universal_tab) ->
                        R.drawable.ic_dns_firewall to "section_controls"
                    context.getString(R.string.dns_act_configure_tab) ->
                        R.drawable.ic_settings to "section_base"
                    context.getString(R.string.app_name) -> R.drawable.ic_kojiki_ff_rule to "section_reach"
                    else -> 0 to "section_base"
                }
            return Tab(text, icon, role)
        }

        private fun tabFor(b: MaterialButton): Tab {
            val context = b.context
            return when (b.id) {
                R.id.one_wg_toggle_btn, R.id.lb_simple_toggle_btn ->
                    Tab(b.text.toString(), R.drawable.ic_shield_check, "section_base")
                R.id.wg_general_toggle_btn ->
                    Tab(b.text.toString(), R.drawable.ic_wireguard_icon, "section_controls")
                R.id.lb_adv_toggle_btn ->
                    Tab(b.text.toString(), R.drawable.ic_other_settings, "section_controls")
                R.id.fss_view_mode_insights_btn, R.id.aad_view_mode_insights_btn ->
                    Tab(context.getString(R.string.kojiki_tab_charts), R.drawable.ic_view_chart, "section_reach")
                R.id.fss_view_mode_list_btn, R.id.aad_view_mode_list_btn ->
                    Tab(context.getString(R.string.kojiki_tab_lists), R.drawable.ic_view_list, "section_base")
                R.id.automation_tab_vpn -> Tab(b.text.toString(), R.drawable.ic_vpn, "section_base")
                R.id.automation_tab_wg -> Tab(b.text.toString(), R.drawable.ic_wireguard_icon, "section_controls")
                R.id.automation_tab_dns -> Tab(b.text.toString(), R.drawable.ic_website, "section_words")
                R.id.tb_recent_toggle_btn, R.id.tb_daily_toggle_btn, R.id.tb_weekly_toggle_btn ->
                    Tab(b.text.toString(), R.drawable.ic_kojiki_ff_time, "section_words")
                else -> Tab(b.text.toString())
            }
        }
    }
}
