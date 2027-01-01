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

import android.app.Dialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.result.ActivityResultLauncher
import androidx.core.content.IntentCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.celzero.bravedns.util.Utilities

/**
 * Fork (白い熊 考直): **the share dialog** — black-yellow skill, "Share dialog — our own, in every app
 * that shares" (2026-12-31, with the editor of its pills); kept alike with 記事's and 書類管理's. Opened through [KojikiShare.show].
 *
 * Every app that takes what is shared is an outlined pill with its own icon; hold and move sets the
 * order, hold and let go opens the row's menu, whose "Edit…" is [KojikiShareEditor]. Direct targets stand among them; "Add…" is always last.
 * The list runs down to the frame, Cancel and the count float over it ([KojikiShareList]).
 */
class KojikiShareDialog : DialogFragment() {

    companion object {
        private const val TAG = "kojiki_share_dialog"
        private const val INTENT = "intent"
        private const val PICKING = "picking"

        fun show(fm: FragmentManager, intent: Intent) {
            if (fm.isStateSaved || fm.findFragmentByTag(TAG) != null) return
            KojikiShareDialog().apply { arguments = bundleOf(INTENT to intent) }.show(fm, TAG)
        }
    }

    /** A pill with what was changed on it; [icon] is drawn from both. [component]: null for a direct target. */
    private class Entry(val pill: KojikiSharePill, val edit: KojikiShare.Edit?, val icon: Drawable, val component: ComponentName? = null) {
        val key: String get() = pill.key
        val link: KojikiShare.Link? get() = pill.link
    }

    private val base: Intent by lazy { IntentCompat.getParcelableExtra(Intent().putExtras(requireArguments()), INTENT, Intent::class.java)!! }
    private lateinit var ctx: Context
    private lateinit var picker: ActivityResultLauncher<KojikiShare.Request>
    private var picking: String? = null
    private val entries = mutableListOf<Entry>()
    private val adapter = Rows()
    private var list: RecyclerView? = null
    private var columns = 1

    private fun dp(v: Float) = KojikiLook.dp(ctx, v)
    private fun color(role: String) = KojikiRoles.color(ctx, role)
    private fun toast(what: Int) = Utilities.showToastUiCentered(requireContext(), getString(what), Toast.LENGTH_LONG)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        picking = savedInstanceState?.getString(PICKING)
        picker = registerForActivityResult(KojikiShare.Pick()) { picked ->
            val app = picking
            picking = null
            if (picked != null && app != null) {
                val c = requireContext()
                val link = KojikiShare.Link.of(c, app, picked)
                when {
                    KojikiShare.links(c).any { it.key == link.key } -> toast(R.string.kojiki_share_link_exists)
                    // nothing of a protected contact is kept before it was looked at
                    picked.guarded -> KojikiShareEditor.add(childFragmentManager, link)
                    else -> {
                        KojikiShare.saveLink(c, null, link, null)
                        if (view != null) fill()
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PICKING, picking)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        ComponentDialog(requireContext(), android.R.style.Theme_Material_NoActionBar).apply {
            window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0f)
                WindowCompat.setDecorFitsSystemWindows(this, false)
                addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                @Suppress("DEPRECATION")
                statusBarColor = Color.TRANSPARENT
                @Suppress("DEPRECATION")
                navigationBarColor = Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    attributes = attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
        }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(MATCH_PARENT, MATCH_PARENT)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ctx = ContextThemeWrapper(requireContext(), android.R.style.Theme_Material_NoActionBar)
        columns = if (resources.configuration.screenWidthDp >= 600) 2 else 1
        // clear of the bars and the cutout: the box is as tall as its list, at most what is between them
        val root = FrameLayout(ctx)
        root.setOnClickListener { dismissAllowingStateLoss() }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }
        val box = KojikiLook.column(ctx).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(KojikiShareList.RADIUS_DP).toFloat()
                setColor(color("share_ground"))
                setStroke(dp(KojikiShareList.FRAME_DP), color("share_frame"))
            }
            isClickable = true
        }
        root.addView(box, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER).apply { setMargins(dp(16f), dp(16f), dp(16f), dp(16f)) })

        val title = KojikiLook.text(ctx, getString(R.string.kojiki_share_title), 18f, color("share_title"), bold = true)
        KojikiLook.startIcon(title, R.drawable.ic_share, "icon_share", 22, gap = 10f)
        title.gravity = Gravity.CENTER_VERTICAL
        title.setPaddingRelative(dp(20f), dp(16f), dp(20f), dp(10f))
        box.addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val rows = RecyclerView(ctx).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutManager = GridLayoutManager(ctx, columns)
            adapter = this@KojikiShareDialog.adapter
        }
        ItemTouchHelper(Drag()).attachToRecyclerView(rows)
        list = rows
        val cancel = KojikiLook.text(ctx, getString(R.string.lbl_cancel), 14f, color("share_pill_text")).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            background = pill(false, color("share_ground"))
            setPaddingRelative(dp(22f), 0, dp(22f), 0)
            setOnClickListener { dismissAllowingStateLoss() }
        }
        // "Add…" is not counted
        box.addView(
            KojikiShareList(ctx, rows, cancel) { last -> "${minOf(last + 1, entries.size)}/${entries.size}" },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        fill()
        return root
    }

    override fun onDestroyView() {
        list = null
        super.onDestroyView()
    }

    // ---- the rows ------------------------------------------------------------------------------

    /** The pill of an app as it stands in the list, for its editor. */
    fun pill(key: String): KojikiSharePill? = entries.firstOrNull { it.key == key }?.pill

    @Suppress("NotifyDataSetChanged")
    fun fill() {
        val c = requireContext()
        val pm = c.packageManager
        val hidden = KojikiShare.hidden(c)
        val edits = KojikiShare.edits(c)
        fun entry(pill: KojikiSharePill, component: ComponentName? = null) = edits[pill.key].let { Entry(pill, it, pill.icon(ctx, it), component) }
        // a direct target whose app is gone stays, so that it can be removed; a mail with nothing but its receiver has none
        val links = if (KojikiShare.isEmptyMail(base)) emptyList() else KojikiShare.links(c).map { entry(KojikiSharePill.of(c, it)) }
        val apps = pm.queryIntentActivities(Intent(base).setComponent(null), 0)
            .filter { it.activityInfo.exported && it.activityInfo.packageName != c.packageName }
            .map {
                val at = ComponentName(it.activityInfo.packageName, it.activityInfo.name)
                KojikiSharePill(at.flattenToString(), it.loadLabel(pm).toString(), { it.loadIcon(pm) }) to at
            }
            .filter { (pill, _) -> pill.key !in hidden }
            // by the original name: renaming moves nothing
            .sortedBy { (pill, _) -> pill.name.lowercase() }
            .map { (pill, at) -> entry(pill, at) }
        entries.clear()
        entries += KojikiShare.sorted(c, links + apps) { it.key }
        adapter.notifyDataSetChanged()
    }

    private fun send(entry: Entry) {
        val c = requireContext()
        val link = entry.link
        val intent =
            if (link == null) Intent(base).setComponent(entry.component)
            else {
                if (entry.pill.appIcon() == null) { toast(R.string.kojiki_share_app_missing); return }
                KojikiShare.addressed(c, base, link) ?: run { toast(R.string.kojiki_share_link_not_taken); return }
            }
        KojikiShare.grant(c, base, link?.app ?: entry.component!!.packageName)
        try {
            requireActivity().startActivity(intent)
            dismissAllowingStateLoss()
        } catch (_: Exception) {
            toast(R.string.kojiki_share_app_missing)
        }
    }

    private fun move(from: Int, to: Int) {
        entries.add(to, entries.removeAt(from))
        adapter.notifyItemMoved(from, to)
        list?.scrollToPosition(to)
        KojikiShare.keepOrder(requireContext(), entries.map { it.key })
    }

    /** Held and let go without moving: the row's own menu. */
    private fun rowMenu(anchor: View, entry: Entry) {
        val at = entries.indexOf(entry)
        if (at < 0) return
        val c = requireContext()
        val link = entry.link
        val items = listOfNotNull(
            CustomUi.MenuItem(3, getString(R.string.kojiki_share_edit), icon = R.drawable.ic_kojiki_fd_edit, role = "icon_contact", opens = true),
            if (at > 0) CustomUi.MenuItem(1, getString(R.string.kojiki_share_to_top), icon = R.drawable.ic_kojiki_g_up, role = "icon_view") else null,
            if (at < entries.lastIndex) CustomUi.MenuItem(2, getString(R.string.kojiki_share_to_bottom), icon = R.drawable.ic_kojiki_g_down, role = "icon_view") else null,
            if (KojikiShare.order(c).isNotEmpty()) CustomUi.MenuItem(6, getString(R.string.kojiki_share_reset_order), icon = R.drawable.ic_refresh, role = "icon_block") else null,
            if (link == null) CustomUi.MenuItem(5, getString(R.string.kojiki_share_hide), icon = R.drawable.ic_kojiki_fd_eye_off, role = "icon_block") else null,
            if (link != null) CustomUi.MenuItem(4, getString(R.string.kojiki_share_remove_link), icon = R.drawable.ic_delete, role = "icon_delete", danger = true) else null)
        CustomUi.showMenu(anchor, items) { id ->
            when (id) {
                1 -> move(at, 0)
                2 -> move(at, entries.lastIndex)
                3 -> KojikiShareEditor.edit(childFragmentManager, entry.key)
                4 -> { KojikiShare.removeLink(c, link!!); fill() }
                5 -> { KojikiShare.setHidden(c, entry.key, true); fill() }
                6 -> { KojikiShare.clearOrder(c); fill() }
            }
        }
    }

    /** "Add…": the apps that offer destinations of their own, and what was hidden here. */
    private fun addMenu(anchor: View) {
        val c = requireContext()
        val mail = KojikiShare.isEmptyMail(base)
        val offering = if (mail) emptyList() else KojikiShare.offering(c)
        val hidden = KojikiShare.hidden(c)
        val items = offering.mapIndexed { i, (_, name) ->
            CustomUi.MenuItem(i, getString(R.string.kojiki_share_link_in, name), icon = R.drawable.ic_kojiki_share_add, role = "icon_share", opens = true)
        } + if (hidden.isEmpty()) emptyList() else listOf(
            CustomUi.MenuItem(offering.size, getString(R.string.kojiki_share_hidden, hidden.size), icon = R.drawable.ic_kojiki_fd_eye, role = "icon_view", opens = true))
        if (items.isEmpty()) { toast(if (mail) R.string.kojiki_share_mail_nothing else R.string.kojiki_share_nothing_to_add); return }
        CustomUi.showMenu(anchor, items) { id ->
            if (id < offering.size) pick(offering[id].first) else anchor.post { hiddenMenu(anchor, hidden) }
        }
    }

    private fun pick(app: String) {
        picking = app
        try {
            picker.launch(KojikiShare.Request(app))
        } catch (_: Exception) {
            picking = null
            toast(R.string.kojiki_share_app_missing)
        }
    }

    private fun hiddenMenu(anchor: View, hidden: List<String>) {
        val c = requireContext()
        val pm = c.packageManager
        val edits = KojikiShare.edits(c)
        // an app that is no longer installed goes by its address
        fun name(key: String): String = edits[key]?.name ?: runCatching { pm.getActivityInfo(ComponentName.unflattenFromString(key)!!, 0).loadLabel(pm).toString() }.getOrDefault(key)
        CustomUi.showMenu(anchor, hidden.mapIndexed { i, k -> CustomUi.MenuItem(i, getString(R.string.kojiki_share_show_again, name(k)), icon = R.drawable.ic_kojiki_fd_eye, role = "icon_view") }) { id ->
            KojikiShare.setHidden(c, hidden[id], false)
            fill()
        }
    }

    // ---- the list ------------------------------------------------------------------------------

    private fun pill(thick: Boolean, ground: Int = Color.TRANSPARENT, frame: Int = color("share_pill_frame")) = GradientDrawable().apply {
        cornerRadius = dp(100f).toFloat()
        setColor(ground)
        setStroke(dp(if (thick) 3f else 1.25f), frame)
    }

    /** The frame of a row, thick while it is dragged. The padding goes after it: Android 16 drops it otherwise. */
    private fun dress(row: View, entry: Entry?, thick: Boolean) {
        row.background = pill(thick, frame = entry?.pill?.frameColor(ctx, entry.edit) ?: color("share_pill_frame"))
        row.setPaddingRelative(dp(12f), dp(7f), dp(14f), dp(7f))
    }

    private class Holder(row: View, val icon: ImageView, val label: TextView, val opens: ImageView) : RecyclerView.ViewHolder(row)

    private inner class Rows : RecyclerView.Adapter<Holder>() {
        // the last one is "Add…"
        override fun getItemCount(): Int = entries.size + 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val icon = ImageView(ctx)
            val label = KojikiLook.text(ctx, "", 16f, color("share_pill_text")).apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.END }
            val opens = ImageView(ctx).apply { setImageDrawable(KojikiPills.icon(ctx, R.drawable.ic_kojiki_fd_chevron, "share_pill_text", 20)) }
            val row = KojikiLook.line(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(3f), dp(3f), dp(3f), dp(3f)) }
                addView(icon, LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) })
                addView(label, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(opens, LinearLayout.LayoutParams(dp(20f), dp(20f)))
            }
            return Holder(row, icon, label, opens)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = entries.getOrNull(position)
            dress(holder.itemView, entry, false)
            holder.label.setTextColor(entry?.pill?.textColor(ctx, entry.edit) ?: color("share_pill_text"))
            holder.opens.visibility = if (entry == null) View.VISIBLE else View.GONE
            if (entry == null) {
                holder.icon.setImageDrawable(KojikiPills.icon(ctx, R.drawable.ic_kojiki_share_add, "icon_share", 28))
                holder.label.text = getString(R.string.kojiki_share_add)
                holder.itemView.setOnClickListener { addMenu(it) }
            } else {
                holder.icon.setImageDrawable(entry.icon)
                holder.label.text = entry.pill.shownName(entry.edit)
                holder.itemView.setOnClickListener { send(entry) }
            }
        }
    }

    private inner class Drag : ItemTouchHelper.Callback() {
        private var moved = false
        private var held: Entry? = null

        override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
            if (viewHolder.bindingAdapterPosition !in entries.indices) return 0
            val aside = if (columns > 1) ItemTouchHelper.START or ItemTouchHelper.END else 0
            return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN or aside, 0)
        }

        override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from !in entries.indices || to !in entries.indices) return false
            entries.add(to, entries.removeAt(from))
            adapter.notifyItemMoved(from, to)
            moved = true
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState != ItemTouchHelper.ACTION_STATE_DRAG || viewHolder == null) return
            moved = false
            held = entries.getOrNull(viewHolder.bindingAdapterPosition)
            dress(viewHolder.itemView, held, true)
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            val entry = held ?: return
            dress(viewHolder.itemView, entry, false)
            held = null
            if (view == null) return
            if (moved) KojikiShare.keepOrder(requireContext(), entries.map { it.key }) else rowMenu(viewHolder.itemView, entry)
        }
    }
}
