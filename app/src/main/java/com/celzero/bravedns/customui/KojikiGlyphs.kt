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
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ReplacementSpan
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.celzero.bravedns.R
import com.google.android.material.chip.Chip

/**
 * Fork (白い熊 考直): upstream says things with emoji (its `symbol_*` strings) — a rocket for a fast
 * answer, a key for a proxied one, red and blue triangles for the traffic. Here each becomes a
 * small line icon in a role's colour, drawn by a span over the character: the text itself is left
 * as upstream wrote it, so nothing that reads it back changes. Country flags are not touched.
 */
object KojikiGlyphs {

    private class Glyph(val icon: Int, val role: String, val meaning: Int)

    private val GLYPHS: Map<Int, Glyph> =
        mapOf(
            0x1F53A to Glyph(R.drawable.ic_kojiki_g_up, "glyph_up", 0), // 🔺
            0x1F53B to Glyph(R.drawable.ic_kojiki_g_down, "glyph_down", 0), // 🔻
            0x1F680 to Glyph(R.drawable.ic_kojiki_g_bolt, "glyph_fast", R.string.kojiki_glyph_fast), // 🚀
            0x26A1 to Glyph(R.drawable.ic_kojiki_g_all, "glyph_secure", R.string.kojiki_glyph_all), // ⚡
            0x1F422 to Glyph(R.drawable.ic_kojiki_ff_time, "glyph_slow", R.string.kojiki_glyph_slow), // 🐢
            0x1F418 to Glyph(R.drawable.ic_kojiki_g_layers, "glyph_many", R.string.kojiki_glyph_many), // 🐘
            0x1F5DD to Glyph(R.drawable.ic_kojiki_g_key, "glyph_proxied", R.string.kojiki_glyph_proxied), // 🗝
            0x1F511 to Glyph(R.drawable.ic_kojiki_g_key, "glyph_proxied", R.string.kojiki_glyph_proxied), // 🔑
            0x1F407 to Glyph(R.drawable.ic_kojiki_g_relay, "glyph_proxied", R.string.kojiki_glyph_relay), // 🐇
            0x1F6F0 to Glyph(R.drawable.ic_kojiki_g_relay, "glyph_proxied", R.string.kojiki_glyph_relay), // 🛰
            0x1F512 to Glyph(R.drawable.ic_kojiki_g_lock, "glyph_secure", R.string.kojiki_glyph_lock), // 🔒
            0x1F513 to Glyph(R.drawable.ic_kojiki_g_unlock, "glyph_failed", R.string.kojiki_glyph_unlock), // 🔓
            0x1F9AD to Glyph(R.drawable.ic_kojiki_ff_rule, "glyph_live", R.string.kojiki_glyph_ech), // 🦭
            0x1F986 to Glyph(R.drawable.ic_kojiki_ff_server, "glyph_secure", R.string.kojiki_glyph_system), // 🦆
            0x1F537 to Glyph(R.drawable.ic_kojiki_ff_server, "glyph_many", R.string.kojiki_glyph_default), // 🔷
            0x1F4B2 to Glyph(R.drawable.ic_firewall_data_on, "glyph_slow", R.string.kojiki_glyph_metered), // 💲
            0x1F310 to Glyph(R.drawable.ic_firewall_wifi_on, "glyph_many", R.string.kojiki_glyph_unmetered), // 🌐
            0x1F4F1 to Glyph(R.drawable.ic_firewall_data_on, "glyph_live", R.string.kojiki_glyph_mobile_only), // 📱
            0x1F194 to Glyph(R.drawable.ic_firewall_wifi_on, "glyph_many", R.string.kojiki_glyph_ssid), // 🆔
            0x1F552 to Glyph(R.drawable.ic_kojiki_ff_time, "glyph_secure", 0), // 🕒
            0x1F7E2 to Glyph(R.drawable.ic_kojiki_g_dot, "glyph_live", 0), // 🟢
            0x1F534 to Glyph(R.drawable.ic_kojiki_g_dot, "glyph_failed", 0), // 🔴
        )

    private class Mark(private val d: Drawable, val glyph: Any) : ReplacementSpan() {
        override fun getSize(p: Paint, t: CharSequence?, s: Int, e: Int, fm: Paint.FontMetricsInt?): Int {
            // as tall as the letters, whatever size the text has by the time it is drawn
            val m = p.fontMetricsInt
            if (fm != null) {
                fm.ascent = m.ascent
                fm.descent = m.descent
                fm.top = m.top
                fm.bottom = m.bottom
            }
            return side(p) + side(p) / 8
        }

        private fun side(p: Paint) = (p.textSize * 1.12f).toInt().coerceAtLeast(1)

        override fun draw(
            c: Canvas, t: CharSequence?, s: Int, e: Int, x: Float, top: Int, y: Int, bottom: Int, p: Paint
        ) {
            val side = side(p)
            val m = p.fontMetricsInt
            val at = y + (m.ascent + m.descent) / 2 - side / 2
            d.setBounds(x.toInt(), at, x.toInt() + side, at + side)
            d.draw(c)
        }
    }

    private fun has(text: CharSequence): Boolean {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            // everything mapped lies outside the letters: a surrogate pair, or ⚡
            if (c.isHighSurrogate() || c == '\u26A1') {
                val cp = Character.codePointAt(text, i)
                if (GLYPHS.containsKey(cp)) return true
                i += Character.charCount(cp)
            } else i++
        }
        return false
    }

    private fun mark(context: Context, s: Spannable) {
        for (old in s.getSpans(0, s.length, Mark::class.java)) s.removeSpan(old)
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            var end = i + Character.charCount(cp)
            val g = GLYPHS[cp]
            if (g != null) {
                // the variation selector after an emoji belongs to it
                if (end < s.length && s[end] == '\uFE0F') end++
                KojikiPills.icon(context, g.icon, g.role, 18)?.let {
                    it.alpha = 255
                    s.setSpan(Mark(it, g), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            i = end
        }
    }

    /** Whether the characters of [v] are drawn as glyphs from now on, also after a new text. */
    private class Watch(val context: Context) : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun afterTextChanged(s: Editable) {
            if (has(s)) mark(context, s)
        }
    }

    /**
     * Draw the emoji of [v] as glyphs. Cheap when there is none. The first time a view is found
     * with one it also gets a watcher, since a view of fixed width that is given a new text is not
     * laid out again and the theme pass would not come by.
     */
    fun apply(v: TextView) {
        if (!CustomUi.customThemeActive || v is EditText || v is Button || v is Chip) return
        if (v.getTag(R.id.kojiki_glyphs) != null) return
        val text = v.text ?: return
        if (!has(text)) return
        watch(v)
    }

    /** [apply] for a view that will be given such a text later (a log row's hints). */
    fun watch(v: TextView) {
        if (!CustomUi.customThemeActive || v.getTag(R.id.kojiki_glyphs) != null) return
        val text = v.text ?: ""
        v.setTag(R.id.kojiki_glyphs, true)
        v.addTextChangedListener(Watch(v.context))
        v.text = SpannableString(text)
    }

    /** What the glyphs in [text] mean, one line each; "" when none needs saying. */
    fun meanings(context: Context, text: CharSequence): List<Triple<Int, String, Int>> {
        val out = LinkedHashMap<Int, Triple<Int, String, Int>>()
        var i = 0
        while (i < text.length) {
            val cp = Character.codePointAt(text, i)
            GLYPHS[cp]?.let { if (it.meaning != 0) out[it.meaning] = Triple(it.icon, it.role, it.meaning) }
            i += Character.charCount(cp)
        }
        return out.values.toList()
    }

    /** A long tap on the hints of a log row says what each of them means. */
    fun explainOnLongTap(v: TextView) {
        v.setOnLongClickListener {
            val list = meanings(v.context, v.text ?: "")
            if (list.isEmpty()) return@setOnLongClickListener false
            KojikiDialog.show(
                v.context, v.context.getString(R.string.kojiki_glyph_title),
                listOf(KojikiDialog.Action(v.context.getString(R.string.lbl_dismiss)) {})
            ) { box, _ ->
                for ((icon, role, meaning) in list) {
                    box.addView(
                        TextView(v.context).apply {
                            setText(meaning)
                            textSize = 15f
                            setTextColor(KojikiDialog.textOf(context))
                            KojikiPills.icon(context, icon, role, 20)?.let {
                                it.alpha = 255
                                setCompoundDrawablesRelative(it, null, null, null)
                            }
                            val dp = resources.displayMetrics.density
                            compoundDrawablePadding = (10 * dp).toInt()
                            setPaddingRelative(0, (5 * dp).toInt(), 0, (5 * dp).toInt())
                        })
                }
            }
            true
        }
    }
}
