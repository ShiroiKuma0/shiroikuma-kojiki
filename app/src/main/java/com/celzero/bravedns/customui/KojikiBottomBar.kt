/*
 * Fork (白い熊 考直): the home activity's bottom bar — Home · Apps · Logs · WireGuard · Configure,
 * as colour icon pills (白い熊, 2026-12-13).
 */
package com.celzero.bravedns.customui

import android.app.Activity
import android.content.Intent
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.celzero.bravedns.R
import com.celzero.bravedns.ui.activity.AppListActivity
import com.celzero.bravedns.ui.activity.NetworkLogsActivity
import com.celzero.bravedns.ui.activity.WgMainActivity
import com.google.android.material.bottomnavigation.BottomNavigationView

/**
 * Upstream's bar is a row of tabs, each a destination of the navigation graph. Three of ours are
 * screens of their own (activities), so [open] starts them and the item is never left selected.
 *
 * The look, under the Custom theme only (0.5.8+097; 白い熊, 2026-12-13: "pills not tall, with
 * icons on the left"): Material's own item views cannot lay an icon beside its label, so they
 * are hidden and a row of the fork's pills is hung into the bar in their place — each low,
 * outlined, never filled, with its icon at the start in a section colour of its own and a thick
 * frame for the tab that shows. A tap on a tab sets the bar's `selectedItemId`, so upstream's
 * listener still does the navigating. The theme pass styles the pills' text, as on the other screens.
 */
object KojikiBottomBar {
    private const val ROW_TAG = "kojiki_bottom_row"

    private class Item(val id: Int, val icon: Int, val role: String)

    private val items =
        listOf(
            Item(R.id.homeScreenFragment, R.drawable.ic_home_black_24dp, "section_base"),
            Item(R.id.kojikiNavApps, R.drawable.ic_app_info, "section_reach"),
            Item(R.id.kojikiNavLogs, R.drawable.ic_logs, "section_words"),
            Item(R.id.kojikiNavWg, R.drawable.ic_wireguard_icon, "section_controls"),
            Item(R.id.configureFragment, R.drawable.ic_settings, "section_frame"))

    const val EXTRA_TAB = "kojiki_tab"
    private const val PREFS = "kojiki_nav"
    private const val KEY_HOME_TAB = "home_tab"

    private fun target(itemId: Int): Class<out Activity>? =
        when (itemId) {
            R.id.kojikiNavApps -> AppListActivity::class.java
            R.id.kojikiNavLogs -> NetworkLogsActivity::class.java
            R.id.kojikiNavWg -> WgMainActivity::class.java
            else -> null
        }

    /** The bar's item that [activity] is, or 0 when it is none of the three screens. */
    private fun tabOf(activity: Activity): Int =
        when (activity) {
            is AppListActivity -> R.id.kojikiNavApps
            is NetworkLogsActivity -> R.id.kojikiNavLogs
            is WgMainActivity -> R.id.kojikiNavWg
            else -> 0
        }

    /** True when [itemId] is one of the fork's own items; its screen is opened. */
    fun open(activity: Activity, itemId: Int): Boolean {
        val target = target(itemId) ?: return false
        // a screen reached from the bar takes back its own saved state (search, filters) — the
        // bar replaces the screen, it does not start a new task
        activity.startActivity(
            Intent(activity, target)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(KojikiLastScreen.EXTRA_RESTORED, true))
        noAnimation(activity)
        return true
    }

    /** A tap on the bar changes the view at once: no slide, in or out (白い熊, 2026-12-13). */
    @Suppress("DEPRECATION")
    private fun noAnimation(activity: Activity) = activity.overridePendingTransition(0, 0)

    /** One low pill per item; [checked] gets the thick frame. */
    private fun buildRow(context: Context, titles: (Int) -> CharSequence?, onTap: (Int) -> Unit): LinearLayout {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d + 0.5f).toInt()
        val row =
            LinearLayout(context).apply {
                tag = ROW_TAG
                fitsSystemWindows = false
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
        for (item in items) {
            val pill =
                FitPill(context).apply {
                    tag = item.id
                    // the app theme (values-v27) gives every view fitsSystemWindows: a pill would
                    // take the status bar's height as top padding whenever the screen hands its
                    // insets out again (the filter head's CoordinatorLayout does, on Apps and
                    // Logs — 0.5.8+115 drew the labels below their frames)
                    fitsSystemWindows = false
                    text = titles(item.id)
                    textSize = 13f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER_VERTICAL
                    setTextColor(KojikiDialog.accentOf(context))
                    AppCompatResources.getDrawable(context, item.icon)?.mutate()?.let { icon ->
                        icon.alpha = 255 // upstream's vectors carry an alpha of their own; a tint keeps it
                        icon.setTint(KojikiRoles.color(context, item.role))
                        val s = dp(18f)
                        icon.setBounds(0, 0, s, s)
                        setCompoundDrawablesRelative(icon, null, null, null)
                        // the gap to the label: wider on the three left tabs (白い熊, 2026-12-15, variant 3)
                        compoundDrawablePadding = dp(if (item.id in WIDE_GAP) 14f else 7f)
                    }
                    setOnClickListener { onTap(item.id) }
                    if (item.id == R.id.configureFragment) {
                        // as on upstream's cog: a long tap opens the 白い熊 考直 UI page
                        setOnLongClickListener {
                            context.startActivity(Intent(context, com.celzero.bravedns.ui.activity.KojikiUiActivity::class.java))
                            true
                        }
                    }
                }
            row.addView(
                pill,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(3f)
                    marginEnd = dp(3f)
                })
        }
        return row
    }

    private fun paint(row: LinearLayout, checked: Int) {
        val context = row.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d + 0.5f).toInt()
        val accent = KojikiDialog.accentOf(context)
        for (i in 0 until row.childCount) {
            val pill = row.getChildAt(i) as? TextView ?: continue
            val on = pill.tag == checked
            pill.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            // the background first, then the padding (Feature 32)
            pill.background =
                GradientDrawable().apply {
                    cornerRadius = dp(100f).toFloat()
                    setStroke(dp(if (on) 3f else 1.25f).coerceAtLeast(1), accent)
                }
            // the padding is FitPill's (set while measuring, so the first frame is already right)
            pill.requestLayout()
        }
        row.setPaddingRelative(dp(6f), dp(6f), dp(6f), dp(8f))
    }

    private val labels =
        mapOf(
            R.id.homeScreenFragment to R.string.txt_home,
            R.id.kojikiNavApps to R.string.apps_info_title,
            R.id.kojikiNavLogs to R.string.lbl_logs,
            R.id.kojikiNavWg to R.string.lbl_wireguard,
            R.id.configureFragment to R.string.lbl_configure)

    private val WIDE_GAP = setOf(R.id.homeScreenFragment, R.id.kojikiNavApps, R.id.kojikiNavLogs)

    /**
     * A bar pill: icon and label centred together, the icon as tall as the pill allows
     * (白い熊, 2026-12-15). The pill's height stays what the label line + 7 dp above and below gave
     * it; the icon takes all but 5 dp above and below; icon + gap + label are centred by the start
     * padding. Done in onMeasure, before the first frame: done after layout (+119) the pills drew
     * once with the old padding and jumped sideways on every tab change.
     */
    private class FitPill(context: Context) : TextView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val icon = compoundDrawablesRelative[0]
            if (icon != null && MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
                val d = resources.displayMetrics.density
                fun dp(v: Float) = (v * d + 0.5f).toInt()
                val width = MeasureSpec.getSize(widthMeasureSpec)
                val height = lineHeight + dp(14f)
                val size = (height - dp(10f)).coerceAtLeast(dp(18f))
                val vpad = ((height - size) / 2).coerceAtLeast(0)
                val group = size + compoundDrawablePadding + paint.measureText(text?.toString().orEmpty()).toInt()
                val start = ((width - group) / 2).coerceAtLeast(dp(8f))
                if (icon.bounds.height() != size) {
                    icon.setBounds(0, 0, size, size)
                    setCompoundDrawablesRelative(icon, null, null, null)
                }
                if (paddingTop != vpad || paddingBottom != vpad || paddingStart != start) {
                    setPaddingRelative(start, vpad, dp(6f), vpad)
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    /** The home activity's bar. */
    fun style(nav: BottomNavigationView) {
        if (!CustomUi.customThemeActive) return
        val context = nav.context
        // Not tagged NO_RESTYLE: the theme pass must give these pills the font and size it gives
        // the same row on the other screens (on +098 the home bar's labels were smaller). And no
        // minimum height: Material's 80 dp left the low row hanging at the top of an empty bar.
        nav.tag = null
        nav.setBackgroundColor(CustomUiConfig(context).backgroundColor)
        nav.elevation = 0f
        nav.minimumHeight = 0
        if (nav.findViewWithTag<View>(ROW_TAG) != null) return refresh(nav)
        for (i in 0 until nav.childCount) nav.getChildAt(i).visibility = View.GONE
        val row =
            buildRow(context, { id -> labels[id]?.let { context.getString(it) } }) { id ->
                val activity = context.findActivity()
                if (activity == null || !open(activity, id)) {
                    nav.selectedItemId = id
                    refresh(nav)
                }
            }
        nav.addView(
            row,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        refresh(nav)
    }

    /** Draw the frames again: thick for the tab that shows. From the destination listener too. */
    fun refresh(nav: BottomNavigationView) {
        val row = nav.findViewWithTag<View>(ROW_TAG) as? LinearLayout ?: return
        val configure = nav.menu.findItem(R.id.configureFragment)?.isChecked == true
        paint(row, if (configure) R.id.configureFragment else R.id.homeScreenFragment)
        // the tab to come back to from the launcher (restoreHomeTab)
        nav.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_HOME_TAB, if (configure) "configure" else "home").apply()
    }

    /**
     * The same bar on Apps, Logs and WireGuard (白い熊, 2026-12-13: it stays visible, to go on
     * from there). From BaseActivity.onResume; hung at the bottom of the activity's content, whose
     * own view gets a bottom margin of the bar's height. Home and Configure lead back to the home
     * activity (which is below in the task) with the tab named in [EXTRA_TAB]; another of the
     * three replaces this screen, so the task stays home + one screen.
     */
    fun attach(activity: Activity) {
        val tab = tabOf(activity)
        if (tab == 0 || !CustomUi.customThemeActive) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        (content.findViewWithTag<View>(ROW_TAG) as? LinearLayout)?.let { return paint(it, tab) }
        val body = content.getChildAt(0) ?: return
        val row =
            buildRow(activity, { id -> labels[id]?.let { activity.getString(it) } }) { id ->
                if (id == tab) return@buildRow
                val other = target(id)
                if (other != null) {
                    activity.startActivity(
                        Intent(activity, other)
                            .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                            .putExtra(KojikiLastScreen.EXTRA_RESTORED, true)) // takes back its own search / filters
                } else {
                    activity.startActivity(
                        Intent(activity, com.celzero.bravedns.ui.HomeScreenActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                            .putExtra(EXTRA_TAB, if (id == R.id.configureFragment) "configure" else "home"))
                }
                activity.finish()
                noAnimation(activity)
            }
        row.setBackgroundColor(CustomUiConfig(activity).backgroundColor)
        paint(row, tab)
        content.addView(
            row,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        // above the system's navigation bar, and the screen's own content above the row
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(row) { v, insets ->
            val bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom
            (v.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
                if (it.bottomMargin != bottom) {
                    it.bottomMargin = bottom
                    v.layoutParams = it
                }
            }
            // used here; the pills inside must not see them (see buildRow)
            androidx.core.view.WindowInsetsCompat.CONSUMED
        }
        row.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val lp = body.layoutParams as? ViewGroup.MarginLayoutParams ?: return@addOnLayoutChangeListener
            if (lp.bottomMargin != bottom - top) {
                lp.bottomMargin = bottom - top
                body.post { body.layoutParams = lp }
            }
        }
    }

    /** The home activity was sent a tab by [attach]'s bar. True when it was. */
    fun onHomeIntent(activity: Activity, intent: Intent): Boolean {
        val tab = intent.getStringExtra(EXTRA_TAB) ?: return false
        intent.removeExtra(EXTRA_TAB)
        select(activity, tab)
        return true
    }

    /** Opened from the launcher with no other screen to return to: the tab that showed last. */
    fun restoreHomeTab(activity: Activity) {
        val tab = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_HOME_TAB, "home")
        if (tab == "configure") select(activity, "configure")
    }

    private fun select(activity: Activity, tab: String) {
        val nav = activity.findViewById<BottomNavigationView>(R.id.nav_view) ?: return
        val id = if (tab == "configure") R.id.configureFragment else R.id.homeScreenFragment
        nav.post {
            if (nav.selectedItemId != id) nav.selectedItemId = id
            refresh(nav)
        }
    }

    private fun Context.findActivity(): Activity? {
        var c: Context? = this
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}
