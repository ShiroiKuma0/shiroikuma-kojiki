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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.LineHeightSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Every line exactly [px] high, whatever font a name falls back to. */
private class ExactLine(private val px: Int) : LineHeightSpan {
    override fun chooseHeight(t: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val high = fm.descent - fm.ascent
        if (high <= 0) return
        fm.descent = (fm.descent * (px.toFloat() / high)).roundToInt()
        fm.ascent = fm.descent - px
        fm.top = fm.ascent
        fm.bottom = fm.descent
    }
}

/**
 * Fork (白い熊 考直): the list of the file dialog in its five looks — the open directory, or the results
 * of a search under a heading for each directory. The measures are 白い熊's ("make it tight"): none is
 * made larger without asking.
 */
class KojikiFileList(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: Host
) : RecyclerView.Adapter<KojikiFileList.Holder>() {

    interface Host {
        val form: KojikiFiles.Form
        /** Whether a file can be taken by the place that asks. */
        fun fits(entry: KojikiFiles.Entry): Boolean
        fun isMarked(entry: KojikiFiles.Entry): Boolean
        fun tap(entry: KojikiFiles.Entry)
        fun enter(directory: String)
    }

    private sealed class Item {
        class Heading(val directory: String, val count: Int) : Item()
        class Of(val entry: KojikiFiles.Entry) : Item()
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        lateinit var body: View
        lateinit var icon: ImageView
        lateinit var name: TextView
        var info: TextView? = null
        var pictureBox: View? = null
        var making: Job? = null
    }

    private companion object {
        const val HEADING = 100
    }

    private var items: List<Item> = emptyList()
    var look = KojikiFiles.Look.COLUMNS
        private set
    /** On a narrow panel a compact line has room for the name and the size only. */
    private var wide = false

    private fun dp(v: Float) = KojikiLook.dp(context, v)
    private fun color(role: String) = KojikiRoles.color(context, role)
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)

    @SuppressLint("NotifyDataSetChanged")
    fun setLook(look: KojikiFiles.Look, wide: Boolean) {
        if (this.look == look && this.wide == wide) return
        this.look = look
        this.wide = wide
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun showDirectory(entries: List<KojikiFiles.Entry>) {
        items = entries.map { Item.Of(it) }
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun showResults(groups: List<Pair<String, List<KojikiFiles.Entry>>>) {
        items = groups.flatMap { (d, list) -> listOf(Item.Heading(d, list.size)) + list.map { Item.Of(it) } }
        notifyDataSetChanged()
    }

    fun entries(): List<KojikiFiles.Entry> = items.mapNotNull { (it as? Item.Of)?.entry }

    fun isHeading(position: Int): Boolean = items.getOrNull(position) is Item.Heading

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = if (isHeading(position)) HEADING else look.ordinal

    // ---- building ------------------------------------------------------------------------------

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        when (viewType) {
            HEADING -> heading()
            KojikiFiles.Look.COMPACT.ordinal -> compact()
            KojikiFiles.Look.TILES.ordinal -> tile(large = false)
            KojikiFiles.Look.LARGE_TILES.ordinal -> tile(large = true)
            else -> row()
        }.also { it.itemView.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT) }

    private fun text(sp: Float, role: String): TextView = KojikiLook.text(context, "", sp, color(role))

    private fun put(v: TextView, text: String, line: Float) {
        v.text = SpannableString(text).apply {
            val px = (line * context.resources.displayMetrics.scaledDensity).roundToInt()
            setSpan(ExactLine(px), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** The part of an entry that is tapped and marked: 12 dp corners, a ripple inside them. */
    private fun touch(v: View) {
        val mask = GradientDrawable().apply { cornerRadius = dp(12f).toFloat(); setColor(Color.WHITE) }
        v.background = RippleDrawable(ColorStateList.valueOf(KojikiRoles.al(color("file_text"), 0.3f)), null, mask)
    }

    private fun heading(): Holder {
        val line = KojikiLook.line(context).apply { setPaddingRelative(dp(14f), dp(8f), dp(14f), dp(8f)) }
        val h = Holder(line)
        h.icon = ImageView(context).apply { setImageDrawable(KojikiPills.icon(context, com.celzero.bravedns.R.drawable.ic_kojiki_fd_directory, "file_icon_directory", 20)) }
        line.addView(h.icon, LinearLayout.LayoutParams(dp(20f), dp(20f)))
        h.name = KojikiLook.text(context, "", 15f, color("file_text"), bold = true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        line.addView(h.name, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, 0f).apply { marginStart = dp(8f) })
        h.body = line
        return h
    }

    private fun row(): Holder {
        val outer = FrameLayout(context).apply { setPaddingRelative(dp(4f), 0, dp(4f), 0) }
        val inner = KojikiLook.line(context)
        touch(inner)
        inner.setPaddingRelative(dp(10f), dp(3f), dp(10f), dp(3f))
        val h = Holder(outer)
        h.icon = ImageView(context)
        inner.addView(h.icon, LinearLayout.LayoutParams(dp(24f), dp(24f)))
        val texts = KojikiLook.column(context)
        h.name = text(16f, "file_text").apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        h.info = text(13f, "file_info").apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        texts.addView(h.name)
        texts.addView(h.info)
        inner.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12f) })
        // as high as the highest entry of its row, which the grid sees to
        outer.addView(inner, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        h.body = inner
        return h
    }

    private fun compact(): Holder {
        val outer = FrameLayout(context).apply { setPaddingRelative(dp(4f), 0, dp(4f), 0) }
        val inner = KojikiLook.line(context)
        touch(inner)
        inner.setPaddingRelative(dp(8f), dp(1f), dp(8f), dp(1f))
        val h = Holder(outer)
        h.icon = ImageView(context)
        inner.addView(h.icon, LinearLayout.LayoutParams(dp(16f), dp(16f)))
        h.name = text(14f, "file_text").apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.MIDDLE }
        inner.addView(h.name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(8f) })
        h.info = text(12f, "file_info").apply { maxLines = 1 }
        inner.addView(h.info, KojikiLook.wrap().apply { marginStart = dp(10f) })
        outer.addView(inner, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        h.body = inner
        return h
    }

    /** The picture box: five to four, or four to three; what is drawn larger is cut to its corners. */
    private inner class PictureBox(private val large: Boolean) : FrameLayout(context) {
        init {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, dp(8f).toFloat())
            }
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = if (large) w * 3 / 4 else w * 4 / 5
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        }
    }

    private fun tile(large: Boolean): Holder {
        val outer = FrameLayout(context).apply { setPaddingRelative(dp(1f), dp(1f), dp(1f), dp(1f)) }
        val inner = KojikiLook.column(context).apply { gravity = Gravity.CENTER_HORIZONTAL }
        touch(inner)
        inner.setPaddingRelative(dp(4f), dp(4f), dp(4f), dp(2f))
        val h = Holder(outer)
        val box = PictureBox(large)
        h.pictureBox = box
        h.icon = ImageView(context)
        box.addView(h.icon, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        inner.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        h.name = text(13f, "file_text").apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_HORIZONTAL
        }
        inner.addView(h.name, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(1f) })
        if (large) {
            h.info = text(12f, "file_info").apply { maxLines = 1; gravity = Gravity.CENTER_HORIZONTAL }
            inner.addView(h.info, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        outer.addView(inner, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        h.body = inner
        return h
    }

    // ---- filling -------------------------------------------------------------------------------

    override fun onBindViewHolder(h: Holder, position: Int) {
        when (val item = items[position]) {
            is Item.Heading -> {
                val steps = KojikiFiles.steps(item.directory)
                val where = if (steps.isEmpty()) item.directory else steps.joinToString("") { " / " + it.first }.trim()
                val s = android.text.SpannableStringBuilder(where).append("  ").append(item.count.toString())
                s.setSpan(android.text.style.ForegroundColorSpan(color("file_info")), where.length, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.NORMAL), where.length, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                h.name.text = s
                h.body.setOnClickListener { host.enter(item.directory) }
            }
            is Item.Of -> bind(h, item.entry)
        }
    }

    private fun bind(h: Holder, e: KojikiFiles.Entry) {
        val opening = host.form == KojikiFiles.Form.OPEN || host.form == KojikiFiles.Form.OPEN_SEVERAL
        val bright = e.isDirectory || (opening && host.fits(e))
        // when saving, a file that is there stands back and yet answers: a tap takes its name
        val answers = bright || host.form == KojikiFiles.Form.SAVE
        val ink = if (bright) "file_text" else "file_text_back"
        h.name.setTextColor(color(ink))
        h.making?.cancel()
        val iconRole = if (e.isDirectory) "file_icon_directory" else ink
        val iconRes = if (e.isDirectory) com.celzero.bravedns.R.drawable.ic_kojiki_fd_directory else KojikiFiles.iconOf(e.name)
        h.icon.setImageDrawable(KojikiPills.icon(context, iconRes, iconRole, 24))
        h.icon.alpha = 1f
        val date = stamp.format(Date(e.modified))
        when (look) {
            KojikiFiles.Look.COLUMNS, KojikiFiles.Look.LIST -> {
                put(h.name, e.name, 19f)
                h.info?.let { put(it, if (e.isDirectory) date else "$date · ${KojikiFiles.size(e.size)}", 15f) }
            }
            KojikiFiles.Look.COMPACT -> {
                put(h.name, e.name, 17f)
                val beside = when {
                    wide && e.isDirectory -> date
                    wide -> "$date · ${KojikiFiles.size(e.size)}"
                    e.isDirectory -> ""
                    else -> KojikiFiles.size(e.size)
                }
                h.info?.visibility = if (beside.isEmpty()) View.GONE else View.VISIBLE
                h.info?.let { put(it, beside, 16f) }
            }
            KojikiFiles.Look.TILES, KojikiFiles.Look.LARGE_TILES -> {
                put(h.name, e.name, 15f)
                h.info?.let { put(it, if (e.isDirectory) date else KojikiFiles.size(e.size), 14f) }
                // an icon is drawn with a margin inside its square; it is enlarged by just that margin
                val scale = if (e.isDirectory) 1.5f else 1.2f
                h.icon.scaleType = ImageView.ScaleType.FIT_CENTER
                h.icon.scaleX = scale
                h.icon.scaleY = scale
                if (KojikiFiles.hasPicture(e)) picture(h, e, bright)
            }
        }
        h.body.foreground =
            if (!host.isMarked(e)) null
            else GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                // 3 dp would cut the tails of the letters on so low a line as the compact one
                setStroke(dp(if (look == KojikiFiles.Look.COMPACT) 2f else 3f), color("file_mark"))
            }
        h.body.isEnabled = answers
        h.body.isSelected = host.isMarked(e)
        if (answers) h.body.setOnClickListener { host.tap(e) }
        else {
            h.body.setOnClickListener(null)
            h.body.isClickable = false
        }
    }

    private fun picture(h: Holder, e: KojikiFiles.Entry, bright: Boolean) {
        fun show(b: android.graphics.Bitmap) {
            h.icon.scaleX = 1f
            h.icon.scaleY = 1f
            h.icon.scaleType = ImageView.ScaleType.CENTER_CROP
            h.icon.alpha = if (bright) 1f else 0.45f
            h.icon.setImageBitmap(b)
        }
        KojikiFiles.keptPicture(e)?.let { show(it); return }
        h.making = scope.launch {
            val made = withContext(Dispatchers.IO) { KojikiFiles.makePicture(context.applicationContext, e) }
            if (made != null) show(made)
        }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.making?.cancel()
    }

    /** The thin line under each entry, from edge to edge, and between the columns. Tiles have none. */
    inner class Lines(private val grid: GridLayoutManager) : RecyclerView.ItemDecoration() {
        private val paint = Paint().apply { color = color("file_row_line") }

        override fun getItemOffsets(out: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
            // 2 dp above the first row of tiles; nothing above the first entry otherwise
            if (look.tiles && !isHeading(0) && parent.getChildAdapterPosition(view) in 0 until grid.spanCount) out.top = dp(2f)
        }

        override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            val thick = dp(1f).coerceAtLeast(1).toFloat()
            for (i in 0 until parent.childCount) {
                val v = parent.getChildAt(i)
                val at = parent.getChildAdapterPosition(v)
                if (at < 0) continue
                val head = isHeading(at)
                if (look.tiles && !head) continue
                c.drawRect(v.left.toFloat(), v.bottom - thick, v.right.toFloat(), v.bottom.toFloat(), paint)
                if (!head && grid.spanCount > 1) {
                    val column = grid.spanSizeLookup.getSpanIndex(at, grid.spanCount)
                    if (column < grid.spanCount - 1) c.drawRect(v.right - thick, v.top.toFloat(), v.right.toFloat(), v.bottom.toFloat(), paint)
                }
            }
        }
    }
}

/**
 * The scroll bar of a long list: a grip on a thin line at the right edge. Only the grip is dragged; every
 * other touch goes to the list. Nothing is drawn where everything fits.
 */
@SuppressLint("ViewConstructor")
class KojikiFileGrip(context: Context, private val list: RecyclerView) : View(context) {
    private var held = false
    private var at = 0f
    private var from = 0f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = KojikiRoles.color(context, "file_divider") }
    private val grip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = KojikiRoles.color(context, "file_grip") }

    init {
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = invalidate()
        })
        list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> invalidate() }
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun long() = minOf(dp(72f), height / 3f)
    private fun way() = (height - long()).coerceAtLeast(1f)
    private fun left() = list.computeVerticalScrollRange() - list.computeVerticalScrollExtent()
    private fun top(): Float =
        if (held) at
        else way() * (list.computeVerticalScrollOffset().toFloat() / left().coerceAtLeast(1)).coerceIn(0f, 1f)

    override fun onDraw(c: Canvas) {
        if (left() <= 0 && !held) return
        val x = width - dp(3.125f)
        c.drawRect(x - dp(0.625f), 0f, x + dp(0.625f), height.toFloat(), line)
        val w = dp(if (held) 8f else 6f)
        val t = top()
        c.drawRoundRect(width - w, t, width.toFloat(), t + long(), w / 2, w / 2, grip)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val t = top()
                if (left() <= 0 || e.y < t - dp(10f) || e.y > t + long() + dp(10f)) return false
                list.stopScroll()
                at = t
                from = e.y - t
                held = true
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> if (held) {
                at = (e.y - from).coerceIn(0f, way())
                val count = list.adapter?.itemCount ?: 0
                val grid = list.layoutManager as? GridLayoutManager
                if (grid != null && count > 0) {
                    // read as it stands now: how many entries are in view changes while the list runs
                    val seen = (grid.findLastCompletelyVisibleItemPosition() - grid.findFirstCompletelyVisibleItemPosition() + 1).coerceAtLeast(1)
                    val part = at / way()
                    if (part >= 0.999f) grid.scrollToPosition(count - 1)
                    else grid.scrollToPositionWithOffset((part * (count - seen).coerceAtLeast(0)).roundToInt(), 0)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> held = false
        }
        invalidate()
        return true
    }
}
