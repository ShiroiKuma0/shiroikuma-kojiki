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
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.celzero.bravedns.R
import com.celzero.bravedns.ui.activity.KojikiUiActivity
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.appbar.AppBarLayout
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Fork (白い熊 考直): the one filter look of every list that is narrowed — black-yellow skill,
 * "Filters — one look for every list that is narrowed" (settled 2026-12-15; reference pictures in
 * `~/git/shiroikuma-claude-code/reference/filters-*_2026-12-15.png`).
 *
 * From the top: **the search field** (the count "found / total" inside it at the right, the ⋮ of the screen's other actions); **the share bar**
 * where the items fall into exclusive states (a tap chooses a state, a tap on the chosen one goes
 * back to "All", held it shows the state's name and count); **the filter row** (族 at the left on a
 * screen that lists apps, only what is on as tokens with ✕ — the pinned filters as thin chips when
 * nothing is on —, "✕ All" from two filters on, and the fold button with the number of things that are on); **the fold-under**,
 * in place under the row, one line per group, "All" / "Less", "Clear", open until folded.
 *
 * A screen describes its filters with a [Spec]; parts it has no meaning for are left out (no
 * [Spec.searchHint] = no search field, no [Spec.states] = no share bar, no [Spec.hasSisters] = no
 * 族). [install] puts the head where the screen's old head was and hangs the fold-under above the
 * list in an [AppBarLayout], so that the open fold-under scrolls away with the list and comes back
 * when the list is scrolled up. The screen calls [refresh] whenever its filters or counts change.
 *
 * Order and pins of the chips are kept per screen in prefs `kojiki_ui` (so they travel in the UI
 * page's export), and "Reset filter order" on the UI page clears them ([resetOrders]).
 */
class KojikiFilterHead private constructor(
    context: Context,
    private val spec: Spec
) {

    // ---- the model a screen supplies ------------------------------------------------------------

    /** One chip. [role] is a colour role (`filter_*`, `section_*`, `icon_*`). */
    class Chip(
        val key: String,
        val label: String,
        val icon: Int,
        val role: String,
        val count: Int? = null,
        val help: String? = null,
        /** The key of the chip of the same group that is this one's opposite: a tap on the lit one switches to it. */
        val opposite: String? = null
    )

    enum class Mode {
        /** One at a time; a tap on the chosen one goes back to the group's default. */
        SINGLE,
        /** Each chip on or off by itself. */
        MULTI,
        /** The sort order: one at a time, a tap on the chosen one reverses it. */
        SORT
    }

    class Group(
        val key: String,
        val label: String,
        val icon: Int,
        val role: String,
        val mode: Mode,
        val chips: List<Chip>,
        /** The chip that counts as "nothing chosen" — no token is shown for it. */
        val defaultKey: String? = null
    )

    class Counts(val found: Int?, val total: Int?)

    interface Spec {
        /** A short stable name of the screen: keys its order, pins, open state and size. */
        val screen: String
        /** Null = the screen has no search field. */
        val searchHint: String?
        val initialQuery: String get() = ""
        /** Drawn at the left of the search field instead of the magnifier (an app's icon on its own log). */
        val leadingView: View? get() = null
        fun onSearch(query: String) {}
        fun counts(): Counts? = null
        /** The exclusive states, "All" first; null = no share bar and no "State" group. */
        fun states(): List<Chip>? = null
        fun chosenState(): String? = null
        fun chooseState(key: String) {}
        /** The other groups, "Sort by" last if the screen has one. */
        fun groups(): List<Group> = emptyList()
        fun isOn(key: String): Boolean = false
        /** A tap on [chip] in [group] — the screen applies the group's semantics. */
        fun tap(group: Group, chip: Chip) {}
        /** The ✕ of a token: switch that one off (back to the default for a one-at-a-time group). */
        fun off(group: Group, chip: Chip) {}
        /** Every filter off; the search text stays. */
        fun clearAll() {}
        val hasSisters: Boolean get() = false
        fun sisters(): Boolean = false
        fun setSisters(on: Boolean) {}
        /** The ⋮ of the screen's other actions; empty = no ⋮. */
        fun menu(): List<CustomUi.MenuItem> = emptyList()
        fun onMenu(id: Int) {}
    }

    // ---- views ---------------------------------------------------------------------------------

    private val ctx: Context = context
    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()
    private fun dp(v: Int) = (v * d).toInt()

    /** The head: search field, share bar, filter row. */
    val view: LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = CustomUi.NO_RESTYLE_TAG
            setPaddingRelative(dp(6), dp(4), dp(6), dp(2))
        }

    /** The fold-under, hung above the list by [install] (or under the row when there is no list). */
    private val panel: LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = CustomUi.NO_RESTYLE_TAG
        }
    private var panelHost: View? = null
    private var appBar: AppBarLayout? = null

    private var search: EditText? = null
    private var fieldClear: ImageView? = null
    private var countTv: TextView? = null
    private var clearAll: View? = null
    private var bar: ShareBar? = null
    private var sisterBtn: TextView? = null
    private val middle = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val middleScroll = HorizontalScrollView(ctx).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(middle, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        KojikiLook.clipSideways(this)
    }
    private val foldBtn = ImageView(ctx)
    private val badge = TextView(ctx)

    // ---- colours and measures ------------------------------------------------------------------

    private fun c(role: String) = KojikiFilterLook.color(ctx, role)
    private val onFrame get() = KojikiFilterLook.px(ctx, KojikiFilterLook.ON_FRAME)
    private val offFrame get() = KojikiFilterLook.px(ctx, KojikiFilterLook.OFF_FRAME)
    private val glow get() = KojikiFilterLook.px(ctx, KojikiFilterLook.GLOW)
    private val pad get() = glow

    private fun typeface(bold: Boolean): Typeface {
        val g = CustomUiConfig(ctx).globalStyle()
        return CustomUi.typefaceFor(ctx, g.family, if (bold) 700 else max(400, g.weight))
    }

    private fun tinted(res: Int, color: Int, sizeDp: Int): ImageView =
        ImageView(ctx).apply {
            setImageDrawable(AppCompatResources.getDrawable(ctx, res)?.mutate()?.also { it.setTint(color) })
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }

    // ---- prefs: order, pins, open, size --------------------------------------------------------

    private val prefs = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun k(name: String) = "$KEY_PREFIX${spec.screen}_$name"
    private fun list(name: String): List<String> =
        prefs.getString(k(name), null)?.split(SEP)?.filter { it.isNotEmpty() } ?: emptyList()
    private fun putList(name: String, v: List<String>) {
        prefs.edit().putString(k(name), v.joinToString(SEP)).apply()
    }
    private var open: Boolean
        get() = prefs.getBoolean(k("open"), false)
        set(v) { prefs.edit().putBoolean(k("open"), v).apply() }
    private var wide: Boolean
        get() = prefs.getBoolean(k("all"), false)
        set(v) { prefs.edit().putBoolean(k("all"), v).apply() }

    private fun ordered(keys: List<String>, stored: List<String>): List<String> {
        val have = keys.toSet()
        val s = stored.filter { it in have }
        return s + keys.filter { it !in s }
    }

    // ---- the groups as the head shows them ------------------------------------------------------

    private fun stateGroup(): Group? {
        val st = spec.states() ?: return null
        return Group(
            STATE, ctx.getString(R.string.kojiki_ff_state), R.drawable.ic_kojiki_qf_all,
            "filter_base", Mode.SINGLE, st, st.firstOrNull()?.key)
    }

    /** Every group in its order: State first, Sort last, the rest as dragged. */
    private fun allGroups(): List<Group> {
        val gs = spec.groups()
        val sort = gs.filter { it.mode == Mode.SORT }
        val mid = gs.filter { it.mode != Mode.SORT }
        val byKey = mid.associateBy { it.key }
        val midOrdered = ordered(mid.map { it.key }, list("groups")).mapNotNull { byKey[it] }
        return listOfNotNull(stateGroup()) + midOrdered + sort
    }

    /** A group's chips in their order; the first state ("All") stays first. */
    private fun chipsOf(g: Group): List<Chip> {
        if (g.chips.isEmpty()) return g.chips
        val fixed = if (g.key == STATE) listOf(g.chips.first()) else emptyList()
        val rest = g.chips.drop(fixed.size)
        val byKey = rest.associateBy { it.key }
        return fixed + ordered(rest.map { it.key }, list("order_${g.key}")).mapNotNull { byKey[it] }
    }

    private fun isOn(g: Group, chip: Chip): Boolean =
        if (g.key == STATE) spec.chosenState() == chip.key else spec.isOn(chip.key)

    /** What is on, as (group, chip): the chosen state, the switches, then a sort not the default. */
    private fun tokens(): List<Pair<Group, Chip>> {
        val out = mutableListOf<Pair<Group, Chip>>()
        val gs = allGroups()
        for (g in gs) {
            if (g.mode == Mode.SORT) continue
            for (chip in chipsOf(g)) {
                if (chip.key == g.defaultKey) continue
                if (isOn(g, chip)) out.add(g to chip)
            }
        }
        for (g in gs.filter { it.mode == Mode.SORT }) {
            for (chip in g.chips) if (chip.key != g.defaultKey && isOn(g, chip)) out.add(g to chip)
        }
        return out
    }

    private fun onCount(): Int = tokens().size + if (spec.hasSisters && spec.sisters()) 1 else 0

    /** The opposite of a chip that is on; opposites are never on together (白い熊, 2026-12-20). */
    private fun partner(g: Group, chip: Chip): Chip? = chip.opposite?.let { k -> g.chips.firstOrNull { it.key == k } }

    private fun clearEverything() {
        if (spec.hasSisters) spec.setSisters(false)
        spec.clearAll()
        refresh()
    }

    private fun tap(g: Group, chip: Chip) {
        val other = if (isOn(g, chip)) partner(g, chip) else null
        if (other != null) {
            if (g.key == STATE) spec.chooseState(other.key) else spec.tap(g, other)
        } else if (g.key == STATE) {
            val st = spec.states() ?: return
            spec.chooseState(if (spec.chosenState() == chip.key) st.first().key else chip.key)
        } else {
            spec.tap(g, chip)
        }
        refresh()
    }

    private fun off(g: Group, chip: Chip) {
        if (g.key == STATE) spec.states()?.firstOrNull()?.let { spec.chooseState(it.key) }
        else spec.off(g, chip)
        refresh()
    }

    // ---- building ------------------------------------------------------------------------------

    private fun build() {
        view.removeAllViews()
        if (spec.searchHint != null || spec.counts() != null || spec.menu().isNotEmpty()) {
            view.addView(searchRow())
        }
        if (spec.states() != null) {
            val b = ShareBar()
            bar = b
            view.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
                marginStart = dp(4)
                marginEnd = dp(4)
            })
        }
        if (hasFilters) view.addView(filterRow())
    }

    /** False on a screen with a search and nothing to narrow it by: no filter row, no fold-under. */
    private val hasFilters: Boolean by lazy { spec.states() != null || spec.groups().isNotEmpty() || spec.hasSisters }

    private fun searchRow(): View {
        val row =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = KojikiFilterLook.Frame(offFrame, c("filter_base"), 0f, 0f, dp(14f).toFloat())
                setPaddingRelative(dp(10), dp(2), dp(4), dp(2))
                minimumHeight = dp(44)
            }
        val hint = spec.searchHint
        if (hint != null) {
            val lead = spec.leadingView
            if (lead != null) {
                (lead.parent as? ViewGroup)?.removeView(lead)
                row.addView(lead, LinearLayout.LayoutParams(dp(26), dp(26)))
            } else {
                row.addView(tinted(R.drawable.ic_kojiki_ff_search, c("filter_base"), 20))
            }
            val et =
                EditText(ctx).apply {
                    background = null
                    this.hint = hint
                    setHintTextColor(KojikiDialog.withAlpha(c("filter_text"), 0.5f))
                    setTextColor(c("filter_text"))
                    typeface = typeface(false)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    isSingleLine = true
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    imeOptions = EditorInfo.IME_ACTION_SEARCH
                    setPaddingRelative(dp(8), dp(6), dp(4), dp(6))
                    setText(spec.initialQuery)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnEditorActionListener { v, _, _ ->
                        (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                            .hideSoftInputFromWindow(v.windowToken, 0)
                        v.clearFocus()
                        true
                    }
                }
            et.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    fieldClear?.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                    spec.onSearch(s?.toString().orEmpty())
                }
            })
            search = et
            row.addView(et)
            val fc =
                tinted(R.drawable.ic_kojiki_ff_cross, c("filter_base"), 30).apply {
                    setPaddingRelative(dp(6), dp(6), dp(6), dp(6))
                    contentDescription = ctx.getString(R.string.kojiki_ff_clear_text)
                    visibility = if (spec.initialQuery.isEmpty()) View.GONE else View.VISIBLE
                    setOnClickListener { search?.setText("") }
                }
            fieldClear = fc
            row.addView(fc)
        } else {
            row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        }
        val count =
            TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = typeface(false)
                setPaddingRelative(dp(6), 0, dp(2), 0)
                setOnLongClickListener { help(ctx.getString(R.string.kojiki_ff_count_title), ctx.getString(R.string.kojiki_ff_count_help)); true }
            }
        countTv = count
        row.addView(count)
        if (spec.menu().isNotEmpty()) {
            row.addView(
                tinted(R.drawable.ic_kojiki_ff_more, c("filter_base"), 34).apply {
                    setPaddingRelative(dp(6), dp(6), dp(6), dp(6))
                    contentDescription = ctx.getString(R.string.kojiki_ff_more)
                    setOnClickListener { v -> CustomUi.showMenu(v, spec.menu()) { spec.onMenu(it) } }
                    // a long tap opens the 白い熊 考直 UI page (白い熊, 2026-12-19)
                    setOnLongClickListener { ctx.startActivity(Intent(ctx, KojikiUiActivity::class.java)); true }
                })
        }
        return row
    }

    private fun filterRow(): View {
        val row =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(0, dp(2), 0, 0)
            }
        if (spec.hasSisters) {
            val s =
                TextView(ctx).apply {
                    text = "族"
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    contentDescription = ctx.getString(R.string.kojiki_ff_sisters)
                    setOnClickListener { spec.setSisters(!spec.sisters()); refresh() }
                    setOnLongClickListener { help(ctx.getString(R.string.kojiki_ff_sisters), ctx.getString(R.string.kojiki_ff_sisters_help)); true }
                }
            sisterBtn = s
            row.addView(s, LinearLayout.LayoutParams(dp(40) + 2 * pad.toInt(), dp(40) + 2 * pad.toInt()))
        }
        row.addView(middleScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        middle.setOnDragListener(rowDrag)
        val fold =
            FrameLayout(ctx).apply {
                addView(foldBtn, FrameLayout.LayoutParams(dp(40) + 2 * pad.toInt(), dp(40) + 2 * pad.toInt(), Gravity.CENTER))
                addView(badge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
            }
        foldBtn.contentDescription = ctx.getString(R.string.kojiki_ff_fold)
        foldBtn.setPaddingRelative(dp(10) + pad.toInt(), dp(10) + pad.toInt(), dp(10) + pad.toInt(), dp(10) + pad.toInt())
        foldBtn.setOnClickListener { openPanel(!open) }
        foldBtn.setOnLongClickListener { help(ctx.getString(R.string.kojiki_ff_fold), ctx.getString(R.string.kojiki_ff_fold_help)); true }
        row.addView(dateHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // fixed there, it does not scroll with the tokens; one filter alone has its own ✕
        val all = footPill(ctx.getString(R.string.kojiki_ff_all), R.drawable.ic_kojiki_ff_cross) { clearEverything() }
        all.contentDescription = ctx.getString(R.string.kojiki_ff_clear_all)
        all.setOnLongClickListener { help(ctx.getString(R.string.kojiki_ff_clear_all), ctx.getString(R.string.kojiki_ff_clear_all_help)); true }
        all.visibility = View.GONE
        clearAll = all
        row.addView(all, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        row.addView(fold)
        return row
    }

    private val dateHost = FrameLayout(ctx)

    /**
     * The day of the first row in sight, which upstream shows as a wide pill over the rows while
     * the list scrolls: a small badge beside the fold button instead, off the rows.
     */
    fun dateBadge(header: TextView) {
        if (!hasFilters || !CustomUi.customThemeActive) return
        KojikiLook.free(header)
        header.tag = CustomUi.NO_RESTYLE_TAG
        header.background =
            android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(KojikiRoles.color(ctx, "background"))
                setStroke(dp(1), KojikiLook.lineColor(ctx))
            }
        header.setTextColor(KojikiLook.note(ctx))
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        header.typeface = typeface(false)
        header.includeFontPadding = false
        header.maxLines = 1
        header.setPaddingRelative(dp(8), dp(3), dp(8), dp(3))
        dateHost.removeAllViews()
        dateHost.addView(header, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** Whether the fold-under is open, and who wants to know when that changes. */
    val isOpen: Boolean get() = hasFilters && open
    var onFold: (() -> Unit)? = null

    private fun openPanel(v: Boolean) {
        open = v
        refresh()
        onFold?.invoke()
        if (v) appBar?.setExpanded(true, true)
    }

    /** A chip, token or pinned chip: icon, label, count, and for a token its ✕. */
    private fun chipView(g: Group, chip: Chip, on: Boolean, token: Boolean): View {
        val color = c(chip.role)
        val text = c("filter_text")
        val v =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = KojikiFilterLook.Frame(if (on) onFrame else offFrame, color, if (on) glow else 0f, pad)
                setPaddingRelative(dp(9) + pad.toInt(), dp(4) + pad.toInt(), (if (token) dp(4) else dp(11)) + pad.toInt(), dp(4) + pad.toInt())
                contentDescription = chip.label
            }
        if (chip.icon != 0) v.addView(tinted(chip.icon, color, 16).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5)
        })
        val label =
            SpannableStringBuilder(chip.label).apply {
                if (on) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val n = chip.count
                if (n != null && !token) {
                    val start = length
                    append("  │ ")
                    setSpan(ForegroundColorSpan(KojikiDialog.withAlpha(color, 0.6f)), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    val s2 = length
                    append(n.toString())
                    setSpan(StyleSpan(Typeface.BOLD), s2, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        v.addView(TextView(ctx).apply {
            this.text = label
            setTextColor(text)
            typeface = typeface(on)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
        })
        if (token) {
            v.addView(tinted(R.drawable.ic_kojiki_ff_cross, color, 26).apply {
                setPaddingRelative(dp(6), dp(5), dp(4), dp(5))
                contentDescription = ctx.getString(R.string.kojiki_ff_token_off, chip.label)
                setOnClickListener { off(g, chip) }
            })
        }
        v.setOnClickListener { if (token && partner(g, chip) == null) openPanel(true) else tap(g, chip) }
        armDrag(v, DragInfo(chip.key, g.key, fromRow = token || g.key == PINNED_ROW, isGroup = false, label = chip.label, help = helpOf(g, chip)))
        return v
    }

    private fun helpOf(g: Group, chip: Chip): String {
        val base =
            chip.help
                ?: when {
                    g.key == STATE -> ctx.getString(R.string.kojiki_ff_help_state, chip.label)
                    g.mode == Mode.SORT -> ctx.getString(R.string.kojiki_ff_help_sort, chip.label)
                    g.mode == Mode.SINGLE -> ctx.getString(R.string.kojiki_ff_help_single, chip.label, g.label)
                    else -> ctx.getString(R.string.kojiki_ff_help_multi, chip.label)
                }
        val other = partner(g, chip)
        if (other != null) {
            return (chip.help?.let { it + "\n\n" } ?: "") + ctx.getString(R.string.kojiki_ff_help_pair, chip.label, other.label) +
                "\n\n" + ctx.getString(R.string.kojiki_ff_help_drag)
        }
        return base + "\n\n" + ctx.getString(R.string.kojiki_ff_help_drag)
    }

    private fun fillRow() {
        middle.removeAllViews()
        val toks = tokens()
        if (toks.isNotEmpty()) {
            for ((g, chip) in toks) middle.addView(chipView(g, chip, on = true, token = true))
            return
        }
        // nothing is on: the pinned filters, thin; a tap switches one on
        val byKey = HashMap<String, Pair<Group, Chip>>()
        for (g in allGroups()) for (chip in g.chips) if (chip.key != g.defaultKey) byKey[chip.key] = g to chip
        val pins = list("pins").mapNotNull { byKey[it] }
        if (pins.isEmpty()) {
            middle.addView(TextView(ctx).apply {
                text = ctx.getString(R.string.kojiki_ff_none_on)
                setTextColor(KojikiDialog.withAlpha(c("filter_text"), 0.55f))
                typeface = typeface(false)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPaddingRelative(dp(8), dp(10), dp(8), dp(10))
            })
            return
        }
        for ((g, chip) in pins) {
            val v = chipView(g, chip, on = false, token = false)
            (v.tag as? DragInfo)?.fromRow = true
            middle.addView(v)
        }
    }

    private fun fillPanel() {
        panel.removeAllViews()
        if (!open) {
            panel.visibility = View.GONE
            return
        }
        panel.visibility = View.VISIBLE
        val radius = KojikiFilterLook.px(ctx, KojikiFilterLook.PANEL_RADIUS)
        val box =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = KojikiFilterLook.Frame(KojikiFilterLook.px(ctx, KojikiFilterLook.PANEL_FRAME), c("filter_panel_frame"), 0f, 0f, radius)
                setPaddingRelative(dp(10), dp(8), dp(10), dp(6))
            }
        box.setOnDragListener(panelDrag)
        panelBox = box
        for (g in allGroups()) box.addView(groupLine(g))
        box.addView(foot())
        panel.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(8), dp(2), dp(8), dp(4))
        })
    }

    private var panelBox: LinearLayout? = null

    private fun groupLine(g: Group): View {
        val color = c(g.role)
        val heading =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(0, dp(4), dp(8), dp(4))
                addView(tinted(g.icon, color, 16).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5) })
                addView(TextView(ctx).apply {
                    text = g.label
                    setTextColor(color)
                    typeface = typeface(true)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    maxLines = 2
                })
            }
        val movable = g.key != STATE && g.mode != Mode.SORT
        heading.tag = DragInfo(g.key, null, fromRow = false, isGroup = true, label = g.label,
            help = ctx.getString(if (movable) R.string.kojiki_ff_help_group else R.string.kojiki_ff_help_group_fixed, g.label))
        heading.setOnTouchListener(downTracker)
        heading.setOnLongClickListener { v ->
            val info = v.tag as DragInfo
            if (movable) startDrag(v.parent as View, info) else help(info.label, info.help)
            true
        }
        val chips: ViewGroup =
            if (wide) FlexboxLayout(ctx).apply { flexWrap = FlexWrap.WRAP }
            else LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        chips.tag = g.key
        chips.setOnDragListener(lineDrag)
        var chosen: View? = null
        for (chip in chipsOf(g)) {
            val on = isOn(g, chip)
            val v = chipView(g, chip, on, token = false)
            if (on) chosen = v
            chips.addView(v)
        }
        val line =
            LinearLayout(ctx).apply {
                orientation = if (wide) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                gravity = if (wide) Gravity.START else Gravity.CENTER_VERTICAL
                tag = g.key
            }
        if (wide) {
            line.addView(heading)
            line.addView(chips, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            line.addView(heading, LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT))
            val hs =
                HorizontalScrollView(ctx).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(chips)
                    KojikiLook.clipSideways(this)
                }
            line.addView(hs, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            // on opening, each line scrolls to its chosen chip
            chosen?.let { c -> hs.post { hs.scrollTo(max(0, c.left - dp(24)), 0) } }
        }
        return line
    }

    private fun foot(): View {
        val row =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(0, dp(6), 0, 0)
            }
        val size =
            footPill(if (wide) ctx.getString(R.string.kojiki_ff_less) else ctx.getString(R.string.kojiki_ff_all),
                if (wide) R.drawable.ic_kojiki_ff_up_chevron else R.drawable.ic_kojiki_qf_fold) {
                wide = !wide
                refresh()
            }
        size.setOnLongClickListener { help(ctx.getString(R.string.kojiki_ff_all), ctx.getString(R.string.kojiki_ff_size_help)); true }
        row.addView(size)
        row.addView(TextView(ctx).apply {
            text = ctx.getString(R.string.kojiki_ff_hint)
            setTextColor(c("filter_help"))
            typeface = typeface(false)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPaddingRelative(dp(8), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val clear =
            footPill(ctx.getString(R.string.kojiki_ff_clear), R.drawable.ic_kojiki_ff_cross) { clearEverything() }
        clear.setOnLongClickListener { help(ctx.getString(R.string.kojiki_ff_clear), ctx.getString(R.string.kojiki_ff_clear_all_help)); true }
        row.addView(clear)
        return row
    }

    private fun footPill(label: String, icon: Int, onClick: () -> Unit): View =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = KojikiFilterLook.Frame(offFrame, c("filter_base"), 0f, 0f)
            setPaddingRelative(dp(8), dp(4), dp(12), dp(4))
            addView(tinted(icon, c("filter_base"), 16).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(4) })
            addView(TextView(ctx).apply {
                text = label
                setTextColor(c("filter_text"))
                typeface = typeface(false)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
            setOnClickListener { onClick() }
        }

    // ---- refresh -------------------------------------------------------------------------------

    /** Re-read everything from the [Spec]: tokens, bar, fold-under, counts. */
    fun refresh() {
        val n = onCount()
        countTv?.let { tv ->
            val cts = spec.counts()
            tv.visibility = if (cts == null || (cts.found == null && cts.total == null)) View.GONE else View.VISIBLE
            if (cts != null) {
                val sb = SpannableStringBuilder()
                if (cts.found != null) {
                    sb.append(cts.found.toString())
                    sb.setSpan(StyleSpan(Typeface.BOLD), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(ForegroundColorSpan(c("filter_text")), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (cts.total != null) {
                    val s = sb.length
                    sb.append(if (cts.found != null) " / ${cts.total}" else cts.total.toString())
                    sb.setSpan(ForegroundColorSpan(c("filter_count_total")), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                tv.text = sb
            }
        }
        clearAll?.visibility = if (n > 1) View.VISIBLE else View.GONE
        sisterBtn?.let { s ->
            val on = spec.sisters()
            s.background = KojikiFilterLook.Frame(if (on) onFrame else offFrame, c("filter_base"), if (on) glow else 0f, pad)
            s.setTextColor(c("filter_base"))
            s.typeface = typeface(on)
        }
        // 族 alone needs nothing to fold out
        foldBtn.visibility = if (spec.states() == null && spec.groups().isEmpty()) View.GONE else View.VISIBLE
        foldBtn.setImageDrawable(
            AppCompatResources.getDrawable(ctx, if (open) R.drawable.ic_kojiki_ff_up_chevron else R.drawable.ic_kojiki_qf_fold)
                ?.mutate()?.also { it.setTint(c("filter_base")) })
        foldBtn.background = KojikiFilterLook.Frame(if (open) onFrame else offFrame, c("filter_base"), 0f, pad)
        val bs = KojikiFilterLook.px(ctx, KojikiFilterLook.BADGE).toInt()
        badge.visibility = if (n > 0) View.VISIBLE else View.GONE
        badge.text = n.toString()
        badge.gravity = Gravity.CENTER
        badge.minWidth = bs
        badge.minHeight = bs
        badge.setTextSize(TypedValue.COMPLEX_UNIT_PX, bs * 0.62f)
        badge.typeface = Typeface.DEFAULT_BOLD
        badge.setTextColor(c("filter_badge_text"))
        badge.setPaddingRelative(dp(3), 0, dp(3), 0)
        badge.background = KojikiFilterLook.Frame(0f, c("filter_badge"), 0f, 0f, -1f, c("filter_badge"))
        bar?.invalidate()
        bar?.requestLayout()
        fillRow()
        fillPanel()
    }

    // ---- help ----------------------------------------------------------------------------------

    /** Held and let go, a control says what it does — with the way to its settings. */
    private fun help(title: String, text: String) {
        KojikiDialog.show(
            ctx, title,
            listOf(
                KojikiDialog.Action(ctx.getString(R.string.kojiki_ff_ui_page), leading = true) {
                    ctx.startActivity(
                        Intent(ctx, KojikiUiActivity::class.java)
                            .putExtra(KojikiUiActivity.EXTRA_SECTION, KojikiUiActivity.SECTION_FILTERS))
                },
                KojikiDialog.Action(ctx.getString(R.string.kojiki_ff_close)))
        ) { box, _ ->
            box.addView(TextView(ctx).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                this.text = text
                textSize = 15f
                setLineSpacing(0f, 1.15f)
                setTextColor(KojikiDialog.textOf(ctx))
            })
        }
    }

    // ---- dragging ------------------------------------------------------------------------------

    private class DragInfo(
        val key: String,
        val groupKey: String?,
        var fromRow: Boolean,
        val isGroup: Boolean,
        val label: String,
        val help: String
    ) {
        var view: View? = null
        var moved = false
        var dropped = false
        var ended = false
    }

    private var downX = 0f
    private var downY = 0f
    private val downTracker =
        View.OnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                downX = e.rawX
                downY = e.rawY
            }
            false
        }

    private fun armDrag(v: View, info: DragInfo) {
        v.tag = info
        v.setOnTouchListener(downTracker)
        v.setOnLongClickListener { startDrag(v, info); true }
    }

    private var dragging: DragInfo? = null

    private fun startDrag(v: View, info: DragInfo) {
        info.view = v
        info.moved = false
        info.dropped = false
        info.ended = false
        dragging = info
        // one short tick the moment the held chip or heading is ready to move (rule "Filters" →
        // Dragging, 白い熊 2026-12-15); a plain tap, and the explanation after a hold without
        // moving, do not vibrate
        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        v.alpha = 0.3f
        v.startDragAndDrop(ClipData.newPlainText("", ""), View.DragShadowBuilder(v), info, 0)
    }

    private fun track(v: View, e: DragEvent) {
        val info = dragging ?: return
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        if (hypot(loc[0] + e.x - downX, loc[1] + e.y - downY) > dp(14)) info.moved = true
    }

    private fun ended() {
        val info = dragging ?: return
        if (info.ended) return
        info.ended = true
        dragging = null
        info.view?.alpha = 1f
        if (!info.moved) {
            help(info.label, info.help)
            return
        }
        if (!info.dropped && info.fromRow && !info.isGroup) {
            // carried out of the row and let go anywhere else: unpinned
            putList("pins", list("pins") - info.key)
        }
        refresh()
    }

    /** Move [moving] inside [parent] to the child slot under (x, y), keeping [fixedFirst] in place. */
    private fun reorderUnder(parent: ViewGroup, moving: View, x: Float, y: Float, fixedFirst: Int) {
        if (moving.parent !== parent) return
        var target = -1
        var best = Float.MAX_VALUE
        for (i in fixedFirst until parent.childCount) {
            val c = parent.getChildAt(i)
            val cx = (c.left + c.right) / 2f
            val cy = (c.top + c.bottom) / 2f
            val dist = if (parent is LinearLayout && parent.orientation == LinearLayout.VERTICAL) abs(y - cy)
                else hypot((x - cx) * 1f, (y - cy) * 2f)
            if (dist < best) { best = dist; target = i }
        }
        val from = parent.indexOfChild(moving)
        if (target < 0 || target == from) return
        parent.removeViewAt(from)
        parent.addView(moving, target)
    }

    private val lineDrag =
        View.OnDragListener { v, e ->
            val info = e.localState as? DragInfo ?: return@OnDragListener false
            val line = v as ViewGroup
            val mine = !info.isGroup && !info.fromRow && info.groupKey == line.tag
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> mine
                DragEvent.ACTION_DRAG_LOCATION -> {
                    track(v, e)
                    val moving = info.view
                    if (mine && moving != null) {
                        reorderUnder(line, moving, e.x, e.y, if (info.groupKey == STATE) 1 else 0)
                    }
                    true
                }
                DragEvent.ACTION_DROP -> {
                    info.dropped = true
                    val keys = (0 until line.childCount).mapNotNull { (line.getChildAt(it).tag as? DragInfo)?.key }
                    putList("order_${info.groupKey}", if (info.groupKey == STATE) keys.drop(1) else keys)
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> { ended(); true }
                else -> true
            }
        }

    private val rowDrag =
        View.OnDragListener { v, e ->
            val info = e.localState as? DragInfo ?: return@OnDragListener false
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> !info.isGroup
                DragEvent.ACTION_DRAG_LOCATION -> {
                    track(v, e)
                    val moving = info.view
                    if (info.fromRow && moving != null && moving.parent === middle) {
                        reorderUnder(middle, moving, e.x, e.y, 0)
                    }
                    true
                }
                DragEvent.ACTION_DROP -> {
                    info.dropped = true
                    if (info.fromRow) {
                        // reordered among the pins
                        val keys = (0 until middle.childCount).mapNotNull { (middle.getChildAt(it).tag as? DragInfo)?.key }
                        if (keys.isNotEmpty() && tokens().isEmpty()) putList("pins", keys)
                    } else if (info.key !in list("pins")) {
                        // carried up into the row: pinned
                        putList("pins", list("pins") + info.key)
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> { ended(); true }
                else -> true
            }
        }

    private val panelDrag =
        View.OnDragListener { v, e ->
            val info = e.localState as? DragInfo ?: return@OnDragListener false
            val box = v as ViewGroup
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_LOCATION -> {
                    track(v, e)
                    val moving = info.view
                    if (info.isGroup && moving != null && moving.parent === box) {
                        // State stays first; Sort by and the foot stay last
                        val first = if (box.getChildAt(0)?.tag == STATE) 1 else 0
                        var last = box.childCount - 1 // the foot
                        if (last > 0 && allGroups().lastOrNull()?.mode == Mode.SORT) last -= 1
                        val from = box.indexOfChild(moving)
                        var target = from
                        var best = Float.MAX_VALUE
                        for (i in first until last) {
                            val c = box.getChildAt(i)
                            val dist = abs(e.y - (c.top + c.bottom) / 2f)
                            if (dist < best) { best = dist; target = i }
                        }
                        if (target != from && target in first until last) {
                            box.removeViewAt(from)
                            box.addView(moving, target)
                        }
                    }
                    true
                }
                DragEvent.ACTION_DROP -> {
                    if (info.isGroup) {
                        info.dropped = true
                        val keys = (0 until box.childCount).mapNotNull { box.getChildAt(it).tag as? String }
                            .filter { k -> k != STATE && allGroups().firstOrNull { it.key == k }?.mode != Mode.SORT }
                        putList("groups", keys)
                    } else if (info.fromRow) {
                        // carried back down: unpinned (it stays in its group)
                        info.dropped = true
                        putList("pins", list("pins") - info.key)
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> { ended(); true }
                else -> true
            }
        }

    private val anywhereDrag =
        View.OnDragListener { v, e ->
            if (e.localState !is DragInfo) return@OnDragListener false
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_LOCATION -> { track(v, e); true }
                DragEvent.ACTION_DRAG_ENDED -> { ended(); true }
                else -> true
            }
        }

    // ---- the share bar -------------------------------------------------------------------------

    /**
     * A thin bar of rounded segments, one per state, each as wide as its share, in its state's
     * colour. A tap chooses the state, a tap on the chosen one goes back to "All"; the chosen
     * segment is thicker and glows, the others dim. Held, a segment shows a bubble with its icon,
     * name and count. A segment has a smallest width, so that a state of four items can be hit.
     */
    private inner class ShareBar : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val segs = ArrayList<Pair<Chip, RectF>>()
        private val handler = Handler(Looper.getMainLooper())
        private var held: Chip? = null
        private var bubble: PopupWindow? = null
        private var downChip: Chip? = null

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null) // the glow of a filled rect wants a software layer
        }

        private fun states() = spec.states()?.drop(1)?.filter { (it.count ?: 0) > 0 } ?: emptyList()

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val h = KojikiFilterLook.px(ctx, KojikiFilterLook.BAR_ON) + 2 * glow + dp(8)
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h.toInt())
        }

        private fun layoutSegs() {
            segs.clear()
            val st = states()
            if (st.isEmpty()) return
            val gap = dp(3).toFloat()
            val minW = KojikiFilterLook.px(ctx, KojikiFilterLook.SEG_MIN)
            val avail = width - 2 * glow - gap * (st.size - 1)
            val total = st.sumOf { it.count ?: 0 }.toFloat()
            val raw = st.map { (it.count ?: 0) / total * avail }
            val small = raw.map { it < minW }
            val fixed = small.count { it } * minW
            val bigSum = raw.filterIndexed { i, _ -> !small[i] }.sum()
            val scale = if (bigSum > 0f) (avail - fixed) / bigSum else 1f
            var x = glow
            val cy = height / 2f
            for ((i, chip) in st.withIndex()) {
                val w = if (small[i]) minW else raw[i] * scale
                segs.add(chip to RectF(x, cy, x + w, cy))
                x += w + gap
            }
        }

        override fun onDraw(canvas: Canvas) {
            layoutSegs()
            val chosen = spec.chosenState()
            val all = chosen == null || chosen == spec.states()?.firstOrNull()?.key
            val h = KojikiFilterLook.px(ctx, KojikiFilterLook.BAR)
            val hOn = KojikiFilterLook.px(ctx, KojikiFilterLook.BAR_ON)
            val dim = KojikiFilterLook.get(ctx, KojikiFilterLook.DIM) / 100f
            val cy = height / 2f
            for ((chip, r) in segs) {
                val isChosen = chip.key == chosen
                val hh = if (isChosen) hOn else h
                rect.set(r.left, cy - hh / 2f, r.right, cy + hh / 2f)
                val col = c(chip.role)
                paint.color = if (all || isChosen) col else KojikiDialog.withAlpha(col, dim)
                if (isChosen && glow > 0f) paint.setShadowLayer(glow, 0f, 0f, col) else paint.clearShadowLayer()
                canvas.drawRoundRect(rect, hh / 2f, hh / 2f, paint)
            }
            paint.clearShadowLayer()
        }

        private fun chipAt(x: Float): Chip? {
            if (segs.isEmpty()) layoutSegs()
            var best: Chip? = null
            var bd = Float.MAX_VALUE
            for ((chip, r) in segs) {
                val dist = if (x < r.left) r.left - x else if (x > r.right) x - r.right else 0f
                if (dist < bd) { bd = dist; best = chip }
            }
            return best
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    downChip = chipAt(e.x)
                    held = null
                    val chip = downChip
                    val x = e.x
                    handler.postDelayed({ if (chip != null) { held = chip; showBubble(chip, x) } }, 400)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (held != null) {
                        val chip = chipAt(e.x)
                        if (chip != null && chip != held) { held = chip; showBubble(chip, e.x) }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacksAndMessages(null)
                    if (held == null) {
                        downChip?.let { chip ->
                            val st = spec.states() ?: return true
                            spec.chooseState(if (spec.chosenState() == chip.key) st.first().key else chip.key)
                            refresh()
                        }
                    }
                    held = null
                    bubble?.dismiss()
                    bubble = null
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacksAndMessages(null)
                    held = null
                    bubble?.dismiss()
                    bubble = null
                    return true
                }
            }
            return super.onTouchEvent(e)
        }

        private fun showBubble(chip: Chip, x: Float) {
            bubble?.dismiss()
            val col = c(chip.role)
            val content =
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = KojikiFilterLook.Frame(onFrame, col, 0f, 0f, -1f, KojikiDialog.backgroundOf(ctx))
                    setPaddingRelative(dp(10), dp(4), dp(12), dp(4))
                    if (chip.icon != 0) addView(tinted(chip.icon, col, 16).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5) })
                    addView(TextView(ctx).apply {
                        text = "${chip.label}  ${chip.count ?: ""}"
                        setTextColor(c("filter_text"))
                        typeface = typeface(true)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    })
                }
            content.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val p = PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false)
            p.isTouchable = false
            val xOff = (x - content.measuredWidth / 2f).toInt().coerceIn(0, max(0, width - content.measuredWidth))
            p.showAsDropDown(this, xOff, -height - content.measuredHeight - dp(2))
            bubble = p
        }
    }

    companion object {
        private const val PREFS = "kojiki_ui"
        private const val KEY_PREFIX = "kj_filter_"
        private const val SEP = "\u0001"
        private const val STATE = "__state"
        private const val PINNED_ROW = "__row"

        /**
         * Put the head into [headHost] (emptied first; its old children stay in memory, so the
         * screen's own code may still touch them) and hang the fold-under above [list]. Without a
         * list the fold-under sits under the row.
         */
        fun install(context: Context, spec: Spec, headHost: ViewGroup, list: View?): KojikiFilterHead {
            val h = KojikiFilterHead(context, spec)
            h.build()
            headHost.removeAllViews()
            // the screen's old search card: keep it as a plain holder — no frame, no card padding
            if (headHost is com.google.android.material.card.MaterialCardView) {
                headHost.setTag(R.id.kojiki_keep_stroke, true)
                headHost.strokeWidth = 0
                headHost.radius = 0f
                headHost.setContentPadding(0, 0, 0, 0)
            }
            headHost.addView(h.view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            h.view.setOnDragListener(h.anywhereDrag)
            if (!h.hasFilters) {
                // nothing to fold out
            } else if (list != null && list.parent is ViewGroup) {
                h.wrapList(list)
            } else {
                h.view.addView(h.panel)
            }
            h.refresh()
            return h
        }

        /** A state of a log screen ("All", allowed, maybe blocked, blocked): its chip with colour and icon. */
        fun stateChip(context: Context, key: String, kind: String, label: String, count: Int?, opposite: String? = null): Chip {
            val (icon, role) =
                when (kind) {
                    "allowed" -> R.drawable.ic_kojiki_qf_allowed to "filter_allowed"
                    "blocked" -> R.drawable.ic_kojiki_qf_blocked to "filter_blocked"
                    "maybe" -> R.drawable.ic_kojiki_ff_maybe to "filter_maybe"
                    "bypassed" -> R.drawable.ic_kojiki_qf_bypass to "filter_bypassed"
                    "excluded" -> R.drawable.ic_kojiki_qf_excluded to "filter_excluded"
                    "warning" -> R.drawable.ic_kojiki_ff_warning to "filter_blocked"
                    else -> R.drawable.ic_kojiki_qf_all to "filter_base"
                }
            return Chip(key, label, icon, role, count, opposite = opposite)
        }

        /** "Reset filter order" on the UI page: every screen's chip and group order and its pins. */
        fun resetOrders(context: Context) {
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val e = p.edit()
            for (key in p.all.keys) {
                if (!key.startsWith(KEY_PREFIX) || key.startsWith("kj_filter_m_")) continue
                if (key.endsWith("_groups") || key.endsWith("_pins") || key.contains("_order_")) e.remove(key)
            }
            e.apply()
        }
    }

    /**
     * The list goes into a [CoordinatorLayout] with the fold-under in an [AppBarLayout] above it:
     * the fold-under scrolls away with the list and comes back as soon as the list is scrolled up.
     * The wrapper takes the list's place, layout parameters and id (so the screen's other views keep
     * their places relative to it); the list gets a fresh id.
     */
    private fun wrapList(list: View) {
        val parent = list.parent as ViewGroup
        val idx = parent.indexOfChild(list)
        val lp = list.layoutParams
        parent.removeViewAt(idx)
        val coord = CoordinatorLayout(ctx)
        if (list.id != View.NO_ID) {
            coord.id = list.id
            list.id = View.generateViewId()
        }
        parent.addView(coord, idx, lp)
        val ab =
            AppBarLayout(ctx).apply {
                setBackgroundColor(Color.TRANSPARENT)
                stateListAnimator = null
                elevation = 0f
                tag = CustomUi.NO_RESTYLE_TAG
            }
        val scrolled =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        ab.addView(
            scrolled,
            AppBarLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                scrollFlags = AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
            })
        coord.addView(ab, CoordinatorLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        coord.addView(
            list,
            CoordinatorLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                behavior = AppBarLayout.ScrollingViewBehavior()
            })
        coord.setOnDragListener(anywhereDrag)
        appBar = ab
        panelHost = coord
    }

    /**
     * Pulling [list] down at its top runs [onPull]; the caller ends the turning disc by setting
     * `isRefreshing = false`. Call after [install] was given the same list. The disc sits between
     * the list and the [CoordinatorLayout] and passes the nested scroll on, so a pull first brings
     * the fold-under back and only then draws the disc.
     */
    fun pullToRefresh(list: View, onPull: () -> Unit): SwipeRefreshLayout {
        val parent = list.parent as ViewGroup
        val idx = parent.indexOfChild(list)
        val lp = list.layoutParams
        parent.removeViewAt(idx)
        val pull = SwipeRefreshLayout(ctx)
        // the base theme gives every view fitsSystemWindows: the bars' heights would become padding
        pull.fitsSystemWindows = false
        for (i in 0 until pull.childCount) {
            pull.getChildAt(i).fitsSystemWindows = false
            pull.getChildAt(i).tag = CustomUi.NO_RESTYLE_TAG
        }
        pull.setColorSchemeColors(c("filter_pull"))
        pull.setProgressBackgroundColorSchemeColor(c("filter_pull_ground"))
        pull.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        parent.addView(pull, idx, lp)
        pull.setOnRefreshListener { onPull() }
        return pull
    }

    /** A hint known only later (an app's name, read off the database). */
    fun setHint(h: String) {
        search?.hint = h
    }

    /** Refresh the counts whenever [adapter]'s content changes (its itemCount is the found count). */
    fun watch(adapter: androidx.recyclerview.widget.RecyclerView.Adapter<*>) {
        var queued = false
        val again = Runnable { queued = false; refresh() }
        adapter.registerAdapterDataObserver(object : androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
            private fun bump() {
                if (queued) return
                queued = true
                view.postDelayed(again, 150)
            }
            override fun onChanged() = bump()
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = bump()
            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = bump()
        })
    }

    /** Set the search text from the screen (a restored state), without echoing it back. */
    fun setQuery(q: String) {
        val et = search ?: return
        if (et.text.toString() != q) et.setText(q)
    }
}
