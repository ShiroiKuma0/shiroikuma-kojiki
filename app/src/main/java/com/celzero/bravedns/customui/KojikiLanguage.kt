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

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.app.LocaleManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.LocaleList
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ImageSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.os.LocaleListCompat
import com.celzero.bravedns.R
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/**
 * Fork (白い熊 考直): the app's own language — the first section of the UI page (black-yellow,
 * 2026-11-24) and its picker (the dialog of 2026-11-27): 日本語 and English as two pinned pills,
 * under them one framed box that scrolls by itself with "System default" and the short list of
 * `res/xml/locale_config.xml`.
 *
 * The chosen tag is kept in the page's own prefs (`kojiki_ui` / `app_language`, "" = the system's)
 * beside AppCompat's per-app locale, and put back at every start ([reassert]): EMUI does not keep
 * the per-app locale across a sideload update. Upstream's row in Settings opens this same picker.
 */
object KojikiLanguage {
    private const val PREFS = "kojiki_ui"
    private const val KEY = "app_language"
    private val PINNED = listOf("ja", "en")

    private val FLAGS =
        mapOf(
            "JP" to R.drawable.kojiki_flag_jp, "US" to R.drawable.kojiki_flag_us,
            "CN" to R.drawable.kojiki_flag_cn, "CZ" to R.drawable.kojiki_flag_cz,
            "DE" to R.drawable.kojiki_flag_de, "ES" to R.drawable.kojiki_flag_es,
            "FR" to R.drawable.kojiki_flag_fr, "HU" to R.drawable.kojiki_flag_hu,
            "ID" to R.drawable.kojiki_flag_id, "KR" to R.drawable.kojiki_flag_kr,
            "LA" to R.drawable.kojiki_flag_la, "RO" to R.drawable.kojiki_flag_ro,
            "TR" to R.drawable.kojiki_flag_tr)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The stored tag; "" follows the system. */
    fun tag(context: Context): String = prefs(context).getString(KEY, "").orEmpty()

    /** The tags the app lists, as declared in `res/xml/locale_config.xml`. */
    fun listed(context: Context): List<String> {
        val out = ArrayList<String>()
        try {
            val xpp = context.resources.getXml(R.xml.locale_config)
            while (xpp.eventType != XmlPullParser.END_DOCUMENT) {
                if (xpp.eventType == XmlPullParser.START_TAG && xpp.name == "locale") {
                    xpp.getAttributeValue(0)?.let { out.add(it) }
                }
                xpp.next()
            }
        } catch (_: Exception) {
            // an unreadable declaration leaves the pinned pair only
        }
        return out
    }

    fun set(context: Context, tag: String) {
        prefs(context).edit().putString(KEY, tag).apply()
        apply(context, tag)
    }

    private fun apply(context: Context, tag: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // AppCompat has no live delegate before the first activity; the system keeps it
                context.getSystemService(LocaleManager::class.java)?.applicationLocales =
                    if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            } else {
                AppCompatDelegate.setApplicationLocales(
                    if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(tag))
            }
        } catch (_: Exception) {
            // the stored tag stays; the next start tries again
        }
    }

    /**
     * At every process start: a stored choice is put back; a choice made before this section
     * existed (through upstream's row) is taken over into the store.
     */
    fun reassert(app: Application) {
        val p = prefs(app)
        if (p.contains(KEY)) {
            val stored = p.getString(KEY, "").orEmpty()
            if (stored.isNotEmpty() && current(app) != stored) apply(app, stored)
        } else {
            p.edit().putString(KEY, current(app)).apply()
        }
    }

    /** What the platform holds as this app's own locale; "" when it follows the system. */
    private fun current(context: Context): String =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(LocaleManager::class.java)?.applicationLocales
                    ?.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag().orEmpty()
            } else {
                AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0)
                    ?.toLanguageTag().orEmpty()
            }
        } catch (_: Exception) {
            ""
        }

    /** A language declared without a country is shown with its likely one (`ja` → `ja-JP`). */
    private fun shown(tag: String): Locale {
        val locale = Locale.forLanguageTag(tag)
        if (locale.country.isNotEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return locale
        return try {
            android.icu.util.ULocale.addLikelySubtags(android.icu.util.ULocale.forLocale(locale))
                .let { Locale(it.language, it.country) }
        } catch (_: Exception) {
            locale
        }
    }

    private fun nameOf(tag: String): String {
        val l = Locale.forLanguageTag(tag)
        return l.getDisplayLanguage(l).replaceFirstChar { it.titlecase(l) } +
            (l.script.takeIf { it.isNotEmpty() }?.let { " (${l.getDisplayScript(l)})" } ?: "")
    }

    fun currentLabel(context: Context): String {
        val t = tag(context)
        return if (t.isEmpty()) context.getString(R.string.settings_locale_dialog_default) else nameOf(t)
    }

    private fun sameLanguage(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return a == b
        val x = shown(a)
        val y = shown(b)
        return x.language == y.language && (x.language != "zh" || x.country == y.country)
    }

    // ---- the picker ------------------------------------------------------------------------------

    fun showPicker(activity: Activity) {
        val ctx: Context = activity
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Float) = (v * d + 0.5f).toInt()
        val accent = KojikiDialog.accentOf(ctx)
        val text = KojikiDialog.textOf(ctx)
        val dim = CustomUiConfig(ctx).noteColor
        val off = KojikiRoles.color(ctx, "switch_off")
        val line = KojikiRoles.color(ctx, "group_divider")

        val now = tag(ctx)
        val all = listed(ctx).toMutableList()
        // a language chosen earlier that is no longer listed stays in force and is shown
        if (now.isNotEmpty() && all.none { sameLanguage(it, now) }) all.add(now)
        val pinned = PINNED.mapNotNull { p -> all.firstOrNull { Locale.forLanguageTag(it).language == p } }
        val rest = (all - pinned.toSet()).sortedBy { nameOf(it).lowercase() }

        fun mark(on: Boolean): View {
            val ring = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2f), if (on) accent else off)
            }
            val dot = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (on) accent else 0)
            }
            return View(ctx).apply {
                background = LayerDrawable(arrayOf(ring, dot)).apply {
                    setLayerInset(1, dp(5f), dp(5f), dp(5f), dp(5f))
                }
                layoutParams = LinearLayout.LayoutParams(dp(18f), dp(18f))
            }
        }

        fun row(tagOrSystem: String?, pill: Boolean, dialog: Dialog): View {
            val isSystem = tagOrSystem == null
            val on = if (isSystem) now.isEmpty() else sameLanguage(tagOrSystem!!, now)
            val thick = on
            val framed = pill || on
            val loc = tagOrSystem?.let { shown(it) }
            val name =
                if (isSystem) ctx.getString(R.string.settings_locale_dialog_default) else nameOf(tagOrSystem!!)
            val country = loc?.takeIf { it.country.isNotEmpty() }?.getDisplayCountry(loc).orEmpty()
            val flag = loc?.let { FLAGS[it.country] } ?: R.drawable.kojiki_flag_globe
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                if (framed) {
                    background = GradientDrawable().apply {
                        cornerRadius = 100 * d
                        setStroke(dp(if (thick) 3f else 1.25f), accent)
                    }
                }
                setPaddingRelative(dp(14f), dp(7f), dp(16f), dp(7f))
                isClickable = true
                addView(mark(on))
                addView(ImageView(ctx).apply {
                    setImageDrawable(AppCompatResources.getDrawable(ctx, flag))
                    tag = CustomUi.NO_RESTYLE_TAG
                }, LinearLayout.LayoutParams(dp(30f), dp(28f)).also { it.marginStart = dp(10f) })
                addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(ctx).apply {
                        this.text = name
                        setTextColor(text)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        if (thick) typeface = Typeface.DEFAULT_BOLD
                        tag = CustomUi.NO_RESTYLE_TAG
                    })
                    if (country.isNotEmpty()) {
                        addView(TextView(ctx).apply {
                            this.text = country
                            setTextColor(dim)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            tag = CustomUi.NO_RESTYLE_TAG
                        })
                    }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .also { it.marginStart = dp(10f) })
                if (loc != null) {
                    addView(TextView(ctx).apply {
                        this.text = loc.toLanguageTag()
                        setTextColor(dim)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.MONOSPACE
                        tag = CustomUi.NO_RESTYLE_TAG
                    })
                }
                setOnClickListener {
                    dialog.dismiss()
                    val chosen = tagOrSystem.orEmpty()
                    if (chosen != now) {
                        set(ctx, chosen)
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) activity.recreate()
                    }
                }
            }
        }

        // the title, with the globe
        val title = SpannableString("  " + ctx.getString(R.string.kojiki_lang_section))
        AppCompatResources.getDrawable(ctx, R.drawable.ic_website)?.mutate()?.let { g ->
            g.setTint(KojikiRoles.color(ctx, "section_words"))
            g.setBounds(0, 0, dp(22f), dp(22f))
            title.setSpan(ImageSpan(g, ImageSpan.ALIGN_BASELINE), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        KojikiDialog.show(
            ctx, title,
            listOf(KojikiDialog.Action(ctx.getString(R.string.lbl_cancel))),
            maxContentFraction = 0.8f
        ) { box, dialog ->
            // the pinned pair: outside the scrolling box, always visible
            for (t in pinned) {
                box.addView(
                    row(t, pill = true, dialog),
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .also { it.bottomMargin = dp(6f) })
            }
            // one framed box that scrolls by itself: "System default", then the rest by name
            val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val entries: List<String?> = listOf<String?>(null) + rest
            var previousOn = false
            entries.forEachIndexed { i, t ->
                val on = if (t == null) now.isEmpty() else sameLanguage(t, now)
                if (i > 0 && !on && !previousOn) {
                    list.addView(View(ctx).apply { setBackgroundColor(line) },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
                }
                list.addView(row(t, pill = false, dialog))
                previousOn = on
            }
            val max = (ctx.resources.displayMetrics.heightPixels * 0.42f).toInt()
            val scroll = object : ScrollView(ctx) {
                override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                    super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST))
                }
            }.apply {
                background = GradientDrawable().apply {
                    cornerRadius = 14 * d
                    setStroke(dp(1.25f), accent)
                }
                setPaddingRelative(dp(4f), dp(4f), dp(4f), dp(4f))
                isVerticalScrollBarEnabled = true
                addView(list)
            }
            box.addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .also { it.topMargin = dp(4f) })
        }
    }
}
