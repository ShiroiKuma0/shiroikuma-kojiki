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
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import com.google.android.material.button.MaterialButton
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import com.celzero.bravedns.R
import com.celzero.bravedns.util.UIUtils

/**
 * Fork (白い熊 考直): a dialog that draws its own single bordered box.
 *
 * Why not MaterialAlertDialogBuilder + a theme: a Material alert splits its surface into separate
 * title / content / button panels, and **every** lever a theme offers paints the wrong thing.
 * `android:windowBackground` is replaced by `MaterialAlertDialogBuilder.create()` at show time, so a
 * border set there is discarded; `android:background` is applied to each panel *individually*, which
 * produced three stacked bordered boxes with clipped corners. There is no theme attribute that
 * strokes the one outer surface.
 *
 * So this builds the whole dialog: one rounded, accent-bordered box on a transparent window, holding
 * the title, the content, and a right-aligned button row. Content taller than the screen scrolls
 * inside the box rather than pushing the buttons off it. Off the Custom theme it falls back to the
 * activity theme's accent/text colours, so it stays legible on any theme.
 */
object KojikiDialog {

    /** A dialog button. [leading] pins it to the left of the row (the "neutral" slot). */
    class Action(
        val label: CharSequence,
        val leading: Boolean = false,
        // Every button is a black-yellow pill ([stylePill]). [main] marks the block's main action
        // (3 dp frame, bold); when no action is marked, the last right-hand one is the main one.
        // Before onClick, so a trailing lambda stays onClick.
        val main: Boolean = false,
        /** Red whatever its label says, in every language: it deletes or writes over something. */
        val danger: Boolean = false,
        val onClick: (() -> Unit)? = null
    )

    private const val MAX_CONTENT_FRACTION = 0.55f

    private val DANGER_LABEL =
        Regex("\\b(delete|remove|purge|uninstall|revoke|discard|erase)\\b", RegexOption.IGNORE_CASE)

    // Public: anything building dialog-grade content of its own (KojikiSharedUid) needs the same two
    // colours, and they must not drift from what show() paints.
    fun accentOf(context: Context): Int =
        if (CustomUi.customThemeActive) KojikiRoles.color(context, "dialog_frame")
        else UIUtils.fetchColor(context, R.attr.accentGood)

    fun backgroundOf(context: Context): Int =
        if (CustomUi.customThemeActive) KojikiRoles.color(context, "dialog_ground")
        else UIUtils.fetchColor(context, R.attr.background)

    fun textOf(context: Context): Int =
        if (CustomUi.customThemeActive) KojikiRoles.color(context, "dialog_text")
        else UIUtils.fetchColor(context, R.attr.primaryTextColor)

    /**
     * Show a themed dialog. [content] receives the vertical container to fill (already inside the
     * scrolling area) and the dialog itself, so a row can dismiss it. [maxContentFraction] is the
     * share of the screen the scrolling area may claim — raise it for a reading dialog that is meant
     * to fill the screen (KojikiFirewallHelp), leave it for an ordinary prompt.
     */
    fun show(
        context: Context,
        title: CharSequence?,
        actions: List<Action>,
        maxContentFraction: Float = MAX_CONTENT_FRACTION,
        content: ((LinearLayout, Dialog) -> Unit)? = null
    ): Dialog {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val accent = accentOf(context)
        val bg = backgroundOf(context)
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = 18 * d
                setColor(bg)
                setStroke(dp(2), accent)
            }
            // padding after the background, as start/end: a background set later drops it on Android 16
            setPaddingRelative(dp(20), dp(16), dp(20), dp(12))
        }

        if (!title.isNullOrEmpty()) {
            box.addView(
                TextView(context).apply {
                    text = title
                    textSize = 18f
                    setTextColor(
                        if (CustomUi.customThemeActive) KojikiRoles.color(context, "dialog_title")
                        else accent)
                    typeface = Typeface.DEFAULT_BOLD
                    setPaddingRelative(0, 0, 0, dp(10))
                })
        }

        if (content != null) {
            val inner = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            content(inner, dialog)
            // Clamp the scrolling area so a long list can never push the buttons off the screen.
            val maxH = (context.resources.displayMetrics.heightPixels * maxContentFraction).toInt()
            val scroll = object : ScrollView(context) {
                override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                    super.onMeasure(
                        widthSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST))
                }
            }
            scroll.isFillViewport = false
            scroll.addView(
                inner,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            box.addView(
                scroll,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        if (actions.isNotEmpty()) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(0, dp(10), 0, 0)
            }
            val main = actions.firstOrNull { it.main } ?: actions.lastOrNull { !it.leading }
            fun add(a: Action) {
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                if (row.childCount > 0) lp.marginStart = dp(8)
                row.addView(actionButton(context, a, dialog, a === main), lp)
            }
            for (a in actions.filter { it.leading }) add(a)
            row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            for (a in actions.filterNot { it.leading }) add(a)
            box.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        // The window itself stays transparent and full-width; the side padding here is the dialog's
        // margin, so the bordered box never touches (or gets clipped by) the screen edge.
        val wrapper = FrameLayout(context).apply {
            setPaddingRelative(dp(16), 0, dp(16), 0)
            addView(
                box,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        dialog.setContentView(wrapper)
        dialog.window?.apply {
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0f) // matches the app's no-dim dialog convention
        }
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        return dialog
    }

    private fun actionButton(context: Context, a: Action, dialog: Dialog, main: Boolean): Button {
        return Button(context).apply {
            text = a.label
            stylePill(this, main, a.danger)
            setOnClickListener {
                dialog.dismiss()
                a.onClick?.invoke()
            }
        }
    }

    /**
     * The black-yellow pill (black-yellow-theme skill, settled 2026-11-02): fully round, an accent
     * frame, the background showing through — never filled. The main action of a block gets a 3 dp
     * frame and bold text, every other action 1.25 dp and normal text; disabled is the accent at
     * 38 %. Works on a plain [Button] and on the [MaterialButton]s inside upstream's alerts
     * ([CustomUi.themeAlertSurface]), whose background must be set through their own API.
     */
    fun stylePill(b: Button, main: Boolean, red: Boolean = false) {
        val context = b.context
        val d = context.resources.displayMetrics.density
        val custom = CustomUi.customThemeActive
        // a main action that deletes lends its red to frame and label — still unfilled
        val danger = custom && main && (red || DANGER_LABEL.containsMatchIn(b.text?.toString().orEmpty()))
        val accent = if (custom) KojikiPills.frameColor(context, main, danger) else accentOf(context)
        val bg = if (custom) KojikiRoles.color(context, "button_ground") else backgroundOf(context)
        val states = arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf())
        val frame = ColorStateList(states, intArrayOf(withAlpha(accent, 0.38f), accent))
        val stroke = ((if (main) 3f else 1.25f) * d).toInt().coerceAtLeast(1)
        b.isAllCaps = false
        b.setTextColor(frame)
        b.typeface = if (main) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        b.minWidth = 0
        b.minimumWidth = 0
        b.stateListAnimator = null
        if (b is MaterialButton) {
            b.cornerRadius = (100 * d).toInt()
            b.strokeWidth = stroke
            b.strokeColor = frame
            b.backgroundTintList = ColorStateList.valueOf(bg)
            b.rippleColor = ColorStateList.valueOf(withAlpha(accent, 0.3f))
        } else {
            val shape = GradientDrawable().apply {
                cornerRadius = 100 * d
                setColor(bg)
                setStroke(stroke, frame)
            }
            b.background = RippleDrawable(ColorStateList.valueOf(withAlpha(accent, 0.3f)), shape, null)
        }
        b.setPaddingRelative((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), (8 * d).toInt())
    }

    // ---- content helpers -------------------------------------------------------------------------

    /** A single-line or multi-line text field for a dialog body. */
    fun input(
        context: Context,
        initial: CharSequence?,
        hint: CharSequence?,
        multiLine: Boolean = false
    ): EditText {
        val accent = accentOf(context)
        val fg = textOf(context)
        return EditText(context).apply {
            setText(initial)
            setSelection(text?.length ?: 0)
            this.hint = hint
            setTextColor(fg)
            setHintTextColor(withAlpha(fg, 0.45f))
            backgroundTintList = ColorStateList.valueOf(accent)
            if (multiLine) {
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                minLines = 3
                gravity = Gravity.TOP or Gravity.START
            } else {
                isSingleLine = true
            }
        }
    }

    /** A dim helper line under a field. */
    fun helper(context: Context, text: CharSequence): TextView {
        val d = context.resources.displayMetrics.density
        return TextView(context).apply {
            this.text = text
            textSize = 12f
            setTextColor(withAlpha(textOf(context), 0.6f))
            setPaddingRelative(0, (6 * d).toInt(), 0, 0)
        }
    }

    /** A themed checkbox row. */
    fun checkbox(context: Context, label: CharSequence, checked: Boolean): CheckBox {
        val d = context.resources.displayMetrics.density
        return CheckBox(context).apply {
            text = label
            isChecked = checked
            textSize = 15f
            setTextColor(textOf(context))
            buttonTintList = ColorStateList.valueOf(accentOf(context))
            setPaddingRelative((8 * d).toInt(), (7 * d).toInt(), 0, (7 * d).toInt())
        }
    }

    /** A tappable list row (the "pick one" body). */
    fun row(context: Context, label: CharSequence, onClick: () -> Unit): TextView {
        val d = context.resources.displayMetrics.density
        return TextView(context).apply {
            text = label
            textSize = 15f
            setTextColor(textOf(context))
            setPaddingRelative(0, (12 * d).toInt(), 0, (12 * d).toInt())
            isClickable = true
            setOnClickListener { onClick() }
        }
    }

    /** [color] at [fraction] of its opacity. */
    fun withAlpha(color: Int, fraction: Float): Int {
        val a = (((color ushr 24) and 0xFF) * fraction).toInt().coerceIn(0, 255)
        return (a shl 24) or (color and 0xFFFFFF)
    }
}
