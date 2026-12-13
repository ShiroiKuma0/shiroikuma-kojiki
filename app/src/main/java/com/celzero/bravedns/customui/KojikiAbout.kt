/*
 * Fork (白い熊 考直): the About page is the fork's own (白い熊, 2026-12-13: no Rethink there).
 */
package com.celzero.bravedns.customui

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.celzero.bravedns.R

/**
 * Upstream's page says what Rethink is, asks for sponsorship of it and links to its site, its
 * chats and its bug reports — none of which is this app's. They are taken out of the view tree
 * at run time (upstream's layout and fragment stay as they are for the rebase; a view that is
 * detached can still be shown or hidden by upstream's code without effect):
 *  - in the top card: the "based on" line, the two paragraphs about Rethink, the sponsor texts
 *    and buttons;
 *  - the Telegram / bug-report block, "Translate", the Web and Connect sections, the funders'
 *    line and logos.
 * Kept: the fork's name and repository link, Authors, the licence, the version, and the app's
 * own tools (app info, VPN profile, notifications, statistics, logs). Added: a link to the
 * fork's changelog under the repository link.
 */
object KojikiAbout {
    private const val CHANGELOG = "https://github.com/ShiroiKuma0/shiroikuma-kojiki/blob/custom/CHANGELOG-shiroikuma.md"
    private const val TAG_CHANGELOG = "kojiki_about_changelog"

    fun apply(root: View) {
        val context = root.context
        fun drop(v: View?) = (v?.parent as? ViewGroup)?.removeView(v)
        fun parentOf(id: Int, levels: Int): View? {
            var v: View? = root.findViewById(id)
            repeat(levels) { v = v?.parent as? View }
            return v
        }

        // upstream's texts that carry no id, found by what they say
        val gone =
            setOf(
                context.getString(R.string.kojiki_about_based_on),
                context.getString(R.string.about_bravedns_explantion),
                context.getString(R.string.about_bravedns_whoarewe),
                context.getString(R.string.about_mozilla))
        val texts = ArrayList<View>()
        fun walk(v: View) {
            if (v is TextView && gone.contains(v.text?.toString())) texts.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        texts.forEach { drop(it) }

        for (id in intArrayOf(
            R.id.sponsor_info_usage, R.id.about_sponsor, R.id.about_manage_rpn, R.id.about_community_sponsor,
            R.id.about_app_translate, R.id.about_app_update)) {
            drop(root.findViewById(id))
        }
        drop(parentOf(R.id.about_telegram, 2)) // Telegram and the bug report, side by side
        drop(parentOf(R.id.about_website, 1)) // the Web section
        drop(parentOf(R.id.about_twitter, 1)) // the Connect section
        drop(parentOf(R.id.mozilla_img, 1)) // the funders' logos

        // the changelog, under the repository link
        val link = root.findViewById<TextView>(R.id.about_kojiki_github) ?: return
        val box = link.parent as? ViewGroup ?: return
        if (box.findViewWithTag<View>(TAG_CHANGELOG) != null) return
        val row =
            TextView(context).apply {
                tag = TAG_CHANGELOG
                text = context.getString(R.string.kojiki_about_changelog)
                textSize = 15f
                paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                setTextColor(link.currentTextColor)
                setPaddingRelative(0, (8 * resources.displayMetrics.density).toInt(), 0, 0)
                setOnClickListener {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CHANGELOG)))
                    } catch (_: Exception) {
                    }
                }
            }
        box.addView(row, box.indexOfChild(link) + 1, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}
