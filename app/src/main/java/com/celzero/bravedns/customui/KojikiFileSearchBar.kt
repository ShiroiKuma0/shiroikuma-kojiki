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
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.celzero.bravedns.R
import com.google.android.flexbox.FlexboxLayout

/**
 * Fork (白い熊 考直): the search of the file dialog — the field, the line of pills that say how it is read
 * (Name · Tags · Regular expression · How to search), the tag suggestions, and the two panels that open
 * under them. After 白い熊 書類管理's `SkFileDialogSearch`; what the words mean is [SkTagQuery]'s.
 */
@SuppressLint("ViewConstructor")
class KojikiFileSearchBar(context: Context, private val host: Host) : LinearLayout(context) {

    interface Host {
        fun onQuery(query: String, regex: Boolean)
        fun onEnd()
        fun onInfo()
        fun onAllTags()
        /** What is open under the pills belongs to the way of searching, and that is another one now. */
        fun onWayChanged()
    }

    enum class Way { NAME, TAGS, REGEX }

    private companion object {
        const val SUGGESTIONS_MOST = 20
        const val TAGS_MOST = 150
    }

    private val edit = EditText(context)
    private val name = pill()
    private val tags = pill()
    private val regexPill = pill()
    private val info = pill()
    private val allTags = pill()
    private val error = text("", 14f, "file_error")
    private val suggestionLine = KojikiLook.line(context)
    private val suggestionScroll = HorizontalScrollView(context)
    private val suggestions = KojikiLook.line(context)

    var regex = false
        private set
    private var shownWay = Way.NAME
    // the tags of a query that was switched back to Name, for a second thought
    private var dropped = ""
    private var filling = false

    var found: KojikiFileSearch.AllTags? = null
        set(value) {
            field = value
            suggest()
        }
    var infoOpen = false
        set(value) {
            field = value
            stylePills()
        }
    var tagsOpen = false
        set(value) {
            field = value
            stylePills()
        }

    val query: String get() = edit.text.toString()
    val way: Way
        get() = when {
            regex -> Way.REGEX
            SkTagQuery.divider(query) != null -> Way.TAGS
            else -> Way.NAME
        }

    init {
        orientation = VERTICAL
        setPaddingRelative(dp(14f), 0, dp(14f), 0)
        val field = KojikiLook.line(context)
        field.background = GradientDrawable().apply {
            cornerRadius = dp(100f).toFloat()
            setColor(color("file_ground"))
            setStroke(dp(1.25f), color("file_field_frame"))
        }
        field.setPaddingRelative(dp(12f), 0, dp(4f), 0)
        field.addView(
            ImageView(context).apply { setImageDrawable(KojikiPills.icon(context, R.drawable.ic_kojiki_ff_search, "file_field_text", 19)) },
            LayoutParams(dp(19f), dp(19f)).apply { marginEnd = dp(8f) })
        KojikiFileViews.edit(edit, 16f)
        edit.setPaddingRelative(0, dp(7f), 0, dp(7f))
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        edit.typeface = KojikiLook.face(context, false)
        edit.imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        edit.setHint(R.string.kojiki_fd_search_hint)
        edit.setHintTextColor(color("file_info"))
        edit.setOnEditorActionListener { _, _, _ -> stopTyping(); true }
        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable) {
                colorTags(s)
                if (!filling) changed()
            }
        })
        field.addView(edit, LayoutParams(0, WRAP_CONTENT, 1f))
        field.addView(
            KojikiFileViews.tool(context, R.drawable.ic_kojiki_ff_cross, "file_field_text", 18, R.string.kojiki_fd_search_clear) {
                if (query.isEmpty()) host.onEnd() else setQuery("")
            }, LayoutParams(dp(38f), dp(38f)))
        addView(field, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        name.setOnClickListener { useName() }
        tags.setOnClickListener { useTags() }
        regexPill.setOnClickListener { if (!regex) { regex = true; colorTags(edit.text); changed() } }
        info.setOnClickListener { host.onInfo() }
        allTags.setOnClickListener { host.onAllTags() }
        val pills = KojikiLook.flow(context)
        for (p in listOf(name, tags, regexPill, info)) flowAdd(pills, p, 5f)
        addView(pills, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(5f) })

        suggestionScroll.isHorizontalScrollBarEnabled = false
        suggestionScroll.addView(suggestions)
        KojikiLook.clipSideways(suggestionScroll)
        suggestionLine.addView(suggestionScroll, LayoutParams(0, WRAP_CONTENT, 1f))
        suggestionLine.addView(allTags, KojikiLook.wrap().apply { marginStart = dp(5f) })
        addView(suggestionLine, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        error.setPaddingRelative(dp(4f), 0, dp(4f), 0)
        error.visibility = View.GONE
        addView(error, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        // the space above the path; the flow of pills brings 5 dp of its own
        addView(View(context), LayoutParams(MATCH_PARENT, dp(3f)))
        updateWay()
    }

    private fun dp(v: Float) = KojikiLook.dp(context, v)
    private fun color(role: String) = KojikiRoles.color(context, role)
    private fun text(s: CharSequence, sp: Float, role: String, bold: Boolean = false) = KojikiLook.text(context, s, sp, color(role), bold)
    private fun pill(): TextView = KojikiLook.text(context, "", 14f, color("button_label")).apply { maxLines = 1; gravity = Gravity.CENTER_VERTICAL }

    private fun flowAdd(flow: FlexboxLayout, v: View, gap: Float) =
        flow.addView(v, FlexboxLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(gap); bottomMargin = dp(gap) })

    /** Take up a search: a new one, or the one that was there before the screen was turned. */
    fun begin(query: String, regex: Boolean) {
        filling = true
        this.regex = regex
        dropped = ""
        edit.setText(query)
        edit.setSelection(edit.length())
        filling = false
        setError(null)
        updateWay()
    }

    fun startTyping() {
        edit.requestFocus()
        edit.post {
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(edit, 0)
        }
    }

    fun stopTyping() {
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
        edit.clearFocus()
    }

    fun setQuery(q: String) {
        edit.setText(q)
        edit.setSelection(edit.length())
    }

    fun setError(why: String?) {
        error.text = why
        error.visibility = if (why.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    private fun changed() {
        updateWay()
        host.onQuery(query, regex)
    }

    private fun updateWay() {
        stylePills()
        suggest()
        if (way != shownWay) {
            shownWay = way
            host.onWayChanged()
        }
    }

    private fun useName() {
        regex = false
        val (before, after) = SkTagTyping.split(query)
        if (after.isNotEmpty()) {
            dropped = after
            setQuery(before)
        } else {
            colorTags(edit.text)
            changed()
        }
    }

    private fun useTags() {
        if (way == Way.TAGS) return
        regex = false
        if (SkTagQuery.divider(query) != null) {
            colorTags(edit.text)
            changed()
        } else {
            val q = if (dropped.isNotEmpty()) query + dropped else SkTagTyping.withDivider(query)
            dropped = ""
            setQuery(q)
        }
    }

    private class TagColor(color: Int) : ForegroundColorSpan(color)
    private class TagBold : StyleSpan(Typeface.BOLD)

    // from " -- " on the text is bold and in the colour of the tags
    private fun colorTags(s: Editable) {
        s.getSpans(0, s.length, TagColor::class.java).forEach { s.removeSpan(it) }
        s.getSpans(0, s.length, TagBold::class.java).forEach { s.removeSpan(it) }
        if (regex) return
        val start = SkTagQuery.divider(s.toString())?.first ?: return
        for (span in listOf(TagColor(color("file_tag")), TagBold())) s.setSpan(span, start, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    // ---- pills and chips -----------------------------------------------------------------------

    private fun stylePills() {
        val way = way
        style(name, "Aa", "file_sign_name", R.string.kojiki_fd_way_name, way == Way.NAME)
        style(tags, "--", "file_tag", R.string.kojiki_fd_way_tags, way == Way.TAGS)
        style(regexPill, "^…$", "file_sign_regex", R.string.kojiki_fd_way_regex, way == Way.REGEX)
        style(info, null, "file_sign_help", R.string.kojiki_fd_way_info, infoOpen)
        KojikiLook.startIcon(info, R.drawable.ic_kojiki_fd_book, "file_sign_help", 18, gap = 5f)
        style(allTags, null, "file_tag", R.string.kojiki_fd_all_tags, tagsOpen)
        allTags.setCompoundDrawablesRelative(null, null, KojikiPills.icon(context, R.drawable.ic_kojiki_fd_drop_down, "button_label", 16), null)
        allTags.setPaddingRelative(dp(11f), dp(5f), dp(7f), dp(5f))
    }

    // the sign in its colour stands where another pill has its icon
    private fun style(pill: TextView, sign: String?, role: String, label: Int, on: Boolean) {
        val s = SpannableStringBuilder()
        if (sign != null) {
            s.append(sign)
            s.setSpan(ForegroundColorSpan(color(role)), 0, sign.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(StyleSpan(Typeface.BOLD), 0, sign.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.append(" ")
        }
        pill.text = s.append(context.getString(label))
        pill.background = KojikiPills.pill(context, main = on)
        pill.setPaddingRelative(dp(11f), dp(5f), dp(11f), dp(5f))
        pill.typeface = KojikiLook.face(context, on)
        pill.isSelected = on
    }

    // the tags that begin with the word being typed; the most used ones while there is none
    private fun suggest() {
        val shown = way == Way.TAGS
        suggestionLine.visibility = if (shown) View.VISIBLE else View.GONE
        if (!shown) return
        val list = found?.list.orEmpty()
        val q = query
        val word = SkTags.fold(SkTagTyping.word(q))
        fun begins(tag: String): Boolean {
            val folded = SkTags.fold(tag)
            // "227" offers "[227]", "2019" offers "(2019)"
            return folded.startsWith(word) || folded.trimStart('[', '(').startsWith(word)
        }
        val listed = list.associateBy { it.name }
        val counted = found?.let { it.codes + it.years + it.words }.orEmpty().sortedByDescending { it.second }
        val there = counted.mapTo(HashSet()) { it.first }
        val terms = SkTagTyping.terms(q)
        val fitting = (counted + list.filter { it.name !in there }.map { it.name to 0 }).asSequence().filter { (tag, _) ->
            if (word.isEmpty()) tag !in terms
            else begins(tag) || listed[tag]?.also.orEmpty().any { SkTags.fold(it).startsWith(word) }
        }.take(SUGGESTIONS_MOST).toList()
        suggestions.removeAllViews()
        for ((tag, count) in fitting) {
            suggestions.addView(
                chip(tag, listed[tag], count, false) { setQuery(SkTagTyping.complete(query, tag)) },
                KojikiLook.wrap().apply { marginEnd = dp(5f) })
        }
        suggestionScroll.scrollTo(0, 0)
    }

    // a tag, a word of the list that finds it, and in how many names it stands
    private fun chip(tag: String, listed: SkTag?, count: Int, on: Boolean, onTap: () -> Unit): TextView {
        val s = SpannableStringBuilder(tag)
        fun more(what: String, role: String) {
            val start = s.length
            s.append(" ").append(what)
            s.setSpan(ForegroundColorSpan(color(role)), start, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        listed?.also?.firstOrNull()?.let { more(it, "file_info") }
        if (count > 0) more(count.toString(), "file_tag")
        return text(s, 14f, "file_text", bold = on).apply {
            maxLines = 1
            background = frame(on)
            setPaddingRelative(dp(11f), dp(5f), dp(11f), dp(5f))
            isSelected = on
            setOnClickListener { onTap() }
        }
    }

    private fun frame(on: Boolean): RippleDrawable {
        val shape = GradientDrawable().apply {
            cornerRadius = dp(100f).toFloat()
            setColor(color("file_ground"))
            setStroke(dp(if (on) 3f else 1.25f), color("file_tag"))
        }
        return RippleDrawable(ColorStateList.valueOf(KojikiRoles.al(color("file_tag"), 0.3f)), shape, null)
    }

    // ---- the panels ----------------------------------------------------------------------------

    /** "All tags": what is chosen, the groups of the tag list, then codes, years and the other tags. */
    fun tagPanel(onClose: () -> Unit, onChanged: () -> Unit): Panel {
        val content = KojikiLook.column(context)
        val list = found?.list.orEmpty()
        val listed = list.associateBy { it.name }
        val counts = HashMap<String, Int>()
        listOfNotNull(found?.codes, found?.years, found?.words).forEach { l -> l.forEach { (t, n) -> counts[t] = n } }
        val q = query

        fun group(title: String, names: List<String>, raw: Boolean = false) {
            if (names.isEmpty()) return
            content.addView(heading(title))
            val flow = KojikiLook.flow(context)
            for (tag in names) {
                val terms = if (raw) listOf(tag) else SkTagTyping.termsOf(q, tag, list)
                flowAdd(flow, chip(tag, listed[tag], counts[tag] ?: 0, terms.isNotEmpty()) {
                    setQuery(if (terms.isNotEmpty()) SkTagTyping.remove(query, terms) else SkTagTyping.add(query, tag))
                    onChanged()
                }, 6f)
            }
            content.addView(flow, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        // as they are written in the field, "-" and "|" included
        group(context.getString(R.string.kojiki_fd_tags_chosen), SkTagTyping.terms(q), raw = true)
        val word = context.getString(R.string.kojiki_fd_way_tags)
        for ((title, of) in list.groupBy { it.group }) group(title.ifEmpty { word }, of.map { it.name })
        fun most(l: List<Pair<String, Int>>?) = l.orEmpty().map { it.first }.filter { it !in listed }.take(TAGS_MOST)
        group(context.getString(R.string.kojiki_fd_codes), most(found?.codes))
        group(context.getString(R.string.kojiki_fd_years), most(found?.years))
        group(if (list.isEmpty()) word else context.getString(R.string.kojiki_fd_tags_not_listed), most(found?.words))
        return Panel(context, context.getString(R.string.kojiki_fd_tags_title), context.getString(R.string.kojiki_fd_tags_help), content, onClose)
    }

    /** The info of the way in use. [wide]: the explanation stands beside its example, else under it. */
    fun infoPanel(wide: Boolean, onClose: () -> Unit): Panel {
        val content = KojikiLook.column(context)
        fun paragraph(res: Int, role: String = "file_label") =
            content.addView(text(context.getString(res), 14f, role).apply { setPaddingRelative(0, dp(2f), 0, 0) })

        fun row(head: View, says: Int) {
            val row = if (wide) KojikiLook.line(context) else KojikiLook.column(context)
            row.setPaddingRelative(0, dp(3f), 0, dp(3f))
            val box = KojikiLook.line(context).apply { addView(head, KojikiLook.wrap()) }
            row.addView(box, LayoutParams(if (wide) dp(210f) else MATCH_PARENT, WRAP_CONTENT))
            row.addView(
                text(context.getString(says), 14f, "file_label"),
                if (wide) LayoutParams(0, WRAP_CONTENT, 1f)
                else LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(11f); topMargin = dp(2f) })
            content.addView(row, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        fun signs(vararg all: Pair<String, Int>) {
            content.addView(heading(context.getString(R.string.kojiki_fd_info_signs)))
            for ((sign, says) in all) row(text(sign, 14f, "file_tag", bold = true).apply { setPaddingRelative(dp(11f), 0, dp(11f), 0) }, says)
        }

        fun examples(vararg all: Pair<String, Int>) {
            content.addView(heading(context.getString(R.string.kojiki_fd_info_examples)))
            for ((example, says) in all) {
                val p = text(example, 14f, "file_tag", bold = true).apply {
                    maxLines = 1
                    background = frame(false)
                    setPaddingRelative(dp(11f), dp(4f), dp(11f), dp(4f))
                    setOnClickListener { onClose(); setQuery(example) }
                }
                row(p, says)
            }
        }

        val title = when (way) {
            Way.NAME -> {
                paragraph(R.string.kojiki_fd_info_name)
                paragraph(R.string.kojiki_fd_info_name_1)
                paragraph(R.string.kojiki_fd_info_name_2)
                R.string.kojiki_fd_info_name_title
            }
            Way.TAGS -> {
                paragraph(R.string.kojiki_fd_info_tags)
                paragraph(R.string.kojiki_fd_info_tags_form)
                examples(
                    "sumo -- 相撲" to R.string.kojiki_fd_info_tags_1, "-- [227]" to R.string.kojiki_fd_info_tags_2,
                    "-- 2019" to R.string.kojiki_fd_info_tags_3, "-- 相撲 歴史" to R.string.kojiki_fd_info_tags_4,
                    "-- 相撲|歴史" to R.string.kojiki_fd_info_tags_5, "-- 相撲 -歴史" to R.string.kojiki_fd_info_tags_6,
                    "--" to R.string.kojiki_fd_info_tags_7)
                content.addView(View(context), LayoutParams(MATCH_PARENT, dp(8f)))
                paragraph(R.string.kojiki_fd_info_tags_list, "file_info")
                paragraph(R.string.kojiki_fd_info_tags_without, "file_info")
                R.string.kojiki_fd_info_tags_title
            }
            Way.REGEX -> {
                paragraph(R.string.kojiki_fd_info_regex)
                signs(
                    ".   .*" to R.string.kojiki_fd_info_regex_1, "^   $" to R.string.kojiki_fd_info_regex_2,
                    "[abc]   [0-9]   \\d" to R.string.kojiki_fd_info_regex_3, "*   +   ?   {4}" to R.string.kojiki_fd_info_regex_4,
                    "a|b   ( )" to R.string.kojiki_fd_info_regex_5, "\\.   \\[   \\(" to R.string.kojiki_fd_info_regex_6)
                examples(
                    "\\.pdf$" to R.string.kojiki_fd_info_regex_7, "^IMG_2026" to R.string.kojiki_fd_info_regex_8,
                    "\\.(jpg|png)$" to R.string.kojiki_fd_info_regex_9, "\\[227\\]" to R.string.kojiki_fd_info_regex_10)
                R.string.kojiki_fd_info_regex_title
            }
        }
        return Panel(context, context.getString(title), null, content, onClose)
    }

    private fun heading(s: String): TextView = text(s, 13f, "file_info", bold = true).apply { setPaddingRelative(dp(2f), dp(10f), 0, dp(4f)) }

    /** A card with a title and ✕; what it holds scrolls when the room is short. */
    class Panel(context: Context, title: String, help: String?, content: View, onClose: () -> Unit) : LinearLayout(context) {
        val scroll = ScrollView(context)

        init {
            fun dp(v: Float) = KojikiLook.dp(context, v)
            orientation = VERTICAL
            isClickable = true // touches do not go through to what lies under the card
            background = GradientDrawable().apply {
                cornerRadius = dp(16f).toFloat()
                setColor(KojikiRoles.color(context, "file_ground"))
                setStroke(dp(1.5f), KojikiRoles.color(context, "file_frame"))
            }
            setPaddingRelative(dp(1.5f), dp(1.5f), dp(1.5f), dp(1.5f))
            clipToOutline = true
            val head = KojikiLook.line(context).apply { setPaddingRelative(dp(14f), dp(4f), dp(4f), 0) }
            val texts = KojikiLook.column(context)
            texts.addView(KojikiLook.text(context, title, 19f, KojikiRoles.color(context, "file_title"), bold = true))
            if (help != null) texts.addView(KojikiLook.text(context, help, 13f, KojikiRoles.color(context, "file_info")))
            head.addView(texts, LayoutParams(0, WRAP_CONTENT, 1f))
            head.addView(
                KojikiFileViews.tool(context, R.drawable.ic_kojiki_ff_cross, "file_tool", 24, R.string.kojiki_fd_close, onClose),
                LayoutParams(dp(44f), dp(44f)))
            addView(head, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            content.setPaddingRelative(dp(14f), 0, dp(14f), dp(14f))
            scroll.addView(content)
            addView(scroll, LayoutParams(MATCH_PARENT, 0, 1f))
        }
    }
}

/** The small views that the parts of the file dialog share. */
internal object KojikiFileViews {
    /** An icon to tap; its caller gives the place it takes. */
    fun tool(context: Context, icon: Int, role: String, size: Int, says: Int, onTap: () -> Unit): ImageView =
        ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER
            setImageDrawable(sized(context, icon, role, size))
            background = RippleDrawable(ColorStateList.valueOf(KojikiRoles.al(KojikiRoles.color(context, role), 0.3f)), null, null)
            contentDescription = context.getString(says)
            setOnClickListener { onTap() }
        }

    /** An icon that is as large as asked also inside an [ImageView], which goes by the intrinsic size. */
    fun sized(context: Context, icon: Int, role: String, size: Int): android.graphics.drawable.Drawable? {
        val d = KojikiPills.icon(context, icon, role, size) ?: return null
        val px = KojikiLook.dp(context, size.toFloat())
        return android.graphics.drawable.LayerDrawable(arrayOf(d)).apply { setLayerSize(0, px, px) }
    }

    /** A bare field on a box drawn by its caller. */
    fun edit(e: EditText, sp: Float) {
        val ink = KojikiRoles.color(e.context, "file_field_text")
        e.fitsSystemWindows = false
        e.background = null
        e.isSingleLine = true
        e.includeFontPadding = false
        e.textSize = sp
        e.setTextColor(ink)
        e.highlightColor = KojikiRoles.al(ink, 0.3f)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            e.textCursorDrawable = GradientDrawable().apply { setColor(ink); setSize(KojikiLook.dp(e.context, 2f), 0) }
        }
    }
}
