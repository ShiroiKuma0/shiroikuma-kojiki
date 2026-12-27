/*
 * Fork (白い熊 考直): the home screen's speed card (KojikiSpeedCheck).
 */
package com.celzero.bravedns.customui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.service.KojikiSpeedCheck
import com.celzero.bravedns.service.KojikiWgGlobal
import com.celzero.bravedns.util.UIUtils
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayout
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A second box in the host of [KojikiHomeWgCard], under it: the last speed check — per side the
 * median rate, the lowest and highest sample and the median time to connect — a verdict line,
 * and the pills that start one. Nothing runs by itself. A tap on the heading folds the box to that
 * one line, with the medians in it, and unfolds it again (kept); "Clear" drops the result.
 */
object KojikiHomeSpeedCard {
    private fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    private const val PREFS = "kojiki_ui"
    private const val KEY_FOLDED = "speed_card_folded"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dimColor(context: Context) =
        if (CustomUi.customThemeActive) CustomUiConfig(context).noteColor
        else UIUtils.fetchColor(context, R.attr.primaryLightColorText)

    /** After KojikiHomeWgCard.attach, which empties the host. */
    fun attach(host: LinearLayout, owner: LifecycleOwner) {
        val context = host.context
        val box =
            LinearLayout(context).apply {
                tag = CustomUi.NO_RESTYLE_TAG
                orientation = LinearLayout.VERTICAL
                background =
                    GradientDrawable().apply {
                        cornerRadius = dp(context, 24f).toFloat()
                        setStroke(dp(context, 1.25f).coerceAtLeast(1), KojikiDialog.accentOf(context))
                    }
                setPaddingRelative(dp(context, 18f), dp(context, 10f), dp(context, 14f), dp(context, 12f))
            }
        host.addView(
            box,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(context, 8f) })
        val repaint = { paint(box, host, owner) }
        box.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    KojikiSpeedCheck.listener = repaint
                    repaint()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    if (KojikiSpeedCheck.listener === repaint) KojikiSpeedCheck.listener = null
                }
            })
        paint(box, host, owner)
    }

    private fun paint(box: LinearLayout, host: LinearLayout, owner: LifecycleOwner) {
        val context = box.context
        val accent = KojikiDialog.accentOf(context)
        val dim = dimColor(context)
        val run = KojikiSpeedCheck.run
        val folded = prefs(context).getBoolean(KEY_FOLDED, false)
        box.removeAllViews()

        val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(KojikiHomeWgCard.icon(context, R.drawable.ic_statistics, KojikiHomeWgCard.section(context, "section_words")))
        head.addView(
            TextView(context).apply {
                text = context.getString(R.string.kojiki_speed_title)
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(accent)
            })
        // folded: the medians stand in the heading's own line
        head.addView(
            TextView(context).apply {
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(dim)
                setPaddingRelative(dp(context, 10f), 0, dp(context, 8f), 0)
                if (folded && !run.running) {
                    text =
                        run.sides.mapNotNull { s ->
                            s.median()?.let {
                                context.getString(
                                    R.string.kojiki_speed_row,
                                    s.name.ifEmpty { context.getString(R.string.kojiki_speed_direct) }, it)
                            }
                        }.joinToString("  ")
                }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(
            TextView(context).apply {
                textSize = 12f
                setTextColor(dim)
                text =
                    when {
                        run.running && run.total > 0 -> context.getString(R.string.kojiki_speed_progress, run.done, run.total)
                        run.running -> context.getString(R.string.kojiki_speed_starting)
                        run.at > 0 -> DateFormat.getTimeFormat(context).format(Date(run.at))
                        else -> ""
                    }
            })
        head.addView(
            TextView(context).apply {
                text = if (folded) "▶" else "▼"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(accent)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(dp(context, 36f), ViewGroup.LayoutParams.WRAP_CONTENT))
        head.minimumHeight = dp(context, 40f)
        head.contentDescription =
            context.getString(if (folded) R.string.kojiki_speed_unfold_cd else R.string.kojiki_speed_fold_cd)
        head.setOnClickListener {
            prefs(context).edit().putBoolean(KEY_FOLDED, !folded).apply()
            paint(box, host, owner)
        }
        box.addView(head)
        if (folded) return

        if (run.sides.isEmpty() && !run.running) {
            box.addView(
                TextView(context).apply {
                    text = context.getString(R.string.kojiki_speed_help)
                    textSize = 12f
                    setTextColor(dim)
                })
        }
        val direct = run.sides.firstOrNull { it.id == KojikiSpeedCheck.DIRECT }?.median()
        val directNote = run.sides.firstOrNull { it.id == KojikiSpeedCheck.DIRECT }?.note.orEmpty()
        val unstable = KojikiSpeedCheck.unstable(run)
        val top = run.sides.mapNotNull { it.median() }.maxOrNull() ?: 0.0
        for (s in run.sides) {
            val row =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPaddingRelative(0, dp(context, 6f), 0, 0)
                }
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val median = s.median()
            texts.addView(
                TextView(context).apply {
                    textSize = 15f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(KojikiDialog.textOf(context))
                    val name = s.name.ifEmpty { context.getString(R.string.kojiki_speed_direct) }
                    text =
                        if (median == null) name
                        else context.getString(R.string.kojiki_speed_row, name, median)
                })
            texts.addView(
                TextView(context).apply {
                    textSize = 12f
                    maxLines = 4
                    setTextColor(dim)
                    text =
                        when {
                            median != null -> {
                                val parts = ArrayList<String>()
                                parts.add(context.getString(R.string.kojiki_speed_spread, s.low(), s.high(), s.mbit.size))
                                s.connect()?.let { parts.add(context.getString(R.string.kojiki_speed_connect, it.toInt())) }
                                if (s.id != KojikiSpeedCheck.DIRECT && s.note.isEmpty() && directNote.isEmpty() && direct != null && direct > 0 && !unstable && !run.running) {
                                    parts.add(context.getString(R.string.kojiki_speed_of_direct, (median * 100 / direct).toInt()))
                                }
                                if (s.note.isNotEmpty()) parts.add(s.note)
                                parts.joinToString(" · ")
                            }
                            s.error.isNotEmpty() -> s.error
                            else -> context.getString(R.string.kojiki_speed_waiting)
                        }
                })
            // a bar as long as the rate, so that the sides compare at a glance
            if (median != null && top > 0) {
                val share = (median / top).toFloat().coerceIn(0.02f, 1f)
                val color =
                    KojikiHomeWgCard.section(context, if (s.id == KojikiSpeedCheck.DIRECT) "section_words" else "section_controls")
                val bar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                bar.addView(
                    View(context).apply {
                        background = GradientDrawable().apply { cornerRadius = dp(context, 3f).toFloat(); setColor(color) }
                    },
                    LinearLayout.LayoutParams(0, dp(context, 5f), share))
                bar.addView(View(context), LinearLayout.LayoutParams(0, dp(context, 5f), 1f - share))
                texts.addView(
                    bar,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { topMargin = dp(context, 3f) })
            }
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (run.nearby && !run.running && s.id != KojikiSpeedCheck.DIRECT && median != null &&
                !(KojikiWgGlobal.enabled() && KojikiWgGlobal.currentId() == s.id)
            ) {
                row.addView(
                    KojikiHomeWgCard.pill(context, context.getString(R.string.kojiki_speed_use), main = false, help = context.getString(R.string.kojiki_gwh_use), icon = R.drawable.ic_tick, iconRole = "section_controls") {
                        owner.lifecycleScope.launch {
                            withContext(Dispatchers.IO) {
                                // used, not held: failover stays free to move on from it
                                KojikiWgGlobal.use(context, s.id, "from the speed check")
                            }
                            KojikiHomeWgCard.refresh(host, owner)
                            paint(box, host, owner)
                        }
                    })
            }
            box.addView(row)
        }
        if (unstable && !run.running) {
            box.addView(
                TextView(context).apply {
                    text = context.getString(R.string.kojiki_speed_unstable)
                    textSize = 13f
                    setTextColor(UIUtils.fetchColor(context, R.attr.accentBad))
                    setPaddingRelative(0, dp(context, 6f), 0, 0)
                })
        }

        val pills =
            // wraps: three pills do not fit beside each other on the folded phone
            FlexboxLayout(context).apply {
                flexWrap = FlexWrap.WRAP
                setPaddingRelative(0, dp(context, 4f), 0, 0)
            }
        fun add(view: View) =
            pills.addView(
                view,
                FlexboxLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = dp(context, 8f); topMargin = dp(context, 6f) })
        if (run.running) {
            add(KojikiHomeWgCard.pill(context, context.getString(R.string.kojiki_speed_stop), main = true, help = context.getString(R.string.kojiki_gwh_stop), icon = R.drawable.ic_stop, iconRole = "section_warning") { KojikiSpeedCheck.stop() })
        } else {
            add(
                KojikiHomeWgCard.pill(context, context.getString(R.string.kojiki_speed_measure), main = true, help = context.getString(R.string.kojiki_gwh_measure), icon = R.drawable.ic_timer, iconRole = "section_words") {
                    KojikiSpeedCheck.start(context, nearby = false)
                })
            add(
                KojikiHomeWgCard.pill(context, context.getString(R.string.kojiki_speed_nearby), main = false, help = context.getString(R.string.kojiki_gwh_nearby), icon = R.drawable.ic_search, iconRole = "section_reach") {
                    KojikiDialog.show(
                        context,
                        context.getString(R.string.kojiki_speed_nearby_title),
                        listOf(
                            KojikiDialog.Action(context.getString(R.string.lbl_cancel)),
                            KojikiDialog.Action(context.getString(R.string.kojiki_speed_measure)) {
                                KojikiSpeedCheck.start(context, nearby = true)
                            })
                    ) { content, _ ->
                        content.addView(
                            KojikiDialog.helper(
                                context,
                                context.getString(R.string.kojiki_speed_nearby_help, KojikiSpeedCheck.capMb(context, true))))
                    }
                })
            if (run.sides.isNotEmpty()) {
                add(
                    KojikiHomeWgCard.pill(context, context.getString(R.string.kojiki_speed_clear), main = false, help = context.getString(R.string.kojiki_gwh_clear), icon = R.drawable.ic_kojiki_ff_cross, iconRole = "section_warning") {
                        KojikiSpeedCheck.clear()
                    })
            }
        }
        box.addView(pills)
    }
}
