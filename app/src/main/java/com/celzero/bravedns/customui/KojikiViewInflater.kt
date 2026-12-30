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
import android.util.AttributeSet
import android.view.View
import androidx.annotation.Keep
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.AppCompatTextView
import com.celzero.bravedns.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.theme.MaterialComponentsViewInflater

/**
 * Fork (白い熊 考直): the Custom theme's `viewInflaterClass`. Every button, switch, radio button and
 * check box inflated anywhere under that theme — a screen, a list row, a sheet, a dialog's own
 * layout — passes through here and takes the black-yellow shape at once, also where the run-time
 * pass of [CustomUi] never walks (a dialog's content, a view inflated into a popup).
 *
 * A dialog's own button bar is left to [KojikiDialog.stylePill], which knows which of the three is
 * the main one.
 */
@Keep
class KojikiViewInflater : MaterialComponentsViewInflater() {

    override fun createButton(context: Context, attrs: AttributeSet): AppCompatButton =
        super.createButton(context, attrs).also { style(it) }

    override fun createRadioButton(context: Context, attrs: AttributeSet): AppCompatRadioButton =
        super.createRadioButton(context, attrs).also { KojikiPills.mark(it) }

    override fun createCheckBox(context: Context, attrs: AttributeSet): AppCompatCheckBox =
        super.createCheckBox(context, attrs).also { KojikiPills.mark(it) }

    override fun createView(context: Context, name: String, attrs: AttributeSet): View? =
        when (name) {
            MATERIAL_SWITCH -> MaterialSwitch(context, attrs).also { KojikiPills.switch(it) }
            MATERIAL_BUTTON -> MaterialButton(context, attrs).also { style(it) }
            MATERIAL_RADIO -> MaterialRadioButton(context, attrs).also { KojikiPills.mark(it) }
            MATERIAL_CHECK -> MaterialCheckBox(context, attrs).also { KojikiPills.mark(it) }
            APPCOMPAT_TEXT, MATERIAL_TEXT ->
                createTextView(context, attrs)
            APPCOMPAT_IMAGE -> createImageView(context, attrs)
            else -> super.createView(context, name, attrs)
        }

    /**
     * A description is told by how upstream wrote it: in its light text colour, at a small size.
     * The theme pass then gives it the dim gold and the smaller size of a description
     * ([CustomUi.styleText]), where it used to make title and description alike.
     */
    override fun createTextView(context: Context, attrs: AttributeSet): AppCompatTextView =
        super.createTextView(context, attrs).also {
            if (!isNote(it, attrs)) return@also
            it.setTag(R.id.kojiki_text_level, KojikiTextLevel.NOTE)
            // dim gold at half strength cannot be read; the colour says "description" by itself
            if (it.alpha < 1f) it.alpha = 1f
        }

    override fun createImageView(context: Context, attrs: AttributeSet): AppCompatImageView =
        super.createImageView(context, attrs).also {
            val src =
                attrs.getAttributeResourceValue(ANDROID, "src", 0).takeIf { r -> r != 0 }
                    ?: attrs.getAttributeResourceValue(APP, "srcCompat", 0)
            if (src != R.drawable.ic_right_arrow_small && src != R.drawable.ic_right_arrow_white &&
                src != R.drawable.ic_right_arrow_secondary) return@also
            it.setTag(R.id.kojiki_arrow, true)
            if (it.alpha < 1f) it.alpha = 1f
        }

    private fun isNote(v: View, attrs: AttributeSet): Boolean {
        if (attrs.getAttributeValue(ANDROID, "textColor") != "?" + R.attr.primaryLightColorText) return false
        val size = attrs.getAttributeResourceValue(ANDROID, "textSize", 0)
        if (size != 0) return size in SMALL
        val raw = attrs.getAttributeValue(ANDROID, "textSize")
        if (raw != null) return (raw.removeSuffix("sp").toFloatOrNull() ?: 99f) < 14f
        val text = attrs.getAttributeResourceValue(ANDROID, "text", 0)
        return text != 0 &&
            try { "desc" in v.resources.getResourceEntryName(text) } catch (_: Exception) { false }
    }

    private fun style(v: View) {
        if (v !is MaterialButton) return
        if (v.id == android.R.id.button1 || v.id == android.R.id.button2 || v.id == android.R.id.button3) return
        if (v.tag == CustomUi.NO_RESTYLE_TAG) return
        if (v.isCheckable) KojikiPills.segment(v) else KojikiPills.button(v)
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val APP = "http://schemas.android.com/apk/res-auto"
        const val APPCOMPAT_TEXT = "androidx.appcompat.widget.AppCompatTextView"
        const val MATERIAL_TEXT = "com.google.android.material.textview.MaterialTextView"
        const val APPCOMPAT_IMAGE = "androidx.appcompat.widget.AppCompatImageView"
        val SMALL =
            setOf(
                R.dimen.extra_small_font_text_view, R.dimen.mini_font_text_view,
                R.dimen.small_font_text_view, R.dimen.default_font_text_view)
        const val MATERIAL_SWITCH = "com.google.android.material.materialswitch.MaterialSwitch"
        const val MATERIAL_BUTTON = "com.google.android.material.button.MaterialButton"
        const val MATERIAL_RADIO = "com.google.android.material.radiobutton.MaterialRadioButton"
        const val MATERIAL_CHECK = "com.google.android.material.checkbox.MaterialCheckBox"
    }
}

/** The levels of text the theme pass tells apart ([CustomUi]); set on a view as `kojiki_text_level`. */
enum class KojikiTextLevel { NOTE, TITLE }
