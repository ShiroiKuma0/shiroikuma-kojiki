/*
 * Fork (白い熊 考直): the dialog that picks the WireGuard profile to hold (KojikiWgGlobal).
 */
package com.celzero.bravedns.customui

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.service.KojikiWgGeo
import com.celzero.bravedns.service.KojikiWgTree
import com.celzero.bravedns.service.WireguardManager
import com.celzero.bravedns.util.UIUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A search field, two orders — nearest first (`KojikiWgGeo`) or by the groups of the WireGuard
 * page (`KojikiWgTree`) — and the profiles; the first row lets go of the hold. Profiles with
 * Lockdown or catch-all are left out: they have a job of their own. A tap picks and closes.
 */
object KojikiWgPicker {
    private const val MAX_ROWS = 60

    private class Entry(val id: Int, val name: String, val path: String, val km: Double?, val on: Boolean)

    private fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    private fun dimColor(context: Context) =
        if (CustomUi.customThemeActive) CustomUiConfig(context).noteColor
        else UIUtils.fetchColor(context, R.attr.primaryLightColorText)

    /** [held]: the profile held now, or null. [onPick] gets the profile's id, or null for "no hold". */
    fun show(
        context: Context, owner: LifecycleOwner, held: Int?,
        title: String? = null, help: String? = null, noneRow: Boolean = true,
        onPick: (Int?) -> Unit
    ) {
        var all: List<Entry> = emptyList()
        var nearest = true
        val field = KojikiDialog.input(context, "", context.getString(R.string.kojiki_gw_pick_hint))
        field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val orders =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(0, dp(context, 8f), 0, dp(context, 4f))
            }
        val results = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var dialog: android.app.Dialog? = null

        fun note(text: String) =
            TextView(context).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                this.text = text
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(dimColor(context))
            }

        fun row(title: String, sub: String, mark: Boolean, onClick: () -> Unit): LinearLayout {
            val r =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPaddingRelative(0, dp(context, 6f), 0, dp(context, 6f))
                    setOnClickListener { onClick() }
                }
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(
                TextView(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    text = title
                    textSize = 15f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(if (mark) KojikiDialog.accentOf(context) else KojikiDialog.textOf(context))
                })
            if (sub.isNotEmpty()) texts.addView(note(sub))
            r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (mark) {
                r.addView(
                    TextView(context).apply {
                        tag = CustomUi.NO_RESTYLE_TAG
                        text = "✓"
                        textSize = 15f
                        setTextColor(KojikiDialog.accentOf(context))
                        setPaddingRelative(dp(context, 10f), 0, 0, 0)
                    })
            }
            return r
        }

        var head: KojikiFilterHead? = null
        var query = ""
        var shown = 0

        fun paint() {
            orders.removeAllViews()
            fun order(label: Int, isNearest: Boolean) {
                orders.addView(
                    KojikiHomeWgCard.pill(context, context.getString(label), main = nearest == isNearest) {
                        if (nearest != isNearest) {
                            nearest = isNearest
                            paint()
                        }
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { marginEnd = dp(context, 8f) })
            }
            order(R.string.kojiki_gw_pick_nearest, true)
            order(R.string.kojiki_gw_pick_groups, false)

            val q = query.trim().lowercase()
            val hits =
                all.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.path.lowercase().contains(q) }
                    .let { list ->
                        if (nearest) list.sortedWith(compareBy({ it.km ?: Double.MAX_VALUE }, { it.name }))
                        else list.sortedWith(compareBy({ it.path.lowercase() }, { it.name }))
                    }
            shown = hits.size
            head?.refresh()
            results.removeAllViews()
            if (q.isEmpty() && noneRow) {
                results.addView(
                    row(context.getString(R.string.kojiki_gw_pick_none), "", held == null) {
                        dialog?.dismiss()
                        onPick(null)
                    })
            }
            if (hits.isEmpty()) {
                results.addView(note(context.getString(R.string.kojiki_gw_pick_empty)))
                return
            }
            for (e in hits.take(MAX_ROWS)) {
                val sub =
                    listOfNotNull(
                        e.path.takeIf { it.isNotEmpty() },
                        e.km?.let { context.getString(R.string.kojiki_gw_pick_km, it.toInt()) })
                        .joinToString(" · ")
                results.addView(
                    row(e.name, sub, e.id == held) {
                        dialog?.dismiss()
                        onPick(e.id)
                    })
            }
            if (hits.size > MAX_ROWS) {
                results.addView(note(context.getString(R.string.kojiki_gw_pick_more, hits.size - MAX_ROWS)))
            }
        }

        dialog =
            KojikiDialog.show(
                context,
                title ?: context.getString(R.string.kojiki_gw_pick_title),
                listOf(KojikiDialog.Action(context.getString(R.string.lbl_cancel))),
                maxContentFraction = 0.72f
            ) { box, _ ->
                // Fork filter look (KojikiFilterHead, 2026-12-15): the search field with "found /
                // total" and the order as the group "Sort by" — in place of the field and the two
                // order pills
                val host = android.widget.FrameLayout(context)
                box.addView(host)
                box.addView(KojikiDialog.helper(context, help ?: context.getString(R.string.kojiki_gw_pick_help)))
                box.addView(results)
                val spec =
                    object : KojikiFilterHead.Spec {
                        override val screen = "wg_picker"
                        override val searchHint: String = context.getString(R.string.kojiki_gw_pick_hint)

                        override fun onSearch(query0: String) {
                            query = query0
                            paint()
                        }

                        override fun counts() = KojikiFilterHead.Counts(shown, all.size)

                        override fun groups() =
                            listOf(
                                KojikiFilterHead.Group(
                                    "sort", context.getString(R.string.kojiki_ff_sort_by), R.drawable.ic_kojiki_ff_sort, "filter_base",
                                    KojikiFilterHead.Mode.SORT,
                                    listOf(
                                        KojikiFilterHead.Chip("near", context.getString(R.string.kojiki_gw_pick_nearest), R.drawable.ic_kojiki_ff_sort, "filter_base"),
                                        KojikiFilterHead.Chip("groups", context.getString(R.string.kojiki_gw_pick_groups), R.drawable.ic_kojiki_ff_sort, "filter_base")),
                                    defaultKey = if (all.any { it.km != null }) "near" else "groups"))

                        override fun isOn(key: String) = (key == "near") == nearest

                        override fun tap(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) {
                            nearest = chip.key == "near"
                            paint()
                        }

                        override fun off(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) {
                            nearest = all.any { it.km != null }
                            paint()
                        }

                        override fun clearAll() = off(groups().first(), groups().first().chips.first())
                    }
                head = KojikiFilterHead.install(context, spec, host, null)
            }
        field.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = paint()
            })
        owner.lifecycleScope.launch {
            all =
                withContext(Dispatchers.IO) {
                    val from = KojikiWgGeo.origin(context)
                    WireguardManager.getAllMappings()
                        .filter { !it.isLockdown && !it.isCatchAll && !it.oneWireGuard }
                        .map { m ->
                            Entry(
                                m.id, m.name,
                                KojikiWgTree.pathOf(context, m.id).joinToString(" › "),
                                from?.let { KojikiWgGeo.km(it, m.name) },
                                m.isActive)
                        }
                }
            // without a known place the distances say nothing: start by group
            if (all.none { it.km != null }) nearest = false
            paint()
        }
    }
}
