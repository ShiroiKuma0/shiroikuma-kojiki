/*
 * Fork (白い熊 考直): the WireGuard page as a tree of groups, subgroups and profiles.
 */
package com.celzero.bravedns.customui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.celzero.bravedns.adapter.WgConfigAdapter
import com.celzero.bravedns.database.WgConfigFiles
import com.celzero.bravedns.service.KojikiWgArrange
import com.celzero.bravedns.service.KojikiWgTree
import com.celzero.bravedns.service.WireguardManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The list of the WireGuard page (Advanced): group rows between the profile cards, each level
 * indented (白い熊, 2026-12-08). A profile's card is upstream's own — built and bound by [inner],
 * which is never attached to the list itself; this adapter wraps each card in a row with a grip.
 *
 *  - a group row: grip · fold arrow · name · "12 of 30 on" · a three-state switch. Tap folds or
 *    unfolds (kept, KojikiWgTree); the switch turns everything under it on, or off when all of it
 *    is on; long-tap opens the group's menu.
 *  - dragging by the grip (long-tap is the selection's): the dropped row takes the level of the row
 *    above it — after a profile or a folded group it becomes their neighbour, after an unfolded
 *    group its first child. A group is folded when its drag starts, so it moves as one row.
 *  - the last row is "New group".
 */
class KojikiWgTreeAdapter(private val activity: ComponentActivity, private val inner: WgConfigAdapter) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var configs: List<WgConfigFiles> = emptyList()
    private var rows: MutableList<KojikiWgTree.Row> = ArrayList()
    private var dragging = false
    private var recycler: RecyclerView? = null
    private val d = activity.resources.displayMetrics.density
    private fun dp(v: Float) = (v * d + 0.5f).toInt()

    private val touch =
        ItemTouchHelper(
            object : ItemTouchHelper.Callback() {
                override fun isLongPressDragEnabled() = false
                override fun isItemViewSwipeEnabled() = false

                override fun getMovementFlags(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int =
                    if (vh is FooterHolder) 0 else makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

                override fun canDropOver(rv: RecyclerView, cur: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) =
                    target !is FooterHolder

                override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                    val from = vh.bindingAdapterPosition
                    val to = target.bindingAdapterPosition
                    if (from < 0 || to < 0 || from >= rows.size || to >= rows.size) return false
                    dragging = true
                    rows.add(to, rows.removeAt(from))
                    notifyItemMoved(from, to)
                    return true
                }

                override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {}

                override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
                    super.onSelectedChanged(vh, actionState)
                    if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) vh?.itemView?.alpha = 0.7f
                }

                override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                    super.clearView(rv, vh)
                    vh.itemView.alpha = 1f
                    if (dragging) {
                        dragging = false
                        dropped(vh.bindingAdapterPosition)
                    }
                }
            })

    /** The dragged row came to rest at [at]: it takes the level of the row above it. */
    private fun dropped(at: Int) {
        val row = rows.getOrNull(at)
        if (row == null || row is KojikiWgTree.FooterRow) {
            rebuild()
            return
        }
        val above = rows.getOrNull(at - 1)
        when {
            above == null -> KojikiWgTree.place(activity, row.key, KojikiWgTree.ROOT, null)
            above is KojikiWgTree.GroupRow && !above.folded -> KojikiWgTree.place(activity, row.key, above.id, null)
            else -> KojikiWgTree.place(activity, row.key, KojikiWgTree.parentIdOf(activity, above.key), above.key)
        }
        rebuild()
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        recycler = recyclerView
        touch.attachToRecyclerView(recyclerView)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        touch.attachToRecyclerView(null)
        recycler = null
        inner.onDetachedFromRecyclerView(recyclerView)
    }

    /** The profiles as the database has them now. */
    fun submit(list: List<WgConfigFiles>) {
        configs = list
        if (KojikiWgArrange.pending(activity) && list.isNotEmpty()) {
            activity.lifecycleScope.launch {
                withContext(Dispatchers.IO) { KojikiWgArrange.once(activity, list) }
                rebuild()
            }
        }
        rebuild()
    }

    /** Read the tree again and show what changed. */
    fun rebuild() {
        if (dragging) return
        val old = rows
        val new = KojikiWgTree.rows(activity, configs)
        val diff =
            DiffUtil.calculateDiff(
                object : DiffUtil.Callback() {
                    override fun getOldListSize() = old.size
                    override fun getNewListSize() = new.size
                    override fun areItemsTheSame(o: Int, n: Int) = old[o].key == new[n].key
                    override fun areContentsTheSame(o: Int, n: Int) = old[o] == new[n]
                })
        rows = new.toMutableList()
        diff.dispatchUpdatesTo(this)
    }

    /** Bind every row again — something outside the profiles' rows changed (apps, bindings). */
    @SuppressLint("NotifyDataSetChanged")
    fun refreshAll() {
        if (dragging) return
        rows = KojikiWgTree.rows(activity, configs).toMutableList()
        notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size

    override fun getItemViewType(position: Int) =
        when (rows[position]) {
            is KojikiWgTree.GroupRow -> TYPE_GROUP
            is KojikiWgTree.ProfileRow -> TYPE_PROFILE
            else -> TYPE_FOOTER
        }

    // ---- holders ---------------------------------------------------------------------------------

    /**
     * The drag handle: six dots, outside the row's frame at its right end, as in 白い熊 自由作業盤
     * (白い熊, 2026-12-08). Beside a card it stands at the card's first line.
     */
    private fun grip(context: Context, top: Boolean = false): View =
        GripView(context, top).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            contentDescription = context.getString(R.string.kojiki_wgtree_drag)
            layoutParams = LinearLayout.LayoutParams(dp(34f), LinearLayout.LayoutParams.MATCH_PARENT)
            minimumHeight = dp(44f)
        }

    @SuppressLint("ClickableViewAccessibility")
    private fun armGrip(grip: View, holder: RecyclerView.ViewHolder) {
        grip.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) startDrag(holder)
            false
        }
    }

    private fun startDrag(holder: RecyclerView.ViewHolder) {
        val row = rows.getOrNull(holder.bindingAdapterPosition) ?: return
        if (row is KojikiWgTree.GroupRow && !row.folded) {
            // a group moves as one row: fold it, then take the row it has become
            KojikiWgTree.setFolded(activity, row.id, true)
            rebuild()
            recycler?.post {
                val at = rows.indexOfFirst { it.key == row.key }
                recycler?.findViewHolderForAdapterPosition(at)?.let { touch.startDrag(it) }
            }
            return
        }
        touch.startDrag(holder)
    }

    inner class ProfileHolder(val row: LinearLayout, val card: WgConfigAdapter.WgInterfaceViewHolder) :
        RecyclerView.ViewHolder(row)

    inner class GroupHolder(
        val row: LinearLayout, val box: LinearLayout, val arrow: TextView, val name: TextView, val count: TextView,
        val switch: TriSwitch, val more: TextView
    ) : RecyclerView.ViewHolder(row)

    inner class FooterHolder(row: View, val pill: TextView) : RecyclerView.ViewHolder(row)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val context = parent.context
        val full = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT)
        when (viewType) {
            TYPE_PROFILE -> {
                val card = inner.onCreateViewHolder(parent, 0)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = full
                }
                val g = grip(context, top = true)
                row.addView(card.itemView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(g)
                // hosted: the card's status poll asks the tree, not its own adapter, whether it shows
                card.kojikiAttached = true
                val h = ProfileHolder(row, card)
                armGrip(g, h)
                return h
            }
            TYPE_GROUP -> {
                val accent = KojikiDialog.accentOf(context)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = full
                }
                // every group is a framed box of its own (白い熊, 2026-12-08: without frames the rows
                // "swim in a sea of black"); the indent is the outer row's padding
                val box = LinearLayout(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(54f)
                    background = GradientDrawable().apply {
                        cornerRadius = 14 * d
                        setColor(KojikiDialog.withAlpha(accent, 0.07f))
                        setStroke(dp(1.5f).coerceAtLeast(1), accent)
                    }
                    layoutParams =
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(dp(6f), dp(4f), 0, dp(4f))
                        }
                }
                val g = grip(context)
                row.addView(box)
                row.addView(g)
                // the arrow is the first thing inside the frame, in a wide field; the whole box folds too
                val arrow = TextView(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    textSize = 16f
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setTextColor(accent)
                    layoutParams = LinearLayout.LayoutParams(dp(44f), LinearLayout.LayoutParams.MATCH_PARENT)
                }
                val name = TextView(context).apply {
                    textSize = 16f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(KojikiDialog.textOf(context))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val count = TextView(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    textSize = 13f
                    setTextColor(KojikiDialog.withAlpha(accent, 0.75f))
                    maxLines = 1
                    setPaddingRelative(dp(8f), 0, dp(10f), 0)
                }
                val sw = TriSwitch(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    layoutParams = LinearLayout.LayoutParams(dp(50f), dp(28f)).apply { marginEnd = dp(2f) }
                }
                val more = TextView(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    text = "⋮"
                    textSize = 22f
                    gravity = Gravity.CENTER
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(accent)
                    layoutParams = LinearLayout.LayoutParams(dp(40f), LinearLayout.LayoutParams.MATCH_PARENT)
                }
                box.addView(arrow)
                box.addView(name)
                box.addView(count)
                box.addView(sw)
                box.addView(more)
                val h = GroupHolder(row, box, arrow, name, count, sw, more)
                armGrip(g, h)
                return h
            }
            else -> {
                val accent = KojikiDialog.accentOf(context)
                val pill = TextView(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    text = context.getString(R.string.kojiki_wgtree_new_group)
                    textSize = 14f
                    setTextColor(accent)
                    background = GradientDrawable().apply {
                        cornerRadius = 100 * d
                        setStroke(dp(1.25f).coerceAtLeast(1), accent)
                    }
                    setPaddingRelative(dp(16f), dp(8f), dp(16f), dp(8f))
                }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = full
                    setPaddingRelative(dp(14f), dp(10f), dp(14f), dp(96f)) // room under the list for the add button
                    addView(pill)
                }
                return FooterHolder(row, pill)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val row = rows[position]
        val indent = dp(16f) * row.depth
        when {
            holder is ProfileHolder && row is KojikiWgTree.ProfileRow -> {
                holder.row.setPaddingRelative(indent, 0, 0, 0)
                holder.card.kojikiAttached = true
                holder.card.update(row.cfg)
            }
            holder is GroupHolder && row is KojikiWgTree.GroupRow -> {
                val context = holder.row.context
                holder.row.setPaddingRelative(indent, 0, 0, 0)
                holder.arrow.text = if (row.folded) "▶" else "▼"
                holder.more.setOnClickListener { groupMenu(holder.more, row) }
                holder.name.text = row.name
                holder.count.text = context.getString(R.string.kojiki_wgtree_count, row.on, row.total)
                holder.switch.state =
                    when {
                        row.total > 0 && row.on == row.total -> TriSwitch.ON
                        row.on > 0 -> TriSwitch.PART
                        else -> TriSwitch.OFF
                    }
                holder.box.setOnClickListener {
                    KojikiWgTree.setFolded(activity, row.id, !row.folded)
                    rebuild()
                }
                holder.box.setOnLongClickListener {
                    groupMenu(holder.name, row)
                    true
                }
                holder.switch.setOnClickListener { groupSwitch(row) }
            }
            holder is FooterHolder -> holder.pill.setOnClickListener { askName(null) { name ->
                KojikiWgTree.newGroup(activity, KojikiWgTree.ROOT, name, folded = false)
                rebuild()
            } }
        }
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        super.onViewAttachedToWindow(holder)
        if (holder is ProfileHolder) {
            // back on screen without a new bind: the status poll dropped it when it left
            val wasOff = holder.card.kojikiAttached == false
            holder.card.kojikiAttached = true
            val row = rows.getOrNull(holder.bindingAdapterPosition)
            if (wasOff && row is KojikiWgTree.ProfileRow) holder.card.update(row.cfg)
        }
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        super.onViewDetachedFromWindow(holder)
        if (holder is ProfileHolder) {
            holder.card.kojikiAttached = false
            inner.onViewDetachedFromWindow(holder.card)
        }
    }

    // ---- a group's switch and menu ---------------------------------------------------------------

    private fun groupSwitch(row: KojikiWgTree.GroupRow) {
        val ids = KojikiWgTree.profilesUnder(activity, row.id).toSet()
        val chosen = WireguardManager.getAllMappings().filter { ids.contains(it.id) }
        if (chosen.isEmpty()) return
        val on = !(row.total > 0 && row.on == row.total)
        fun go() {
            activity.lifecycleScope.launch {
                val text = withContext(Dispatchers.IO) { KojikiWgBatch.turn(activity, chosen, on) }
                rebuild()
                // one line = everything went as asked; more = something was left out, say what
                if (text.lines().size > 1) {
                    KojikiDialog.show(
                        activity, row.name,
                        listOf(KojikiDialog.Action(activity.getString(R.string.lbl_dismiss), main = true))
                    ) { box, _ -> box.addView(KojikiDialog.helper(activity, text)) }
                }
            }
        }
        val locked = chosen.count { it.isActive && it.isLockdown }
        if (!on && locked > 0) {
            KojikiDialog.show(
                activity, activity.getString(R.string.kojiki_wgtree_off_title, row.name),
                listOf(
                    KojikiDialog.Action(activity.getString(R.string.lbl_cancel)),
                    KojikiDialog.Action(activity.getString(R.string.kojiki_wgtree_off_go), main = true) { go() })
            ) { box, _ ->
                box.addView(KojikiDialog.helper(activity, activity.getString(R.string.kojiki_wgtree_off_msg, locked)))
            }
        } else go()
    }

    private fun groupMenu(anchor: View, row: KojikiWgTree.GroupRow) {
        val c = anchor.context
        val items =
            listOf(
                CustomUi.MenuItem(1, c.getString(R.string.kojiki_wgtree_select), icon = R.drawable.ic_tick),
                CustomUi.MenuItem(2, c.getString(R.string.kojiki_wgtree_new_sub), icon = R.drawable.ic_add, opens = true, dividerBefore = true),
                CustomUi.MenuItem(3, c.getString(R.string.kojiki_wgtree_rename), icon = R.drawable.ic_edit_icon, opens = true),
                CustomUi.MenuItem(4, c.getString(R.string.kojiki_wgtree_move), icon = R.drawable.ic_arrow_down_small, opens = true),
                CustomUi.MenuItem(5, c.getString(R.string.kojiki_wgtree_delete), icon = R.drawable.ic_delete, opens = true, danger = true, dividerBefore = true))
        CustomUi.showMenu(anchor, items) { which ->
            when (which) {
                1 -> KojikiWgBatch.select(KojikiWgTree.profilesUnder(activity, row.id))
                2 -> askName(null) { name ->
                    KojikiWgTree.newGroup(activity, row.id, name, folded = false)
                    KojikiWgTree.setFolded(activity, row.id, false)
                    rebuild()
                }
                3 -> askName(row.name) { name ->
                    KojikiWgTree.rename(activity, row.id, name)
                    rebuild()
                }
                4 -> KojikiWgBatch.pickGroup(activity, row.id) { target ->
                    KojikiWgTree.placeLast(activity, KojikiWgTree.gKey(row.id), target)
                    rebuild()
                }
                5 -> KojikiDialog.show(
                    activity, c.getString(R.string.kojiki_wgtree_delete),
                    listOf(
                        KojikiDialog.Action(c.getString(R.string.lbl_cancel), main = true),
                        KojikiDialog.Action(c.getString(R.string.kojiki_wgtree_delete_go)) {
                            KojikiWgTree.deleteGroup(activity, row.id)
                            rebuild()
                        })
                ) { box, _ -> box.addView(KojikiDialog.helper(activity, c.getString(R.string.kojiki_wgtree_delete_msg, row.name))) }
            }
        }
    }

    private fun askName(initial: String?, onName: (String) -> Unit) {
        val input = KojikiDialog.input(activity, initial, activity.getString(R.string.kojiki_group_name_hint))
        KojikiDialog.show(
            activity,
            activity.getString(if (initial == null) R.string.kojiki_wgtree_new_group else R.string.kojiki_wgtree_rename),
            listOf(
                KojikiDialog.Action(activity.getString(R.string.lbl_cancel)),
                KojikiDialog.Action(activity.getString(R.string.lbl_save), main = true) {
                    val name = input.text?.toString()?.trim().orEmpty()
                    if (name.isNotEmpty()) onName(name)
                })
        ) { box, _ -> box.addView(input) }
    }

    /** Six dots in two columns. */
    class GripView(context: Context, private val top: Boolean) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val d = resources.displayMetrics.density
            paint.color = KojikiDialog.accentOf(context)
            val r = 2.4f * d
            val gap = 8f * d
            val cx = width / 2f
            val cy = if (top) 26f * d else height / 2f
            for (col in 0..1) for (rowI in -1..1) {
                canvas.drawCircle(cx + (col - 0.5f) * gap, cy + rowI * gap, r, paint)
            }
        }
    }

    /**
     * The outlined switch with a third state: the dot at the left (nothing on), in the middle
     * (some on) or at the right (all on). Never filled; dim when nothing is on.
     */
    class TriSwitch(context: Context) : View(context) {
        var state: Int = OFF
            set(value) {
                field = value
                invalidate()
            }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()

        override fun onDraw(canvas: Canvas) {
            val d = resources.displayMetrics.density
            val accent = KojikiDialog.accentOf(context)
            val color = if (state == OFF) dim(accent) else accent
            val stroke = 2f * d
            val h = height.toFloat()
            val w = width.toFloat()
            box.set(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2)
            paint.color = color
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            canvas.drawRoundRect(box, h / 2, h / 2, paint)
            paint.style = Paint.Style.FILL
            val r = h / 2 - stroke * 2.2f
            val left = h / 2
            val right = w - h / 2
            val cx = when (state) { ON -> right; PART -> (left + right) / 2; else -> left }
            canvas.drawCircle(cx, h / 2, r, paint)
        }

        // an opaque dim of the accent (55 % of it over black), never a transparent one
        private fun dim(c: Int): Int {
            fun ch(shift: Int) = ((((c shr shift) and 0xFF) * 0.55f).toInt() and 0xFF) shl shift
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }

        companion object {
            const val OFF = 0
            const val PART = 1
            const val ON = 2
        }
    }

    companion object {
        private const val TYPE_GROUP = 1
        private const val TYPE_PROFILE = 2
        private const val TYPE_FOOTER = 3
    }
}
