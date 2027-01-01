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

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.celzero.bravedns.R
import com.celzero.bravedns.util.UIUtils
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayout

/**
 * Fork (白い熊 考直): the small parts the redesigned pages are built of (2026-12-30) — a text, a
 * section heading with its coloured icon, a pill that hugs its label, a line of pills that wraps.
 * Each draws itself from the roles and is tagged [CustomUi.NO_RESTYLE_TAG], so the theme pass
 * leaves it alone.
 */
object KojikiLook {

    fun dp(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    fun note(context: Context): Int =
        if (CustomUi.customThemeActive) CustomUiConfig(context).noteColor
        else UIUtils.fetchColor(context, R.attr.primaryLightColorText)

    /** The clear, darker-accent line between and around groups. */
    fun lineColor(context: Context): Int =
        if (CustomUi.customThemeActive) KojikiRoles.color(context, "group_divider")
        else UIUtils.fetchColor(context, R.attr.border)

    fun face(context: Context, bold: Boolean): Typeface {
        val g = CustomUiConfig(context).globalStyle()
        val base = CustomUi.typefaceFor(context, g.family, g.weight, g.italic)
        return if (bold) Typeface.create(base, Typeface.BOLD) else base
    }

    fun text(context: Context, text: CharSequence, sp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(context).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            fitsSystemWindows = false
            includeFontPadding = false
            this.text = text
            textSize = sp
            setTextColor(color)
            typeface = face(context, bold)
        }

    fun startIcon(v: TextView, icon: Int, role: String, dp: Int, gap: Float = 8f) {
        val d = if (icon == 0) null else KojikiPills.icon(v.context, icon, role, dp)
        val old = v.compoundDrawablesRelative
        v.setCompoundDrawablesRelative(d, old[1], old[2], old[3])
        v.compoundDrawablePadding = dp(v.context, gap)
    }

    /** The heading of a block: coloured icon, bold text. */
    fun heading(context: Context, label: CharSequence, icon: Int, role: String): TextView =
        text(context, label, 16f, KojikiDialog.accentOf(context), bold = true).apply {
            gravity = Gravity.CENTER_VERTICAL
            startIcon(this, icon, role, 20)
            setPaddingRelative(0, dp(context, 6f), 0, dp(context, 6f))
        }

    /** An outlined ground, never filled: 3 dp when it is the chosen or the main one. */
    fun frame(context: Context, color: Int, strong: Boolean): Drawable {
        val shape =
            GradientDrawable().apply {
                cornerRadius = dp(context, 100f).toFloat()
                setColor(KojikiRoles.color(context, "button_ground"))
                setStroke(dp(context, if (strong) 3f else 1.25f), color)
            }
        return RippleDrawable(ColorStateList.valueOf(KojikiRoles.al(color, 0.3f)), shape, null)
    }

    /** A pill as wide as its label. [style] sets its state, now and later. */
    fun pill(
        context: Context, label: CharSequence, icon: Int = 0, role: String = "icon_view",
        height: Float = 36f, sp: Float = 16f, onClick: (() -> Unit)? = null
    ): TextView {
        val narrow = context.resources.configuration.screenWidthDp < 480
        return text(context, label, sp, KojikiDialog.accentOf(context)).apply {
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            this.minHeight = dp(context, height)
            if (icon != 0) startIcon(this, icon, role, (height * 0.58f).toInt(), if (narrow) 6f else 8f)
            style(this, strong = false)
            val side = dp(context, if (narrow) 9f else 13f)
            setPaddingRelative(side, 0, side + dp(context, 1f), 0)
            if (onClick != null) setOnClickListener { onClick() }
        }
    }

    fun style(v: TextView, strong: Boolean, color: Int = KojikiDialog.accentOf(v.context)) {
        val s = v.paddingStart
        val e = v.paddingEnd
        v.background = frame(v.context, color, strong)
        v.setPaddingRelative(s, 0, e, 0) // a background may take the padding with it (Android 16)
        v.typeface = face(v.context, strong)
        v.isSelected = strong
    }

    /** A line of pills that wraps. */
    fun flow(context: Context): FlexboxLayout =
        FlexboxLayout(context).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            fitsSystemWindows = false
            flexWrap = FlexWrap.WRAP
        }

    fun add(flow: FlexboxLayout, v: View) {
        val c = flow.context
        val gap = dp(c, if (c.resources.configuration.screenWidthDp < 480) 6f else 8f)
        flow.addView(
            v,
            FlexboxLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(0, 0, 0, gap); marginEnd = gap })
    }

    fun line(context: Context): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            fitsSystemWindows = false
        }

    fun column(context: Context): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = false
        }

    fun wide(weight: Float = 0f, top: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            if (weight > 0f) 0 else ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply { topMargin = top }

    fun wrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    fun divider(context: Context): View =
        View(context).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            setBackgroundColor(lineColor(context))
        }

    /** Upstream's bare glyph as a round outlined button (Custom theme only). */
    fun roundButton(v: android.widget.ImageView, icon: Int, role: String) {
        if (!CustomUi.customThemeActive) return
        val c = v.context
        v.tag = CustomUi.NO_RESTYLE_TAG
        v.alpha = 1f
        v.imageTintList = null
        v.setImageDrawable(KojikiPills.icon(c, icon, role, 20))
        v.background = frame(c, KojikiDialog.accentOf(c), strong = false)
        v.setPadding(dp(c, 8f), dp(c, 8f), dp(c, 8f), dp(c, 8f))
        v.layoutParams =
            v.layoutParams.apply {
                width = dp(c, 36f)
                height = dp(c, 36f)
                (this as? ViewGroup.MarginLayoutParams)?.let {
                    it.marginStart = dp(c, 8f)
                    it.marginEnd = dp(c, 8f)
                    it.bottomMargin = 0
                }
            }
    }

    /**
     * What scrolls sideways is cut at its own left and right edge and never runs over what stands beside
     * it; above and below there stays room for the glow (白い熊, 2026-12-31).
     */
    fun clipSideways(v: View) {
        val more = dp(v.context, 24f)
        fun cut(width: Int, height: Int) { v.clipBounds = android.graphics.Rect(0, -more, width, height + more) }
        cut(v.width, v.height)
        v.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ -> cut(r - l, b - t) }
    }

    /** The parent of [v] without [v] — for moving one of upstream's views to a new place. */
    fun <T : View> free(v: T): T {
        (v.parent as? ViewGroup)?.removeView(v)
        return v
    }
}
