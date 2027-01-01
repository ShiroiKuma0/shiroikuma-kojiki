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
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.celzero.bravedns.R
import com.google.android.flexbox.FlexboxLayout
import java.util.Locale

/**
 * Fork (白い熊 考直): the colour picker — black-yellow skill, "The editor of a share pill": a live preview
 * that stays in sight, swatches, a slider for red, green and blue (and the opacity, where the colour has
 * one), and the hex field; each follows the others. Used by the 白い熊 考直 UI page, the snoop tags and
 * the editor of a share pill.
 */
object ColorPickerDialog {

    private const val MAX_CHANNEL = 255
    private const val HEX_LONG = 8

    private val SWATCHES =
        intArrayOf(
            0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFF00.toInt(), 0xFFC8C800.toInt(), 0xFFFF8800.toInt(),
            0xFFFF5722.toInt(), 0xFFFF2222.toInt(), 0xFFE91E63.toInt(), 0xFF9C27B0.toInt(), 0xFFAA66FF.toInt(),
            0xFF3F51B5.toInt(), 0xFF3399FF.toInt(), 0xFF00DDEE.toInt(), 0xFF009688.toInt(), 0xFF33DD33.toInt(),
            0xFF8BC34A.toInt(), 0xFF8C8C00.toInt(), 0xFF795548.toInt(), 0xFF9E9E9E.toInt(), 0xFF607D8B.toInt())

    /**
     * [previewOf] draws what is coloured in a colour; null shows the colour itself. Without [alpha] the
     * colour is always opaque.
     */
    fun show(
        context: Context,
        initial: Int,
        title: Int = R.string.kojiki_ui_title,
        alpha: Boolean = true,
        previewOf: ((Int) -> View)? = null,
        onPicked: (Int) -> Unit
    ): Dialog {
        fun dp(v: Float) = KojikiLook.dp(context, v)
        fun opaque(c: Int) = if (alpha) c else c or (MAX_CHANNEL shl 24)
        val ink = KojikiDialog.textOf(context)

        var color = opaque(initial)
        // while one control is being followed, the others do not answer
        var following = false

        val preview = FrameLayout(context).apply { fitsSystemWindows = false; setPaddingRelative(dp(20f), dp(10f), dp(20f), dp(4f)) }
        val hex = EditText(context).apply {
            tag = CustomUi.NO_RESTYLE_TAG
            fitsSystemWindows = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            textSize = 16f
            typeface = KojikiLook.face(context, false)
            setTextColor(ink)
        }
        val channels = mutableListOf<(Int) -> Unit>()

        fun follow(c: Int, typed: Boolean = false) {
            color = opaque(c)
            following = true
            // not under the hand that is typing
            if (!typed) {
                hex.setText(if (alpha) String.format(Locale.ROOT, "#%08X", color) else String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF))
                hex.setSelection(hex.length())
            }
            channels.forEach { it(color) }
            following = false
            preview.removeAllViews()
            if (previewOf != null) preview.addView(previewOf(color), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            else preview.addView(
                View(context).apply { tag = CustomUi.NO_RESTYLE_TAG; setBackgroundColor(color) },
                FrameLayout.LayoutParams(MATCH_PARENT, dp(56f)))
        }

        val controls = KojikiLook.column(context).apply {
            setPaddingRelative(dp(20f), 0, dp(20f), dp(4f))
            // the hex field is not to open the keyboard by itself
            isFocusableInTouchMode = true
        }
        val swatches = KojikiLook.flow(context)
        for (c in SWATCHES) {
            swatches.addView(
                View(context).apply {
                    tag = CustomUi.NO_RESTYLE_TAG
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(c)
                        setStroke(dp(1f).coerceAtLeast(1), KojikiLook.lineColor(context))
                    }
                    contentDescription = String.format(Locale.ROOT, "#%06X", c and 0xFFFFFF)
                    // a swatch chooses the colour and leaves the opacity
                    setOnClickListener { follow((color and (MAX_CHANNEL shl 24)) or (c and 0xFFFFFF)) }
                },
                FlexboxLayout.LayoutParams(dp(34f), dp(34f)).apply { setMargins(0, dp(3f), 0, dp(3f)); marginEnd = dp(6f) })
        }
        controls.addView(swatches, KojikiLook.wide())

        /** The eight bits of the colour above [shift], 0 to 255. */
        fun channel(label: Int, shift: Int) {
            val value = KojikiLook.text(context, "", 14f, ink).apply { gravity = Gravity.END }
            val slider = SeekBar(context).apply {
                fitsSystemWindows = false
                max = MAX_CHANNEL
                contentDescription = context.getString(label)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                        if (!following) follow((color and (MAX_CHANNEL shl shift).inv()) or (progress shl shift))
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            }
            controls.addView(
                KojikiLook.line(context).apply {
                    setPaddingRelative(0, dp(4f), 0, dp(4f))
                    addView(KojikiLook.text(context, context.getString(label), 14f, ink).apply { maxLines = 1 }, LinearLayout.LayoutParams(dp(64f), WRAP_CONTENT))
                    addView(slider, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                    addView(value, LinearLayout.LayoutParams(dp(32f), WRAP_CONTENT))
                }, KojikiLook.wide())
            channels += { c ->
                val part = (c ushr shift) and MAX_CHANNEL
                slider.progress = part
                value.text = part.toString()
            }
        }
        channel(R.string.kojiki_color_red, 16)
        channel(R.string.kojiki_color_green, 8)
        channel(R.string.kojiki_color_blue, 0)
        if (alpha) channel(R.string.kojiki_color_opacity, 24)
        controls.addView(hex, KojikiLook.wide())
        hex.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                // half a code is no colour yet: the last whole one stays
                if (!following) parse(s.toString())?.let { follow(it, typed = true) }
            }
        })
        follow(color)

        // the preview stays in sight when the controls scroll
        val content = KojikiLook.column(context).apply {
            addView(preview, KojikiLook.wide())
            addView(ScrollView(context).apply { fitsSystemWindows = false; addView(controls) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        return KojikiAlertDialogBuilder(context, R.style.App_Dialog_NoDim)
            .setTitle(title)
            .setView(content)
            .setPositiveButton(android.R.string.ok) { _, _ -> onPicked(color) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** `RRGGBB` or `AARRGGBB`, with or without the `#`. */
    private fun parse(text: String): Int? {
        val code = text.trim().removePrefix("#")
        if (code.length != 6 && code.length != HEX_LONG) return null
        return runCatching { "#$code".toColorInt() }.getOrNull()
    }
}
