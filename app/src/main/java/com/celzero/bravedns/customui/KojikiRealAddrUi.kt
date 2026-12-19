/*
 * Fork (白い熊 考直): the "Real addresses ›" row under "Advanced DNS filtering" on the DNS settings
 * screen, and its dialog — the names and apps of KojikiRealAddr.
 */
package com.celzero.bravedns.customui

import android.content.Context
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.service.KojikiRealAddr
import com.celzero.bravedns.util.Utilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Upstream's layout is not edited: the row is built in code and hung in after the switch's row
 * ([after]), indented to the row's texts.
 */
object KojikiRealAddrUi {

    private fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    private fun label(context: Context): String {
        val n = KojikiRealAddr.rules().size
        return if (n == 0) context.getString(R.string.kojiki_realaddr_row)
        else context.getString(R.string.kojiki_realaddr_row_n, n)
    }

    fun attach(fragment: Fragment, after: View) {
        val parent = after.parent as? LinearLayout ?: return
        if (parent.findViewWithTag<View>("kojiki_realaddr_row") != null) return
        val context = after.context
        val line =
            LinearLayout(context).apply {
                tag = "kojiki_realaddr_row"
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(dp(context, 56f), 0, dp(context, 16f), dp(context, 10f))
            }
        lateinit var pill: TextView
        pill =
            KojikiHomeWgCard.pill(
                context, label(context), main = false,
                help = context.getString(R.string.kojiki_realaddr_help),
                icon = R.drawable.ic_ip_network, iconRole = "section_reach"
            ) {
                show(fragment) { pill.text = label(context) }
            }
        line.addView(pill)
        parent.addView(
            line, parent.indexOfChild(after) + 1,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private class Draft(var name: String, val apps: LinkedHashSet<String>)

    private fun show(fragment: Fragment, onSaved: () -> Unit) {
        val context = fragment.requireContext()
        val owner = fragment.viewLifecycleOwner
        val drafts = ArrayList(KojikiRealAddr.rules().map { Draft(it.name, LinkedHashSet(it.apps.sorted())) })
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val dim = KojikiDialog.withAlpha(KojikiDialog.textOf(context), 0.6f)

        fun text(value: CharSequence, size: Float, color: Int, bold: Boolean = false) =
            TextView(context).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                text = value
                textSize = size
                if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(color)
            }

        fun load() {
            list.removeAllViews()
            if (drafts.isEmpty()) {
                list.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_realaddr_none)))
            }
            for (draft in drafts) {
                // one framed block per rule: the name and "Remove", then the apps it holds for
                val block =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        background =
                            android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = dp(context, 12f).toFloat()
                                setStroke(dp(context, 1f).coerceAtLeast(1), KojikiDialog.withAlpha(KojikiDialog.accentOf(context), 0.5f))
                            }
                        setPaddingRelative(dp(context, 12f), dp(context, 8f), dp(context, 12f), dp(context, 10f))
                    }
                val head =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                head.addView(
                    text(
                        draft.name.ifEmpty { context.getString(R.string.kojiki_realaddr_every_name) },
                        16f, KojikiDialog.textOf(context), bold = true
                    ).apply {
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.MIDDLE
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                head.addView(
                    KojikiHomeWgCard.pill(
                        context, context.getString(R.string.kojiki_realaddr_remove), main = false,
                        icon = R.drawable.ic_block, iconRole = "section_warning"
                    ) {
                        drafts.remove(draft)
                        load()
                    })
                block.addView(head)
                block.addView(
                    text(
                        context.getString(
                            if (draft.apps.isEmpty()) R.string.kojiki_realaddr_every_app else R.string.kojiki_realaddr_only),
                        12f, dim
                    ).apply { setPaddingRelative(0, dp(context, 4f), 0, dp(context, 2f)) })
                for (pkg in draft.apps) {
                    val row =
                        LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPaddingRelative(0, dp(context, 5f), 0, dp(context, 5f))
                        }
                    val icon = ImageView(context).apply { tag = CustomUi.NO_RESTYLE_TAG }
                    row.addView(icon, LinearLayout.LayoutParams(dp(context, 26f), dp(context, 26f)).apply { marginEnd = dp(context, 10f) })
                    val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                    val name = text(pkg, 14f, KojikiDialog.textOf(context)).apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    texts.addView(name)
                    texts.addView(
                        text(pkg, 11f, dim).apply {
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.MIDDLE
                        })
                    owner.lifecycleScope.launch {
                        val (lbl, d) =
                            withContext(Dispatchers.IO) {
                                val l =
                                    try {
                                        val pm = context.packageManager
                                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                                    } catch (_: Exception) {
                                        pkg
                                    }
                                l to Utilities.getIcon(context, pkg, l)
                            }
                        name.text = lbl
                        icon.setImageDrawable(d ?: Utilities.getDefaultIcon(context))
                    }
                    row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(
                        KojikiHomeWgCard.pill(context, context.getString(R.string.kojiki_realaddr_app_off), main = false) {
                            draft.apps.remove(pkg)
                            // a rule for every name must name its apps
                            if (draft.name.isEmpty() && draft.apps.isEmpty()) drafts.remove(draft)
                            load()
                        })
                    block.addView(row)
                }
                block.addView(
                    LinearLayout(context).apply {
                        setPaddingRelative(0, dp(context, 6f), 0, 0)
                        addView(
                            KojikiHomeWgCard.pill(
                                context,
                                context.getString(
                                    if (draft.apps.isEmpty()) R.string.kojiki_realaddr_limit else R.string.kojiki_realaddr_add),
                                main = false, icon = R.drawable.ic_app_info, iconRole = "section_reach"
                            ) {
                                KojikiWgAppRows.showPicker(
                                    context,
                                    draft.name.ifEmpty { context.getString(R.string.kojiki_realaddr_every_name) },
                                    context.getString(R.string.kojiki_realaddr_add_help),
                                    context.getString(R.string.kojiki_wgapps_pick_listed),
                                    draft.apps
                                ) { picked ->
                                    draft.apps.addAll(picked)
                                    load()
                                }
                            })
                    })
                list.addView(
                    block,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { topMargin = dp(context, 10f) })
            }
        }

        fun addName() {
            val field =
                KojikiDialog.input(context, "", context.getString(R.string.kojiki_realaddr_names_hint))
            field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            KojikiDialog.show(
                context,
                context.getString(R.string.kojiki_realaddr_add_name_title),
                listOf(
                    KojikiDialog.Action(context.getString(R.string.kojiki_realaddr_cancel)),
                    KojikiDialog.Action(context.getString(R.string.kojiki_realaddr_add_name_ok), main = true) {
                        val raw = field.text.toString().trim()
                        val n = KojikiRealAddr.normalize(raw)
                        if (n == null) {
                            Toast.makeText(context, context.getString(R.string.kojiki_realaddr_invalid, raw), Toast.LENGTH_LONG).show()
                        } else {
                            if (drafts.none { it.name == n }) drafts.add(Draft(n, LinkedHashSet()))
                            load()
                        }
                    })
            ) { box, _ ->
                box.addView(field)
                box.addView(KojikiDialog.helper(context, context.getString(R.string.kojiki_realaddr_names_help)))
            }
        }

        fun addApps() {
            val had = drafts.firstOrNull { it.name.isEmpty() }
            KojikiWgAppRows.showPicker(
                context,
                context.getString(R.string.kojiki_realaddr_every_name),
                context.getString(R.string.kojiki_realaddr_add_any_help),
                context.getString(R.string.kojiki_wgapps_pick_listed),
                had?.apps ?: emptySet()
            ) { picked ->
                if (picked.isEmpty()) return@showPicker
                if (had != null) had.apps.addAll(picked) else drafts.add(Draft("", LinkedHashSet(picked)))
                load()
            }
        }

        KojikiDialog.show(
            context,
            context.getString(R.string.kojiki_realaddr_title),
            listOf(
                KojikiDialog.Action(context.getString(R.string.kojiki_realaddr_cancel)),
                KojikiDialog.Action(context.getString(R.string.kojiki_wgdest_save), main = true) {
                    KojikiRealAddr.save(drafts.map { KojikiRealAddr.Rule(it.name, it.apps.toSet()) })
                    onSaved()
                }),
            maxContentFraction = 0.7f
        ) { box, _ ->
            box.addView(
                text(context.getString(R.string.kojiki_realaddr_help), 13f, KojikiDialog.withAlpha(KojikiDialog.textOf(context), 0.8f))
                    .apply { setLineSpacing(0f, 1.15f) })
            box.addView(list)
            box.addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPaddingRelative(0, dp(context, 12f), 0, 0)
                    addView(
                        KojikiHomeWgCard.pill(
                            context, context.getString(R.string.kojiki_realaddr_add_name), main = false,
                            icon = R.drawable.ic_ip_network, iconRole = "section_reach"
                        ) { addName() })
                    addView(
                        KojikiHomeWgCard.pill(
                            context, context.getString(R.string.kojiki_realaddr_add_any), main = false,
                            icon = R.drawable.ic_app_info, iconRole = "section_frame"
                        ) { addApps() },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                            .apply { marginStart = dp(context, 8f) })
                })
            load()
        }
    }
}
