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
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

/**
 * Fork (白い熊 考直): the list of the installed apps from which a share pill takes an icon ("App icon…" in
 * [KojikiShareEditor]). Ported from 書類管理's SkAppPicker, with our own search field and 族
 * ([KojikiFilterHead]). A child of the editor, which gets the icon through [KojikiShareEditor.takeIcon].
 */
class KojikiAppIconPicker : DialogFragment() {

    companion object {
        private const val TAG = "kojiki_app_icon_picker"
        private const val QUERY = "query"
        private const val SISTERS = "sisters"

        fun show(fm: FragmentManager) {
            if (!fm.isStateSaved && fm.findFragmentByTag(TAG) == null) KojikiAppIconPicker().show(fm, TAG)
        }
    }

    private class App(val info: ApplicationInfo, val name: String) {
        val words = SkTags.fold("$name\n${info.packageName}")
        var icon: Drawable? = null
    }

    private lateinit var ctx: Context
    private lateinit var head: KojikiFilterHead
    private var list: RecyclerView? = null
    private var apps: List<App>? = null
    private var shown: List<App> = emptyList()
    private var query = ""
    private var sistersOnly = false
    private val rows = Rows()

    private fun dp(v: Float) = KojikiLook.dp(ctx, v)
    private fun color(role: String) = KojikiRoles.color(ctx, role)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        query = savedInstanceState?.getString(QUERY).orEmpty()
        sistersOnly = savedInstanceState?.getBoolean(SISTERS) == true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(QUERY, query)
        outState.putBoolean(SISTERS, sistersOnly)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog = KojikiShareEditor.clearDialog(requireContext())

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(MATCH_PARENT, MATCH_PARENT)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ctx = ContextThemeWrapper(requireContext(), android.R.style.Theme_Material_NoActionBar)
        // as high as the window lets it be: it does not jump while the list grows shorter
        val box = KojikiShareEditor.box(ctx)
        val title = KojikiLook.text(ctx, getString(R.string.kojiki_app_pick_title), 18f, color("share_title"), bold = true)
        KojikiLook.startIcon(title, R.drawable.ic_kojiki_fd_package, "icon_contact", 22, gap = 10f)
        title.gravity = Gravity.CENTER_VERTICAL
        title.setPaddingRelative(dp(20f), dp(16f), dp(20f), dp(10f))
        box.addView(title, KojikiLook.wide())
        val host = FrameLayout(ctx).apply { setPaddingRelative(dp(12f), 0, dp(12f), 0) }
        box.addView(host, KojikiLook.wide())
        val rowsView = RecyclerView(ctx).apply {
            // the same threshold as in the share dialog
            layoutManager = GridLayoutManager(ctx, if (resources.configuration.screenWidthDp >= 600) 2 else 1)
            adapter = rows
            setPaddingRelative(dp(13f), dp(4f), dp(13f), 0)
        }
        list = rowsView
        box.addView(rowsView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val cancel = KojikiLook.text(ctx, getString(R.string.lbl_cancel), 14f, KojikiPills.labelColor(ctx, false, false)).apply {
            background = KojikiPills.pill(ctx, false)
            setPaddingRelative(dp(22f), dp(8f), dp(22f), dp(8f))
            setOnClickListener { dismissAllowingStateLoss() }
        }
        box.addView(
            cancel,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { gravity = Gravity.END; topMargin = dp(8f); marginEnd = dp(20f); bottomMargin = dp(16f) })
        head = KojikiFilterHead.install(ctx, Filters(), host, null)
        refresh()
        if (apps == null) load()
        return KojikiShareEditor.frame(ctx, box, MATCH_PARENT)
    }

    override fun onDestroyView() {
        list = null
        super.onDestroyView()
    }

    private inner class Filters : KojikiFilterHead.Spec {
        override val screen = "app_icon_picker"
        override val searchHint: String = getString(R.string.kojiki_app_pick_hint)
        override val initialQuery get() = query
        override val hasSisters = true

        override fun onSearch(query: String) {
            this@KojikiAppIconPicker.query = query
            refresh()
        }

        override fun counts() = apps?.let { KojikiFilterHead.Counts(shown.size, it.size) }

        override fun sisters() = sistersOnly

        override fun setSisters(on: Boolean) {
            sistersOnly = on
            refresh()
        }
    }

    private fun load() {
        val app = requireContext().applicationContext
        lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) {
                val pm = app.packageManager
                val collator = Collator.getInstance()
                runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
                    .map { App(it, it.loadLabel(pm).toString()) }
                    .sortedWith { a, b -> collator.compare(a.name, b.name) }
            }
            apps = found
            if (list != null) refresh()
        }
    }

    @Suppress("NotifyDataSetChanged")
    private fun refresh() {
        val words = SkTags.fold(query).split(' ', '\u3000').filter { it.isNotEmpty() }
        val sisters = if (sistersOnly) KojikiSisterApps.packages(requireContext()) else null
        shown = apps.orEmpty().filter { a -> (sisters == null || a.info.packageName in sisters) && words.all { it in a.words } }
        rows.notifyDataSetChanged()
        list?.scrollToPosition(0)
        head.refresh()
    }

    private fun pick(app: App) {
        val icon = app.icon ?: app.info.loadIcon(requireContext().packageManager)
        (parentFragment as? KojikiShareEditor)?.takeIcon(icon)
        dismissAllowingStateLoss()
    }

    private class Holder(row: View, val icon: ImageView, val name: TextView) : RecyclerView.ViewHolder(row) {
        var reading: Job? = null
    }

    private inner class Rows : RecyclerView.Adapter<Holder>() {
        override fun getItemCount(): Int = shown.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val icon = ImageView(ctx)
            val name = KojikiLook.text(ctx, "", 16f, color("share_pill_text")).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                typeface = Typeface.create(typeface, Typeface.NORMAL)
            }
            val row = KojikiLook.line(ctx).apply {
                background = KojikiShareEditor.round(ctx, color("share_pill_frame"), false)
                setPaddingRelative(dp(12f), dp(7f), dp(14f), dp(7f))
                layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(3f), dp(3f), dp(3f), dp(3f)) }
                addView(icon, LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) })
                addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            return Holder(row, icon, name)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = shown[position]
            holder.name.text = app.name
            holder.icon.setImageDrawable(app.icon)
            holder.itemView.setOnClickListener { pick(app) }
            holder.reading?.cancel()
            if (app.icon == null) {
                val pm = requireContext().applicationContext.packageManager
                // cancelled when the row is scrolled past in the meantime
                holder.reading = lifecycleScope.launch {
                    app.icon = withContext(Dispatchers.IO) { app.info.loadIcon(pm) }
                    holder.icon.setImageDrawable(app.icon)
                }
            }
        }
    }
}
