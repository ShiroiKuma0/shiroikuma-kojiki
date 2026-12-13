/*
 * Fork (白い熊 考直): Statistics and About as the last rows of Configure — they left the bottom
 * bar for Apps, Logs and WireGuard (KojikiBottomBar).
 */
package com.celzero.bravedns.customui

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.fragment.app.Fragment
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.celzero.bravedns.R
import com.celzero.bravedns.util.UIUtils
import com.google.android.material.card.MaterialCardView

/**
 * Built in code after upstream's last card ([after]), in its measures (4 dp margin, 8 dp
 * corners, 16 dp padding, a 42 dp icon), so the theme pass styles them like their neighbours.
 * A tap navigates inside the home activity's graph; back leads home, as from any tab.
 */
object KojikiConfigureRows {
    fun add(fragment: Fragment, after: View) {
        val parent = after.parent as? ViewGroup ?: return
        val context = after.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        fun row(icon: Int, title: Int, desc: Int, destination: Int): View {
            val card =
                MaterialCardView(context).apply {
                    radius = dp(8).toFloat()
                    isClickable = true
                    isFocusable = true
                }
            val line =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPaddingRelative(dp(16), dp(16), dp(16), dp(16))
                }
            line.addView(
                ImageView(context).apply {
                    setImageDrawable(AppCompatResources.getDrawable(context, icon))
                    setPaddingRelative(dp(9), dp(9), dp(9), dp(9))
                },
                LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(16) })
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(
                TextView(context).apply {
                    text = context.getString(title)
                    textSize = 16f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(UIUtils.fetchColor(context, R.attr.primaryTextColor))
                })
            texts.addView(
                TextView(context).apply {
                    text = context.getString(desc)
                    textSize = 12f
                    setTextColor(UIUtils.fetchColor(context, R.attr.primaryLightColorText))
                })
            line.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(line)
            card.setOnClickListener {
                try {
                    fragment.findNavController().navigate(
                        destination, null,
                        NavOptions.Builder().setPopUpTo(R.id.homeScreenFragment, false).build())
                } catch (_: Exception) {
                }
            }
            return card
        }

        var at = parent.indexOfChild(after) + 1
        for (v in listOf(
            row(R.drawable.ic_statistics, R.string.title_statistics, R.string.kojiki_cfg_stats_desc, R.id.summaryStatisticsFragment),
            row(R.drawable.ic_about, R.string.title_about, R.string.kojiki_cfg_about_desc, R.id.aboutFragment))) {
            val lp =
                ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val p = if (parent is LinearLayout) LinearLayout.LayoutParams(lp) else lp
            (p as ViewGroup.MarginLayoutParams).setMargins(dp(4), dp(4), dp(4), dp(4))
            parent.addView(v, at++, p)
        }
    }
}
